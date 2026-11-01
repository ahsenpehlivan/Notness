package com.notsen.agust.data.repository

import android.content.Context
import android.content.Intent
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.notsen.agust.BuildConfig
import com.notsen.agust.data.model.Document
import com.notsen.agust.data.model.DocumentType
import com.notsen.agust.data.model.DrawingStroke
import com.notsen.agust.data.model.Folder
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
    data class Success(val message: String) : SyncState()
    data class Error(val error: String) : SyncState()
}

sealed class SignUpResult {
    data class LoggedIn(val email: String) : SignUpResult()
    data class ConfirmationRequired(val email: String) : SignUpResult()
}

class SupabaseSyncManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("notsen_auth_prefs", Context.MODE_PRIVATE)

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _currentUser = MutableStateFlow<UserInfo?>(null)
    val currentUser: StateFlow<UserInfo?> = _currentUser.asStateFlow()

    private val _isGuestMode = MutableStateFlow(prefs.getBoolean("is_guest_mode", false))
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    fun setGuestMode(isGuest: Boolean) {
        prefs.edit().putBoolean("is_guest_mode", isGuest).apply()
        _isGuestMode.value = isGuest
    }

    private val client: SupabaseClient? by lazy {
        try {
            if (BuildConfig.SUPABASE_URL.isNotEmpty() && BuildConfig.SUPABASE_ANON_KEY.isNotEmpty()) {
                val sb = createSupabaseClient(
                    supabaseUrl = BuildConfig.SUPABASE_URL,
                    supabaseKey = BuildConfig.SUPABASE_ANON_KEY
                ) {
                    install(Postgrest)
                    install(Auth) {
                        scheme = "notsen"
                        host = "login"
                    }
                }

                scope.launch {
                    try {
                        sb.auth.sessionStatus.collect { status ->
                            when (status) {
                                is SessionStatus.Authenticated -> {
                                    _currentUser.value = sb.auth.currentUserOrNull()
                                }
                                is SessionStatus.NotAuthenticated -> {
                                    _currentUser.value = null
                                }
                                else -> {}
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                sb
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun handleAuthDeeplink(intent: Intent?) {
        val c = client ?: return
        val data = intent?.data ?: return
        if (data.scheme == "notsen" && data.host == "login") {
            try {
                c.handleDeeplinks(
                    intent = intent,
                    onSessionSuccess = { session ->
                        _currentUser.value = session.user
                        setGuestMode(false)
                    },
                    onError = { error ->
                        error.printStackTrace()
                    }
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun signInWithGoogleNative(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()

        if (clientId.isEmpty()) {
            return@withContext Result.failure(
                Exception(
                    "Google Web Client ID yapılandırılmamış. Lütfen local.properties dosyasına GOOGLE_WEB_CLIENT_ID ekleyin."
                )
            )
        }

        try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(context, request)
            val credential = result.credential

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken

                c.auth.signInWith(IDToken) {
                    this.provider = Google
                    this.idToken = idToken
                }

                val user = c.auth.currentUserOrNull()
                _currentUser.value = user
                setGuestMode(false)
                Result.success(Unit)
            } else {
                Result.failure(Exception("Google kimlik doğrulaması tamamlanamadı."))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(Exception("Giriş işlemi iptal edildi."))
        } catch (e: Exception) {
            val raw = e.message ?: e.localizedMessage ?: ""
            val clean = when {
                raw.contains("16:") || raw.contains("Canceled", ignoreCase = true) || raw.contains("cancelled", ignoreCase = true) ->
                    "Giriş işlemi kullanıcı tarafından iptal edildi."
                raw.contains("10:") || raw.contains("Developer error", ignoreCase = true) ->
                    "Google Client ID / SHA-1 yapılandırma hatası. Lütfen Google Cloud Console'da SHA-1 parmak izinizi kontrol edin."
                else -> "Google ile giriş yapılamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}"
            }
            Result.failure(Exception(clean))
        }
    }

    suspend fun signInWithGoogle(): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.signInWith(Google)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Google ile giriş başlatılamadı."))
        }
    }

    suspend fun sendMagicLink(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            val cleanEmail = email.trim()
            c.auth.signInWith(OTP) {
                this.email = cleanEmail
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Giriş bağlantısı gönderilemedi."))
        }
    }

    val isUserLoggedIn: Boolean
        get() = _currentUser.value != null

    private fun sanitizeAuthError(e: Exception, isSignUp: Boolean): Exception {
        val raw = (e.message ?: e.localizedMessage ?: "").lowercase()
        val clean = when {
            raw.contains("email not confirmed") ->
                "E-posta adresi henüz doğrulanmamış. Lütfen gelen kutunuzdaki (veya spam klasöründeki) onay linkine tıklayın."
            raw.contains("invalid login credentials") || raw.contains("invalid_credentials") ->
                "E-posta veya şifre uyuşmuyor. Eğer web sitemizde Google ile kayıt olduysanız lütfen 'Google ile Devam Et' butonunu kullanın veya 'Şifremi Sıfırla' bağlantısıyla şifre belirleyin."
            raw.contains("user already registered") || raw.contains("already registered") ->
                "Bu e-posta adresiyle zaten kayıtlı bir Notsen hesabı var! Lütfen 'Giriş Yap' sekmesinden şifrenizle veya 'Google ile Devam Et' seçeneğiyle oturum açın."
            raw.contains("password should be at least") || raw.contains("password is too short") ->
                "Şifreniz çok kısa. Lütfen en az 6 karakterli bir şifre girin."
            raw.contains("invalid email") || raw.contains("email address is invalid") || raw.contains("unable to validate email") ->
                "Lütfen geçerli bir e-posta adresi girin."
            raw.contains("network") || raw.contains("unable to resolve host") || raw.contains("timeout") || raw.contains("connect") ->
                "İnternet bağlantısı kurulamadı. Lütfen tabletinizin internet bağlantısını kontrol edin."
            isSignUp ->
                "Kayıt işlemi tamamlanamadı. Eğer daha önce web'de hesap açtıysanız 'Giriş Yap' sekmesini kullanabilirsiniz."
            else ->
                "Giriş yapılamadı. Lütfen bilgilerinizi kontrol edip tekrar deneyin."
        }
        return Exception(clean)
    }

    suspend fun signUp(email: String, pass: String): Result<SignUpResult> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            val cleanEmail = email.trim()
            val cleanPass = pass.trim()
            c.auth.signUpWith(Email) {
                this.email = cleanEmail
                this.password = cleanPass
            }
            
            var user = c.auth.currentUserOrNull()
            var session = c.auth.currentSessionOrNull()

            // If no active session yet, test if an immediate sign-in succeeds
            if (session == null || user == null) {
                try {
                    c.auth.signInWith(Email) {
                        this.email = cleanEmail
                        this.password = cleanPass
                    }
                    user = c.auth.currentUserOrNull()
                    session = c.auth.currentSessionOrNull()
                } catch (_: Exception) {
                    // Confirmation is required
                }
            }

            if (session != null && user != null) {
                _currentUser.value = user
                setGuestMode(false)
                Result.success(SignUpResult.LoggedIn(user.email ?: cleanEmail))
            } else {
                // Email confirmation is required by Supabase settings
                Result.success(SignUpResult.ConfirmationRequired(cleanEmail))
            }
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = true))
        }
    }

    suspend fun resendConfirmationEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception("Doğrulama e-postası tekrar gönderilemedi. Lütfen biraz sonra tekrar deneyin."))
        }
    }

    suspend fun resetPasswordForEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.resetPasswordForEmail(email.trim())
            Result.success(Unit)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: ""
            val cleanMsg = when {
                msg.contains("rate limit", ignoreCase = true) ->
                    "Çok fazla istek gönderildi. Lütfen bir süre sonra tekrar deneyin."
                else -> "Şifre sıfırlama bağlantısı gönderilemedi. Lütfen e-posta adresinizi kontrol edin."
            }
            Result.failure(Exception(cleanMsg))
        }
    }

    suspend fun signIn(email: String, pass: String): Result<String> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.signInWith(Email) {
                this.email = email.trim()
                this.password = pass.trim()
            }
            val user = c.auth.currentUserOrNull()
            _currentUser.value = user
            setGuestMode(false)
            Result.success("Giriş başarılı: ${user?.email ?: email.trim()}")
        } catch (e: Exception) {
            Result.failure(sanitizeAuthError(e, isSignUp = false))
        }
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.signOut()
            _currentUser.value = null
            setGuestMode(false)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Çıkış yapılırken bir hata oluştu."))
        }
    }

    suspend fun updatePassword(newPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext Result.failure(Exception("Supabase bağlantısı kurulamadı."))
        try {
            c.auth.updateUser {
                password = newPassword.trim()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Şifre güncellenemedi."))
        }
    }

    suspend fun syncAll(
        folders: List<Folder>,
        documents: List<Document>,
        storageManager: StorageManager,
        repository: NotesRepository? = null
    ) = withContext(Dispatchers.IO) {
        val c = client
        if (c == null) {
            _syncState.value = SyncState.Error("Supabase URL veya Anon Key yapılandırılmamış")
            return@withContext
        }

        val user = c.auth.currentUserOrNull()
        if (user == null) {
            _syncState.value = SyncState.Error("Bulut eşitleme için lütfen hesabınıza giriş yapın.")
            return@withContext
        }
        val userId = user.id

        _syncState.value = SyncState.Syncing

        try {
            // 1. Sync Folders (Upload)
            val sbFolders = folders.map {
                SupabaseTabletFolder(
                    id = it.id,
                    user_id = userId,
                    name = it.name,
                    color_hex = it.colorHex,
                    icon = it.icon,
                    updated_at = it.updatedAt
                )
            }
            if (sbFolders.isNotEmpty()) {
                c.postgrest["notsen_tablet_folders"].upsert(sbFolders)
            }

            // 2. Sync Documents metadata (Upload)
            val sbDocs = documents.map {
                SupabaseTabletDoc(
                    id = it.id,
                    user_id = userId,
                    folder_id = it.folderId,
                    title = it.title,
                    doc_type = it.type.name,
                    page_count = it.pageCount,
                    updated_at = it.updatedAt
                )
            }
            if (sbDocs.isNotEmpty()) {
                c.postgrest["notsen_tablet_docs"].upsert(sbDocs)
            }

            // 3. Sync Drawings / Annotations for each document (Upload)
            val annotationsToUpload = mutableListOf<SupabaseTabletAnnotation>()
            for (doc in documents) {
                for (p in 0 until doc.pageCount) {
                    val strokes = storageManager.loadPageAnnotations(doc.id, p)
                    if (strokes.isNotEmpty()) {
                        val strokesJson = json.encodeToString(strokes)
                        annotationsToUpload.add(
                            SupabaseTabletAnnotation(
                                id = "${doc.id}_p$p",
                                user_id = userId,
                                doc_id = doc.id,
                                page_index = p,
                                strokes_json = strokesJson,
                                updated_at = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            if (annotationsToUpload.isNotEmpty()) {
                c.postgrest["notsen_tablet_annotations"].upsert(annotationsToUpload)
            }

            // 4. Download / Pull from Cloud (Restore user's isolated items from remote)
            try {
                if (repository != null) {
                    val remoteFolders = c.postgrest["notsen_tablet_folders"].select().decodeList<SupabaseTabletFolder>()
                    if (remoteFolders.isNotEmpty()) {
                        val mappedFolders = remoteFolders.map {
                            Folder(
                                id = it.id,
                                name = it.name,
                                colorHex = it.color_hex,
                                icon = it.icon,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteFolders(mappedFolders)
                    }

                    val remoteDocs = c.postgrest["notsen_tablet_docs"].select().decodeList<SupabaseTabletDoc>()
                    if (remoteDocs.isNotEmpty()) {
                        val mappedDocs = remoteDocs.map {
                            val type = try {
                                DocumentType.valueOf(it.doc_type)
                            } catch (_: Exception) {
                                DocumentType.NOTEBOOK
                            }
                            Document(
                                id = it.id,
                                folderId = it.folder_id,
                                title = it.title,
                                type = type,
                                pageCount = it.page_count,
                                updatedAt = it.updated_at
                            )
                        }
                        repository.mergeRemoteDocs(mappedDocs)
                    }

                    // Download missing page annotations
                    val remoteAnnotations = c.postgrest["notsen_tablet_annotations"].select().decodeList<SupabaseTabletAnnotation>()
                    for (ann in remoteAnnotations) {
                        val localStrokes = storageManager.loadPageAnnotations(ann.doc_id, ann.page_index)
                        if (localStrokes.isEmpty() && ann.strokes_json.isNotEmpty() && ann.strokes_json != "[]") {
                            try {
                                val decoded = json.decodeFromString<List<DrawingStroke>>(ann.strokes_json)
                                storageManager.savePageAnnotations(ann.doc_id, ann.page_index, decoded)
                            } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            _syncState.value = SyncState.Success("Bulut senkronizasyonu tamamlandı")
        } catch (e: Exception) {
            _syncState.value = SyncState.Error("Senkronizasyon hatası: ${e.localizedMessage ?: "Bağlantı kurulamadı"}")
        }
    }

    suspend fun syncSingleDocument(
        document: Document,
        storageManager: StorageManager
    ) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = c.auth.currentUserOrNull()?.id ?: return@withContext
        try {
            // 1. Upsert document metadata
            val sbDoc = SupabaseTabletDoc(
                id = document.id,
                user_id = userId,
                folder_id = document.folderId,
                title = document.title,
                doc_type = document.type.name,
                page_count = document.pageCount,
                updated_at = document.updatedAt
            )
            c.postgrest["notsen_tablet_docs"].upsert(listOf(sbDoc))

            // 2. Collect and upsert all page annotations for this document
            val annotations = mutableListOf<SupabaseTabletAnnotation>()
            for (p in 0 until document.pageCount) {
                val strokes = storageManager.loadPageAnnotations(document.id, p)
                if (strokes.isNotEmpty()) {
                    val strokesJson = json.encodeToString(strokes)
                    annotations.add(
                        SupabaseTabletAnnotation(
                            id = "${document.id}_p$p",
                            user_id = userId,
                            doc_id = document.id,
                            page_index = p,
                            strokes_json = strokesJson,
                            updated_at = System.currentTimeMillis()
                        )
                    )
                }
            }
            if (annotations.isNotEmpty()) {
                c.postgrest["notsen_tablet_annotations"].upsert(annotations)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun syncFolder(folder: Folder) = withContext(Dispatchers.IO) {
        val c = client ?: return@withContext
        val userId = c.auth.currentUserOrNull()?.id ?: return@withContext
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
