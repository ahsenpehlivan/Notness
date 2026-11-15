package com.notness.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.notness.BuildConfig
import com.notness.data.model.Document
import com.notness.data.model.DocumentType
import com.notness.data.model.DrawingStroke
import com.notness.data.model.Folder
import com.notness.data.model.PageTemplate
import com.notness.engine.pdf.PdfRendererHelper
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Github
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class AccountUser(
    val id: String,
    val email: String,
    val displayName: String,
    val provider: String, // "google", "github", "email"
    val createdAtEpochMs: Long? = null,
    val lastSignInEpochMs: Long? = null
) {
    val providerLabel: String
        get() = when (provider.lowercase()) {
            "google" -> "Google"
            "github" -> "GitHub"
            else -> "E-posta"
        }
}

@Serializable
data class SupabaseTabletFolder(
    val id: String,
    val user_id: String? = null,
    val name: String,
    val color_hex: Long,
    val icon: String,
    val updated_at: Long
)

@Serializable
data class SupabaseTabletDoc(
    val id: String,
    val user_id: String? = null,
    val folder_id: String?,
    val title: String,
    val doc_type: String,
    val page_count: Int,
    val updated_at: Long
)

@Serializable
data class SupabaseTabletAnnotation(
    val id: String, // "${doc_id}_p${page_index}"
    val user_id: String? = null,
    val doc_id: String,
    val page_index: Int,
    val strokes_json: String,
    val updated_at: Long
)

sealed class SyncState {
    object Idle : SyncState()
    object Syncing : SyncState()
    data class Success(val message: String, val timestampMs: Long = System.currentTimeMillis()) : SyncState()
    data class Error(val error: String) : SyncState()
}

sealed class SignUpResult {
    data class LoggedIn(val email: String) : SignUpResult()
    data class ConfirmationRequired(val email: String) : SignUpResult()
}

sealed class OAuthSignInResult {
    object SignedInImmediately : OAuthSignInResult()
    object BrowserLaunched : OAuthSignInResult()
}

class AuthCancelledException : Exception("Giriş işlemi iptal edildi.")
class AccountAlreadyExistsException(message: String) : Exception(message)

class SupabaseSyncManager(private val context: Context) {

    companion object {
        private const val TAG = "SupabaseSyncManager"
        const val AUTH_REDIRECT_URL = "notsen://auth"
        const val TABLET_FILES_BUCKET = "notsen_tablet_files"
        private const val MAX_CLOUD_BINARY_BYTES = 50L * 1024L * 1024L
        private const val KEY_IS_GUEST_MODE = "is_guest_mode"
        private const val KEY_CACHED_ACCOUNT = "cached_account_json"
        private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    }

    private val prefs = context.getSharedPreferences("notness_auth_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val syncMutex = Mutex()
    private var lastHandledDeepLinkUri: String? = null

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC_MS, 0L))
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp.asStateFlow()

    private val _currentUser = MutableStateFlow<AccountUser?>(loadCachedAccount())
    val currentUser: StateFlow<AccountUser?> = _currentUser.asStateFlow()

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _isHandlingDeeplink = MutableStateFlow(false)
    val isHandlingDeeplink: StateFlow<Boolean> = _isHandlingDeeplink.asStateFlow()

    private val _authCallbackError = MutableStateFlow<String?>(null)
    val authCallbackError: StateFlow<String?> = _authCallbackError.asStateFlow()

    private val _isGuestMode = MutableStateFlow(prefs.getBoolean(KEY_IS_GUEST_MODE, false))
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    private val _pendingPasswordRecovery = MutableStateFlow(false)
    val pendingPasswordRecovery: StateFlow<Boolean> = _pendingPasswordRecovery.asStateFlow()

    val isUserLoggedIn: Boolean
        get() = _currentUser.value != null

    private val client: SupabaseClient? = createAndObserveClient()

    fun clearAuthCallbackError() {
        _authCallbackError.value = null
    }

    private fun loadCachedAccount(): AccountUser? {
        val raw = prefs.getString(KEY_CACHED_ACCOUNT, null) ?: return null
        return try {
            json.decodeFromString<AccountUser>(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun saveCachedAccount(account: AccountUser?) {
        if (account == null) {
            prefs.edit().remove(KEY_CACHED_ACCOUNT).apply()
        } else {
            prefs.edit().putString(KEY_CACHED_ACCOUNT, json.encodeToString(account)).apply()
        }
    }

    private fun mapUserInfoToAccount(user: UserInfo): AccountUser {
        val email = user.email?.trim().orEmpty()
        val rawFullName = (user.userMetadata?.get("full_name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            ?: (user.userMetadata?.get("name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
            ?: (user.userMetadata?.get("user_name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
        val displayName = if (!rawFullName.isNullOrBlank()) {
            rawFullName
        } else if (email.isNotBlank()) {
            email.substringBefore("@")
        } else {
            "Notness Kullanıcısı"
        }

        val appProvider = (user.appMetadata?.get("provider") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.lowercase()
        val identityProvider = user.identities?.firstOrNull()?.provider?.lowercase()
        val provider = appProvider ?: identityProvider ?: "email"

        return AccountUser(
            id = user.id,
            email = email,
            displayName = displayName,
            provider = provider,
            createdAtEpochMs = user.createdAt?.toEpochMilliseconds(),
            lastSignInEpochMs = user.lastSignInAt?.toEpochMilliseconds()
        )
    }

    private fun extractAccountFromJwt(accessToken: String?): AccountUser? {
        if (accessToken.isNullOrBlank()) return null
        return try {
            val parts = accessToken.split(".")
            if (parts.size < 2) return null
            val decodedBytes = Base64.decode(
                parts[1],
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val payloadStr = String(decodedBytes, Charsets.UTF_8)
            val payloadObj = json.parseToJsonElement(payloadStr) as? JsonObject ?: return null
            val sub = (payloadObj["sub"] as? JsonPrimitive)?.contentOrNull?.trim()
            if (sub.isNullOrBlank()) return null

            val email = (payloadObj["email"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim().orEmpty()
            val userMeta = payloadObj["user_metadata"] as? JsonObject
            val appMeta = payloadObj["app_metadata"] as? JsonObject

            val fullName = (userMeta?.get("full_name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
                ?: (userMeta?.get("name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()
                ?: (userMeta?.get("user_name") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()

            val displayName = when {
                !fullName.isNullOrBlank() -> fullName
                email.isNotBlank() -> email.substringBefore("@")
                else -> "Notness Kullanıcısı"
            }

            val provider = (appMeta?.get("provider") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.lowercase()
                ?: "email"

            AccountUser(
                id = sub,
                email = email,
                displayName = displayName,
                provider = provider
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAuthenticatedUserId(sb: SupabaseClient): String? {
        return sb.auth.currentUserOrNull()?.id
            ?: extractAccountFromJwt(sb.auth.currentAccessTokenOrNull())?.id
    }

    private fun updateAuthenticatedUser(userInfo: UserInfo?) {
        if (userInfo != null) {
            val mapped = mapUserInfoToAccount(userInfo)
            saveCachedAccount(mapped)
            _currentUser.value = mapped
            setGuestMode(false)
        }
    }

    private fun applyAuthenticatedSession(sb: SupabaseClient, session: UserSession?) {
        val activeSession = session ?: sb.auth.currentSessionOrNull()
        val userInfo = activeSession?.user ?: sb.auth.currentUserOrNull()
        if (userInfo != null) {
            updateAuthenticatedUser(userInfo)
            return
        }

        // In Supabase OAuth Implicit flow (notsen://auth#access_token=...), session.user is initially null.
        // Decode the signed JWT immediately so UI transitions to HomeScreen in 0ms without bouncing to AuthScreen:
        val jwtAccount = extractAccountFromJwt(activeSession?.accessToken ?: sb.auth.currentAccessTokenOrNull())
        if (jwtAccount != null) {
            val existing = _currentUser.value
            val merged = if (existing != null && existing.id == jwtAccount.id) {
                jwtAccount.copy(
                    createdAtEpochMs = existing.createdAtEpochMs,
                    lastSignInEpochMs = System.currentTimeMillis()
                )
            } else {
                jwtAccount.copy(lastSignInEpochMs = System.currentTimeMillis())
            }
            saveCachedAccount(merged)
            _currentUser.value = merged
            setGuestMode(false)
        }

        // Fetch full UserInfo from Supabase Auth in background to enrich metadata & update stored session
        scope.launch {
            try {
                val fetchedUser = sb.auth.retrieveUserForCurrentSession(updateSession = true)
                updateAuthenticatedUser(fetchedUser)
            } catch (_: Exception) {
                // JWT-derived account is already active; ignore transient network error
            }
        }
    }

    private fun clearAuthenticatedUser() {
        saveCachedAccount(null)
        _currentUser.value = null
        _syncState.value = SyncState.Idle
    }

    fun setGuestMode(isGuest: Boolean) {
        prefs.edit().putBoolean(KEY_IS_GUEST_MODE, isGuest).apply()
        _isGuestMode.value = isGuest
        if (isGuest) {
            _syncState.value = SyncState.Idle
        }
    }

    fun dismissPasswordRecovery() {
        _pendingPasswordRecovery.value = false
    }

    private fun createAndObserveClient(): SupabaseClient? {
        return try {
            if (BuildConfig.SUPABASE_URL.isNotEmpty() && BuildConfig.SUPABASE_ANON_KEY.isNotEmpty()) {
                val sb = createSupabaseClient(
                    supabaseUrl = BuildConfig.SUPABASE_URL,
                    supabaseKey = BuildConfig.SUPABASE_ANON_KEY
                ) {
                    install(Postgrest)
                    install(Storage)
                    install(Auth) {
                        scheme = "notsen"
                        host = "auth"
                    }
                }

                scope.launch {
                    try {
                        sb.auth.sessionStatus.collect { status ->
                            when (status) {
                                is SessionStatus.Initializing -> {
                                    // If we already have a cached account on disk, unlock UI immediately for offline speed
                                    if (_currentUser.value != null) {
                                        _isInitialized.value = true
                                    }
                                }
                                is SessionStatus.Authenticated -> {
                                    applyAuthenticatedSession(sb, status.session)
                                    _isHandlingDeeplink.value = false
                                    _isInitialized.value = true
                                }
                                is SessionStatus.NotAuthenticated -> {
                                    if (!_isHandlingDeeplink.value && sb.auth.currentSessionOrNull() == null) {
                                        clearAuthenticatedUser()
                                    }
                                    _isInitialized.value = true
                                }
                                is SessionStatus.RefreshFailure -> {
                                    // Offline resilience: keep cached user workspace open if device has no internet in class
                                    if (_currentUser.value == null) {
                                        val cached = loadCachedAccount()
                                        if (cached != null) {
                                            _currentUser.value = cached
                                        }
                                    }
                                    _isInitialized.value = true
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        _isInitialized.value = true
                    }
                }
                sb
            } else {
                _isInitialized.value = true
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _isInitialized.value = true
            null
        }
    }

    private fun extractOAuthCallbackError(data: Uri): String? {
        val queryErrDesc = data.getQueryParameter("error_description")
        val queryErr = data.getQueryParameter("error")
        if (!queryErrDesc.isNullOrBlank() || !queryErr.isNullOrBlank()) {
            return decodeCallbackErrorMessage(queryErrDesc ?: queryErr ?: "")
        }

        val fragment = data.fragment
        if (!fragment.isNullOrBlank() && fragment.contains("error")) {
            return try {
                val parsedFrag = Uri.parse("notsen://auth?$fragment")
                val fragErrDesc = parsedFrag.getQueryParameter("error_description")
                val fragErr = parsedFrag.getQueryParameter("error")
                if (!fragErrDesc.isNullOrBlank() || !fragErr.isNullOrBlank()) {
                    decodeCallbackErrorMessage(fragErrDesc ?: fragErr ?: "")
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun decodeCallbackErrorMessage(rawError: String): String {
        val decoded = Uri.decode(rawError.replace("+", " ")).trim()
        val lower = decoded.lowercase()
        return when {
            lower.contains("otp_expired") || lower.contains("expired") || lower.contains("invalid") ->
                "Doğrulama bağlantısının süresi dolmuş veya geçersiz. Lütfen tekrar deneyin."
            lower.contains("access_denied") || lower.contains("canceled") || lower.contains("cancelled") ->
                ""
            else ->
                decoded.ifBlank { "Oturum doğrulanamadı. Lütfen tekrar deneyin." }
        }
    }

    fun handleAuthDeeplink(intent: Intent?) {
        val c = client ?: return
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        val host = data.host?.lowercase() ?: return

        val isSupportedScheme = (scheme == "notsen" || scheme == "notness" || scheme == "com.notness")
        val isSupportedHost = (host == "auth" || host == "login")
        if (!isSupportedScheme || !isSupportedHost) return

        val rawUri = data.toString()
        if (rawUri == lastHandledDeepLinkUri) return
        lastHandledDeepLinkUri = rawUri

        Log.d(TAG, "Auth deep link received: scheme=$scheme host=$host")

        val callbackError = extractOAuthCallbackError(data)
        if (callbackError != null) {
            _isHandlingDeeplink.value = false
            if (callbackError.isNotBlank()) {
                _authCallbackError.value = callbackError
            }
            return
        }

        val isPasswordRecovery = rawUri.contains("type=recovery", ignoreCase = true)
        val authCode = data.getQueryParameter("code")
        val fragment = data.fragment

        if (authCode.isNullOrBlank() && fragment.isNullOrBlank()) {
            return
        }

        _authCallbackError.value = null
        _isHandlingDeeplink.value = true

        scope.launch {
            delay(8000L)
            _isHandlingDeeplink.value = false
        }

        if (!authCode.isNullOrBlank()) {
            scope.launch {
                try {
                    c.auth.exchangeCodeForSession(authCode)
                    applyAuthenticatedSession(c, c.auth.currentSessionOrNull())
                    if (isPasswordRecovery) {
                        _pendingPasswordRecovery.value = true
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "PKCE code exchange failed", e)
                    _authCallbackError.value = sanitizeAuthError(e, isSignUp = false).message
                } finally {
                    _isHandlingDeeplink.value = false
                }
            }
            return
        }

        val targetIntent = if (scheme == "notsen" && host == "auth") {
            intent
        } else {
            val normalizedUri = Uri.parse("notsen://auth#${fragment.orEmpty()}")
            Intent(Intent.ACTION_VIEW, normalizedUri)
        }

        try {
            c.handleDeeplinks(
                intent = targetIntent,
                onSessionSuccess = { session ->
                    applyAuthenticatedSession(c, session)
                    if (isPasswordRecovery) {
                        _pendingPasswordRecovery.value = true
                    }
                    _isHandlingDeeplink.value = false
                },
                onError = { error ->
                    Log.e(TAG, "handleDeeplinks error", error)
                    _authCallbackError.value = sanitizeAuthError(
                        Exception(error.message ?: error.localizedMessage),
                        isSignUp = false
                    ).message
                    _isHandlingDeeplink.value = false
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "handleDeeplinks threw exception", e)
            _authCallbackError.value = sanitizeAuthError(e, isSignUp = false).message
            _isHandlingDeeplink.value = false
        }
    }

    suspend fun signInWithGoogle(): Result<OAuthSignInResult> {
        val c = client ?: return Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        return try {
            _authCallbackError.value = null
            lastHandledDeepLinkUri = null
            c.auth.signInWith(Google)
            Result.success(OAuthSignInResult.BrowserLaunched)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun signInWithGitHub(): Result<OAuthSignInResult> {
        val c = client ?: return Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        return try {
            _authCallbackError.value = null
            lastHandledDeepLinkUri = null
            c.auth.signInWith(Github)
            Result.success(OAuthSignInResult.BrowserLaunched)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun sendMagicLink(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            val cleanEmail = email.trim()
            c.auth.signInWith(OTP, redirectUrl = AUTH_REDIRECT_URL) {
                this.email = cleanEmail
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    private fun sanitizeAuthError(e: Exception, isSignUp: Boolean): Exception {
        if (e is AuthCancelledException || e is AccountAlreadyExistsException) return e
        val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
        val clean = when {
            raw.contains("email not confirmed") ->
                "E-posta adresiniz henüz doğrulanmamış. Lütfen gelen kutunuzdaki (veya spam klasöründeki) onay bağlantısına tıklayın."
            raw.contains("invalid login credentials") || raw.contains("invalid_credentials") ->
                "E-posta veya şifre hatalı. Hesabınızı Google veya GitHub ile oluşturduysanız yukarıdaki sosyal giriş butonlarını kullanabilirsiniz."
            raw.contains("user already registered") || raw.contains("already registered") ->
                return AccountAlreadyExistsException(
                    "Bu e-posta adresiyle zaten kayıtlı bir Notness hesabı bulunuyor. Lütfen 'Giriş Yap' sekmesini veya 'Google ile Devam Et' butonunu kullanın."
                )
            raw.contains("password should be at least") || raw.contains("password is too short") ->
                "Şifreniz en az 6 karakter olmalıdır."
            raw.contains("same_password") || raw.contains("different from the old password") ->
                "Yeni şifreniz mevcut şifrenizden farklı olmalıdır."
            raw.contains("invalid email") || raw.contains("email address is invalid") || raw.contains("unable to validate email") ->
                "Lütfen geçerli bir e-posta adresi girin."
            raw.contains("rate limit") || raw.contains("over_email_send_rate_limit") || raw.contains("too many requests") ->
                "Çok fazla deneme yapıldı. Lütfen birkaç dakika bekleyip tekrar deneyin."
            raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("timeout") || raw.contains("connect") ->
                "İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edin."
            isSignUp ->
                "Kayıt işlemi tamamlanamadı. Lütfen bilgilerinizi kontrol edip tekrar deneyin."
            else ->
                "Giriş yapılamadı. Lütfen bilgilerinizi kontrol edip tekrar deneyin."
        }
        return Exception(clean)
    }

    suspend fun signUp(email: String, pass: String): Result<SignUpResult> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            val cleanEmail = email.trim()
            val cleanPass = pass.trim()

            val signUpUser = c.auth.signUpWith(Email, redirectUrl = AUTH_REDIRECT_URL) {
                this.email = cleanEmail
                this.password = cleanPass
            }

            // Detect existing Notness accounts (e.g. registered on Notness Web via Google or Email):
            // When email confirmation is enabled, Supabase obfuscates duplicate signups by returning empty identities.
            if (signUpUser != null && signUpUser.identities != null && signUpUser.identities!!.isEmpty()) {
                return@withContext Result.failure(
                    AccountAlreadyExistsException(
                        "Bu e-posta adresiyle zaten kayıtlı bir Notness hesabı bulunuyor. Lütfen 'Giriş Yap' sekmesini veya 'Google ile Devam Et' butonunu kullanın."
                    )
                )
            }

            val session = c.auth.currentSessionOrNull()
            val activeUser = c.auth.currentUserOrNull()

            if (session != null && activeUser != null) {
                updateAuthenticatedUser(activeUser)
                Result.success(SignUpResult.LoggedIn(activeUser.email ?: cleanEmail))
            } else {
                Result.success(SignUpResult.ConfirmationRequired(cleanEmail))
            }
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = true))
        }
    }

    suspend fun resendConfirmationEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            c.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = true))
        }
    }

    suspend fun resetPasswordForEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            c.auth.resetPasswordForEmail(
                email = email.trim(),
                redirectUrl = AUTH_REDIRECT_URL
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun signIn(email: String, pass: String): Result<String> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            val cleanEmail = email.trim()
            c.auth.signInWith(Email) {
                this.email = cleanEmail
                this.password = pass.trim()
            }
            applyAuthenticatedSession(c, c.auth.currentSessionOrNull())
            val resolvedEmail = c.auth.currentUserOrNull()?.email ?: _currentUser.value?.email ?: cleanEmail
            Result.success(resolvedEmail)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client
        try {
            c?.auth?.signOut()
        } catch (_: Exception) {
            // Even if network signOut fails offline, clear local session cleanly
            try {
                c?.auth?.clearSession()
            } catch (_: Exception) {}
        }
        lastHandledDeepLinkUri = null
        _authCallbackError.value = null
        _isHandlingDeeplink.value = false
        clearAuthenticatedUser()
        setGuestMode(false)
        _pendingPasswordRecovery.value = false
        Result.success(Unit)
    }

    suspend fun updatePassword(newPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        try {
            c.auth.updateUser {
                password = newPassword.trim()
            }
            _pendingPasswordRecovery.value = false
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun deleteAccount(repository: NotesRepository? = null): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Bulut servisine şu anda ulaşılamıyor."))
        val userId = resolveAuthenticatedUserId(c) ?: _currentUser.value?.id
            ?: return@withContext Result.failure(Exception("Aktif kullanıcı oturumu bulunamadı."))

        val deleteResult = syncMutex.withLock {
            try {
                // 1. Collect all remote and local document IDs to remove their binary files from Supabase Storage
                val remoteDocIds = try {
                    c.postgrest["notsen_tablet_docs"].select {
                        filter { eq("user_id", userId) }
                    }.decodeList<SupabaseTabletDoc>().map { it.id }
                } catch (e: Exception) {
                    val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
                    if (raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("timeout") || raw.contains("connect")) {
                        return@withLock Result.failure(
                            Exception("Hesabınızı buluttan silmek için internet bağlantısı gereklidir. Lütfen bağlantınızı kontrol edip tekrar deneyin.")
                        )
                    }
                    emptyList()
                }

                val localDocIds = repository?.documents?.value?.map { it.id }.orEmpty()
                val allDocIds = (remoteDocIds + localDocIds).toSet()

                if (allDocIds.isNotEmpty()) {
                    try {
                        val storagePaths = allDocIds.flatMap { docId ->
                            listOf("$userId/$docId.pdf", "$userId/$docId.jpg")
                        }
                        c.storage.from(TABLET_FILES_BUCKET).delete(storagePaths)
                    } catch (_: Exception) {}
                }

                try {
                    val objects = c.storage.from(TABLET_FILES_BUCKET).list(userId)
                    val remainingPaths = objects.mapNotNull { obj ->
                        obj.name.takeIf { it.isNotBlank() }?.let { "$userId/$it" }
                    }
                    if (remainingPaths.isNotEmpty()) {
                        c.storage.from(TABLET_FILES_BUCKET).delete(remainingPaths)
                    }
                } catch (_: Exception) {}

                // 2. Delete all user records from Supabase tables (annotations, docs, folders)
                c.postgrest["notsen_tablet_annotations"].delete {
                    filter { eq("user_id", userId) }
                }
                c.postgrest["notsen_tablet_docs"].delete {
                    filter { eq("user_id", userId) }
                }
                c.postgrest["notsen_tablet_folders"].delete {
                    filter { eq("user_id", userId) }
                }

                // 3. Invoke server-side auth.users deletion RPC if configured on Supabase
                try {
                    c.postgrest.rpc("delete_user_account")
                } catch (_: Exception) {
                    try {
                        c.postgrest.rpc("delete_user")
                    } catch (_: Exception) {}
                }

                // 4. Purge local workspace, files, and preferences for this user
                prefs.edit().remove(uploadedBinarySetKey(userId)).apply()
                repository?.purgeUserWorkspace(userId)
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Account deletion failed", e)
                val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
                val errMsg = if (raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("timeout") || raw.contains("connect")) {
                    "İnternet bağlantısı kurulamadı. Lütfen bağlantınızı kontrol edip tekrar deneyin."
                } else {
                    "Hesap silme işlemi tamamlanamadı. Lütfen bağlantınızı kontrol edip tekrar deneyin."
                }
                Result.failure(Exception(errMsg))
            }
        }

        if (deleteResult.isFailure) {
            return@withContext deleteResult
        }

        signOut()
        Result.success(Unit)
    }

    private fun encodeDocType(doc: Document): String {
        return if (doc.type == DocumentType.NOTEBOOK) {
            "NOTEBOOK:${doc.defaultTemplate.name}"
        } else {
            doc.type.name
        }
    }

    private fun decodeDocType(rawType: String): Pair<DocumentType, PageTemplate> {
        if (rawType.startsWith("NOTEBOOK")) {
            val templatePart = rawType.substringAfter(":", "GRID")
            val template = try {
                PageTemplate.valueOf(templatePart)
            } catch (_: Exception) {
                PageTemplate.GRID
            }
            return DocumentType.NOTEBOOK to template
        }
        val docType = try {
            DocumentType.valueOf(rawType)
        } catch (_: Exception) {
            DocumentType.NOTEBOOK
        }
        return docType to PageTemplate.GRID
    }

    private fun remoteStoragePathForDoc(userId: String, docId: String, type: DocumentType): String? {
        return when (type) {
            DocumentType.PDF -> "$userId/$docId.pdf"
            DocumentType.IMAGE -> "$userId/$docId.jpg"
            DocumentType.NOTEBOOK -> null
        }
    }

    private fun uploadedBinarySetKey(userId: String): String = "uploaded_binaries_$userId"

    private fun isBinaryMarkedUploaded(userId: String, docId: String, fileSize: Long): Boolean {
        val current = prefs.getStringSet(uploadedBinarySetKey(userId), emptySet()) ?: emptySet()
        return current.contains("$docId:$fileSize")
    }

    private fun markBinaryUploaded(userId: String, docId: String, fileSize: Long) {
        val key = uploadedBinarySetKey(userId)
        val updated = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
        updated.removeAll { it.startsWith("$docId:") }
        updated.add("$docId:$fileSize")
        prefs.edit().putStringSet(key, updated).apply()
    }

    private fun unmarkBinaryUploaded(userId: String, docId: String) {
        val key = uploadedBinarySetKey(userId)
        val updated = HashSet(prefs.getStringSet(key, emptySet()) ?: emptySet())
        if (updated.removeAll { it.startsWith("$docId:") }) {
            prefs.edit().putStringSet(key, updated).apply()
        }
    }

    private suspend fun uploadDocumentBinaryIfNeeded(
        c: SupabaseClient,
        userId: String,
        doc: Document,
        storageManager: StorageManager
    ) {
        val remotePath = remoteStoragePathForDoc(userId, doc.id, doc.type) ?: return
        val localFile = storageManager.resolveDocumentFile(doc) ?: return
        val fileSize = localFile.length()
        if (fileSize <= 0L || fileSize > MAX_CLOUD_BINARY_BYTES) return
        if (isBinaryMarkedUploaded(userId, doc.id, fileSize)) return

        try {
            val bytes = localFile.readBytes()
            c.storage.from(TABLET_FILES_BUCKET).upload(path = remotePath, data = bytes) {
                upsert = true
                contentType = when (doc.type) {
                    DocumentType.PDF -> io.ktor.http.ContentType.Application.Pdf
                    DocumentType.IMAGE -> io.ktor.http.ContentType.Image.JPEG
                    else -> io.ktor.http.ContentType.Application.OctetStream
                }
            }
            markBinaryUploaded(userId, doc.id, fileSize)
        } catch (e: Exception) {
            Log.w(TAG, "Binary upload skipped/deferred for ${doc.id}: ${e.message}")
        }
    }

    suspend fun ensureDocumentFileDownloaded(
        document: Document,
        storageManager: StorageManager,
        repository: NotesRepository? = null
    ): File? = withContext(Dispatchers.IO) {
        val existing = storageManager.resolveDocumentFile(document)
        if (existing != null) {
            return@withContext existing
        }

        val c = client ?: return@withContext null
        val userId = resolveAuthenticatedUserId(c) ?: return@withContext null
        val remotePath = remoteStoragePathForDoc(userId, document.id, document.type) ?: return@withContext null

        try {
            val bytes = c.storage.from(TABLET_FILES_BUCKET).downloadAuthenticated(remotePath)
            if (bytes.isEmpty()) return@withContext null

            val savedFile = storageManager.saveDownloadedDocumentBytes(document.id, document.type, bytes)
            markBinaryUploaded(userId, document.id, savedFile.length())

            var thumbPath: String? = null
            var verifiedPageCount: Int? = null
            if (document.type == DocumentType.PDF) {
                var helper: PdfRendererHelper? = null
                try {
                    helper = PdfRendererHelper(savedFile)
                    verifiedPageCount = helper.pageCount.coerceAtLeast(1)
                    val thumbBmp = helper.renderThumbnail()
                    if (thumbBmp != null) {
                        thumbPath = storageManager.saveThumbnail(document.id, thumbBmp)
                    }
                } catch (_: Exception) {
                } finally {
                    try { helper?.close() } catch (_: Exception) {}
                }
            } else if (document.type == DocumentType.IMAGE) {
                thumbPath = savedFile.absolutePath
                verifiedPageCount = 1
            }

            repository?.attachLocalDocumentFiles(
                docId = document.id,
                filePath = savedFile.absolutePath,
                thumbnailPath = thumbPath,
                pageCount = verifiedPageCount
            )
            savedFile
        } catch (e: Exception) {
            Log.w(TAG, "Binary download unavailable for ${document.id}: ${e.message}")
            null
        }
    }

    suspend fun deleteRemoteFolder(folderId: String) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = resolveAuthenticatedUserId(c) ?: return@withContext
        try {
            c.postgrest["notsen_tablet_folders"].delete {
                filter {
                    eq("id", folderId)
                    eq("user_id", userId)
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun deleteRemoteDocument(docId: String) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = resolveAuthenticatedUserId(c) ?: return@withContext
        try {
            c.postgrest["notsen_tablet_docs"].delete {
                filter {
                    eq("id", docId)
                    eq("user_id", userId)
                }
            }
        } catch (_: Exception) {}
        try {
            c.storage.from(TABLET_FILES_BUCKET).delete(listOf("$userId/$docId.pdf", "$userId/$docId.jpg"))
        } catch (_: Exception) {}
        unmarkBinaryUploaded(userId, docId)
    }

    suspend fun syncAll(
        folders: List<Folder>,
        documents: List<Document>,
        storageManager: StorageManager,
        repository: NotesRepository? = null
    ) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val c = client
            if (c == null) {
                _syncState.value = SyncState.Error("Bulut yapılandırması eksik.")
                return@withLock
            }

            val userId = resolveAuthenticatedUserId(c)
            if (userId == null) {
                // If user has no active live token yet, keep Idle in guest mode or offline
                if (_currentUser.value == null) {
                    _syncState.value = SyncState.Idle
                }
                return@withLock
            }

            _syncState.value = SyncState.Syncing

            try {
                // 1. Apply local deletion tombstones on remote first so deleted items never resurrect
                if (repository != null) {
                    val deletedDocs = repository.getDeletedDocIdsSnapshot()
                    val deletedFolders = repository.getDeletedFolderIdsSnapshot()

                    if (deletedDocs.isNotEmpty()) {
                        c.postgrest["notsen_tablet_docs"].delete {
                            filter {
                                eq("user_id", userId)
                                isIn("id", deletedDocs.toList())
                            }
                        }
                        try {
                            val storagePaths = deletedDocs.flatMap { dId ->
                                unmarkBinaryUploaded(userId, dId)
                                listOf("$userId/$dId.pdf", "$userId/$dId.jpg")
                            }
                            c.storage.from(TABLET_FILES_BUCKET).delete(storagePaths)
                        } catch (_: Exception) {}
                    }
                    if (deletedFolders.isNotEmpty()) {
                        c.postgrest["notsen_tablet_folders"].delete {
                            filter {
                                eq("user_id", userId)
                                isIn("id", deletedFolders.toList())
                            }
                        }
                    }
                    if (deletedDocs.isNotEmpty() || deletedFolders.isNotEmpty()) {
                        repository.clearDeletedTombstones(deletedFolders, deletedDocs)
                    }
                }

                val remoteAnnTimestamps = mutableMapOf<String, Long>()

                // 2. Pull user's isolated folders, documents, files, and annotations from cloud
                if (repository != null) {
                    val remoteFolders = c.postgrest["notsen_tablet_folders"].select {
                        filter { eq("user_id", userId) }
                    }.decodeList<SupabaseTabletFolder>()

                    if (remoteFolders.isNotEmpty()) {
                        val mappedFolders = remoteFolders.map {
                            Folder(
                                id = it.id,
                                name = it.name,
                                colorHex = it.color_hex,
                                icon = it.icon,
                                createdAt = it.updated_at,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteFolders(mappedFolders)
                    }

                    // Seed starter folders ONLY if both local and remote folders are empty for this account
                    repository.ensureDefaultFoldersIfEmpty()

                    val remoteDocs = c.postgrest["notsen_tablet_docs"].select {
                        filter { eq("user_id", userId) }
                    }.decodeList<SupabaseTabletDoc>()

                    if (remoteDocs.isNotEmpty()) {
                        val mappedDocs = remoteDocs.map {
                            val (type, template) = decodeDocType(it.doc_type)
                            Document(
                                id = it.id,
                                folderId = it.folder_id,
                                title = it.title,
                                type = type,
                                pageCount = it.page_count.coerceAtLeast(1),
                                defaultTemplate = template,
                                createdAt = it.updated_at,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteDocs(mappedDocs)

                        // Restore any missing PDF/Image binary files from Supabase Storage automatically
                        for (doc in repository.documents.value) {
                            if (doc.type != DocumentType.NOTEBOOK && storageManager.resolveDocumentFile(doc) == null) {
                                ensureDocumentFileDownloaded(doc, storageManager, repository)
                            }
                        }
                    }

                    val remoteAnnotations = c.postgrest["notsen_tablet_annotations"].select {
                        filter { eq("user_id", userId) }
                    }.decodeList<SupabaseTabletAnnotation>()

                    for (ann in remoteAnnotations) {
                        remoteAnnTimestamps[ann.id] = ann.updated_at
                        val localFile = storageManager.getAnnotationFile(ann.doc_id, ann.page_index)
                        val localModified = if (localFile.exists()) localFile.lastModified() else 0L
                        val shouldUpdateLocal = !localFile.exists() || ann.updated_at > (localModified + 1500L)
                        if (shouldUpdateLocal && ann.strokes_json.isNotEmpty()) {
                            try {
                                val decoded = json.decodeFromString<List<DrawingStroke>>(ann.strokes_json)
                                storageManager.savePageAnnotations(
                                    docId = ann.doc_id,
                                    pageIndex = ann.page_index,
                                    strokes = decoded,
                                    preserveTimestampMs = ann.updated_at
                                )
                            } catch (_: Exception) {}
                        }
                    }
                }

                // 3. Upload merged local folders for this user
                val latestFolders = repository?.folders?.value ?: folders
                val latestDocs = repository?.documents?.value ?: documents
                val validFolderIds = latestFolders.map { it.id }.toSet()

                if (latestFolders.isNotEmpty()) {
                    val sbFolders = latestFolders.map {
                        SupabaseTabletFolder(
                            id = it.id,
                            user_id = userId,
                            name = it.name,
                            color_hex = it.colorHex,
                            icon = it.icon,
                            updated_at = it.updatedAt
                        )
                    }
                    c.postgrest["notsen_tablet_folders"].upsert(sbFolders)
                }

                // 4. Upload merged local documents metadata & PDF/Image binary files
                if (latestDocs.isNotEmpty()) {
                    val sbDocs = latestDocs.map {
                        SupabaseTabletDoc(
                            id = it.id,
                            user_id = userId,
                            folder_id = it.folderId?.takeIf { fid -> fid in validFolderIds },
                            title = it.title,
                            doc_type = encodeDocType(it),
                            page_count = it.pageCount.coerceAtLeast(1),
                            updated_at = it.updatedAt
                        )
                    }
                    c.postgrest["notsen_tablet_docs"].upsert(sbDocs)

                    for (doc in latestDocs) {
                        if (doc.type != DocumentType.NOTEBOOK) {
                            uploadDocumentBinaryIfNeeded(c, userId, doc, storageManager)
                        }
                    }
                }

                // 5. Upload ONLY new or modified local page annotations (prevents overwriting newer data)
                val annotationsToUpload = mutableListOf<SupabaseTabletAnnotation>()
                for (doc in latestDocs) {
                    for (p in 0 until doc.pageCount) {
                        if (storageManager.hasPageAnnotationFile(doc.id, p)) {
                            val annId = "${doc.id}_p$p"
                            val fileModified = storageManager.getAnnotationFile(doc.id, p).lastModified()
                            val effectiveLocalTs = if (fileModified > 0L) fileModified else System.currentTimeMillis()
                            val remoteTs = remoteAnnTimestamps[annId]

                            if (remoteTs == null || effectiveLocalTs > (remoteTs + 1500L)) {
                                val strokes = storageManager.loadPageAnnotations(doc.id, p)
                                val strokesJson = json.encodeToString(strokes)
                                annotationsToUpload.add(
                                    SupabaseTabletAnnotation(
                                        id = annId,
                                        user_id = userId,
                                        doc_id = doc.id,
                                        page_index = p,
                                        strokes_json = strokesJson,
                                        updated_at = effectiveLocalTs
                                    )
                                )
                            }
                        }
                    }
                }
                if (annotationsToUpload.isNotEmpty()) {
                    c.postgrest["notsen_tablet_annotations"].upsert(annotationsToUpload)
                }

                val now = System.currentTimeMillis()
                prefs.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
                _lastSyncTimestamp.value = now
                _syncState.value = SyncState.Success("Bulut senkronizasyonu tamamlandı", now)
            } catch (e: Exception) {
                e.printStackTrace()
                // Still ensure user has local folders if first-time sync failed offline
                repository?.ensureDefaultFoldersIfEmpty()
                _syncState.value = SyncState.Error("Senkronizasyon tamamlanamadı. Bağlantınızı kontrol edin.")
            }
        }
    }

    suspend fun syncSingleDocument(
        document: Document,
        storageManager: StorageManager,
        validFolderIds: Set<String>? = null
    ) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = resolveAuthenticatedUserId(c) ?: return@withContext
        try {
            val safeFolderId = if (validFolderIds != null) {
                document.folderId?.takeIf { it in validFolderIds }
            } else {
                document.folderId
            }

            val sbDoc = SupabaseTabletDoc(
                id = document.id,
                user_id = userId,
                folder_id = safeFolderId,
                title = document.title,
                doc_type = encodeDocType(document),
                page_count = document.pageCount.coerceAtLeast(1),
                updated_at = System.currentTimeMillis()
            )
            c.postgrest["notsen_tablet_docs"].upsert(listOf(sbDoc))

            if (document.type != DocumentType.NOTEBOOK) {
                uploadDocumentBinaryIfNeeded(c, userId, document, storageManager)
            }

            val annotations = mutableListOf<SupabaseTabletAnnotation>()
            for (p in 0 until document.pageCount) {
                if (storageManager.hasPageAnnotationFile(document.id, p)) {
                    val strokes = storageManager.loadPageAnnotations(document.id, p)
                    val fileModified = storageManager.getAnnotationFile(document.id, p).lastModified()
                    val effectiveTs = if (fileModified > 0L) fileModified else System.currentTimeMillis()
                    val strokesJson = json.encodeToString(strokes)
                    annotations.add(
                        SupabaseTabletAnnotation(
                            id = "${document.id}_p$p",
                            user_id = userId,
                            doc_id = document.id,
                            page_index = p,
                            strokes_json = strokesJson,
                            updated_at = effectiveTs
                        )
                    )
                }
            }
            if (annotations.isNotEmpty()) {
                c.postgrest["notsen_tablet_annotations"].upsert(annotations)
            }

            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_SYNC_MS, now).apply()
            _lastSyncTimestamp.value = now
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun syncFolder(folder: Folder) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = resolveAuthenticatedUserId(c) ?: return@withContext
        try {
            val sbFolder = SupabaseTabletFolder(
                id = folder.id,
                user_id = userId,
                name = folder.name,
                color_hex = folder.colorHex,
                icon = folder.icon,
                updated_at = folder.updatedAt
            )
            c.postgrest["notsen_tablet_folders"].upsert(listOf(sbFolder))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
