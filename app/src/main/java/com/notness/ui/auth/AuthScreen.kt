package com.notness.ui.auth

import com.notness.ui.theme.PillShape
import com.notness.ui.theme.LocalNotnessTheme
import com.notness.ui.theme.NotnessFonts
import com.notness.ui.theme.NotnessLogoMark
import com.notness.ui.theme.NotnessTitleGradient
import com.notness.ui.theme.NotnessTokens
import com.notness.ui.theme.ambientGlow
import com.notness.ui.theme.glass
import com.notness.ui.theme.glowShadow
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.rotate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notness.NotnessApplication
import com.notness.R
import com.notness.data.repository.AccountAlreadyExistsException
import com.notness.data.repository.AuthCancelledException
import com.notness.data.repository.OAuthSignInResult
import com.notness.data.repository.SignUpResult
import kotlinx.coroutines.launch

enum class AuthHelperAction {
    NONE,
    SWITCH_TO_SIGN_IN,
    RESEND_CONFIRMATION
}

@Composable
fun GoogleLogo(modifier: Modifier = Modifier.size(20.dp)) {
    Image(
        painter = painterResource(id = R.drawable.ic_google),
        contentDescription = "Google Logo",
        modifier = modifier
    )
}

@Composable
fun GitHubLogo(
    modifier: Modifier = Modifier.size(20.dp),
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Icon(
        painter = painterResource(id = R.drawable.ic_github),
        contentDescription = "GitHub Logo",
        tint = tint,
        modifier = modifier
    )
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit,
    canGoBack: Boolean = false,
    onBack: () -> Unit = {}
) {
    if (canGoBack) {
        BackHandler(onBack = onBack)
    }

    val app = NotnessApplication.instance
    val syncManager = app.supabaseSyncManager
    val scope = rememberCoroutineScope()
    val authCallbackError by syncManager.authCallbackError.collectAsState()

    var isSignUpTab by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorAction by remember { mutableStateOf(AuthHelperAction.NONE) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var pendingEmailConfirmation by remember { mutableStateOf<String?>(null) }
    var isResendingEmail by remember { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }

    LaunchedEffect(authCallbackError) {
        val cbError = authCallbackError
        if (!cbError.isNullOrBlank()) {
            errorMessage = cbError
            errorAction = AuthHelperAction.NONE
            syncManager.clearAuthCallbackError()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .ambientGlow(MaterialTheme.colorScheme.primary, LocalNotnessTheme.current.isDark),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (canGoBack) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onBack,
                        enabled = !isLoading,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Notlarıma Dön",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // App Logo & Header
            Spacer(modifier = Modifier.height(8.dp))
            NotnessLogoMark(size = 68.dp)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Notness",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 42.sp,
                    letterSpacing = (-0.05).em,
                    brush = if (LocalNotnessTheme.current.isDark) NotnessTitleGradient else null
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Defterin artık tablette",
                fontFamily = NotnessFonts.Hand,
                fontSize = 24.sp,
                color = LocalNotnessTheme.current.accentHover,
                modifier = Modifier.rotate(-2f)
            )
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Tablet Ders Notu & PDF Çalışma Alanı",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Main Card Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                    .border(1.dp, NotnessTokens.lineStrong, RoundedCornerShape(28.dp))
                    .padding(22.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Google OAuth Button
                    Button(
                        onClick = {
                            isLoading = true
                            errorMessage = null
                            errorAction = AuthHelperAction.NONE
                            successMessage = null
                            scope.launch {
                                val res = syncManager.signInWithGoogle()
                                isLoading = false
                                res.fold(
                                    onSuccess = { oauthResult ->
                                        if (oauthResult is OAuthSignInResult.SignedInImmediately) {
                                            onAuthSuccess()
                                        }
                                    },
                                    onFailure = { ex ->
                                        if (ex !is AuthCancelledException) {
                                            errorMessage = ex.localizedMessage ?: "Google ile giriş başlatılamadı."
                                        }
                                    }
                                )
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = PillShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        GoogleLogo(modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Google ile Devam Et",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // GitHub OAuth Button (Notness Ecosystem Parity)
                    Button(
                        onClick = {
                            isLoading = true
                            errorMessage = null
                            errorAction = AuthHelperAction.NONE
                            successMessage = null
                            scope.launch {
                                val res = syncManager.signInWithGitHub()
                                isLoading = false
                                res.fold(
                                    onSuccess = { oauthResult ->
                                        if (oauthResult is OAuthSignInResult.SignedInImmediately) {
                                            onAuthSuccess()
                                        }
                                    },
                                    onFailure = { ex ->
                                        if (ex !is AuthCancelledException) {
                                            errorMessage = ex.localizedMessage ?: "GitHub ile giriş başlatılamadı."
                                        }
                                    }
                                )
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = PillShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        GitHubLogo(modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "GitHub ile Devam Et",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Divider with "veya e-posta ile"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                        Text(
                            text = "veya e-posta ile",
                            modifier = Modifier.padding(horizontal = 10.dp),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Segmented Tabs: Giriş Yap / Kayıt Ol
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PillShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(PillShape)
                                .background(if (!isSignUpTab) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable {
                                    isSignUpTab = false
                                    errorMessage = null
                                    errorAction = AuthHelperAction.NONE
                                    successMessage = null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Giriş Yap",
                                fontWeight = if (!isSignUpTab) FontWeight.Bold else FontWeight.Medium,
                                color = if (!isSignUpTab) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(PillShape)
                                .background(if (isSignUpTab) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable {
                                    isSignUpTab = true
                                    errorMessage = null
                                    errorAction = AuthHelperAction.NONE
                                    successMessage = null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Kayıt Ol",
                                fontWeight = if (isSignUpTab) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSignUpTab) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    }

                    // Email Confirmation Notice Banner
                    if (pendingEmailConfirmation != null) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Email,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Onay E-postası Gönderildi",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                                IconButton(
                                    onClick = { pendingEmailConfirmation = null },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Kapat",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Hesabınız oluşturuldu! '$pendingEmailConfirmation' adresine bir doğrulama bağlantısı gönderdik.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 18.sp
                                )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Lütfen gelen kutunuzdaki (veya spam klasöründeki) bağlantıya tıklayarak hesabınızı onaylayın, ardından giriş yapın.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val targetEmail = pendingEmailConfirmation ?: email
                                    if (targetEmail.isNotBlank()) {
                                        isResendingEmail = true
                                        scope.launch {
                                            val res = syncManager.resendConfirmationEmail(targetEmail)
                                            isResendingEmail = false
                                            res.fold(
                                                onSuccess = {
                                                    successMessage = "Doğrulama e-postası tekrar gönderildi. Lütfen gelen kutunuzu kontrol edin."
                                                },
                                                onFailure = { ex ->
                                                    errorMessage = ex.localizedMessage ?: "Tekrar gönderilemedi."
                                                }
                                            )
                                        }
                                    }
                                },
                                enabled = !isResendingEmail,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(
                                    text = if (isResendingEmail) "Gönderiliyor..." else "Onay E-postasını Tekrar Gönder",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = if (isSignUpTab) "Yeni bir Notness hesabı oluşturun" else "Notness hesabınızla giriş yapın",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isSignUpTab) {
                            "Tek hesapla Notness uygulamasını tüm cihazlarınızda senkronize olarak kullanabilirsiniz."
                        } else {
                            "Mevcut Notness hesabınızla doğrudan oturum açabilirsiniz."
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Email Field
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                            errorAction = AuthHelperAction.NONE
                        },
                        label = { Text("E-posta Adresi") },
                        placeholder = { Text("ornek@eposta.com") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (email.isNotBlank() && !email.contains("@")) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Lütfen geçerli bir e-posta adresi girin (örn. ornek@eposta.com)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Password Field
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                            errorAction = AuthHelperAction.NONE
                        },
                        label = { Text("Şifre") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "Gizle" else "Göster",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedLabelColor = MaterialTheme.colorScheme.primary,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Forgot Password link for existing users
                    if (!isSignUpTab) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { showForgotPasswordDialog = true },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Şifremi Unuttum?",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Password Confirm (Sign Up Only)
                    if (isSignUpTab) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = passwordConfirm,
                            onValueChange = {
                                passwordConfirm = it
                                errorMessage = null
                                errorAction = AuthHelperAction.NONE
                            },
                            label = { Text("Şifre Tekrar") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = MaterialTheme.colorScheme.primary,
                                cursorColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Error Message Box
                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 18.sp
                            )

                            if (errorAction == AuthHelperAction.SWITCH_TO_SIGN_IN) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        isSignUpTab = false
                                        errorMessage = null
                                        errorAction = AuthHelperAction.NONE
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = PillShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = "Giriş Yap Sekmesine Geç",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            } else if (errorAction == AuthHelperAction.RESEND_CONFIRMATION) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        if (email.isNotBlank()) {
                                            isResendingEmail = true
                                            scope.launch {
                                                val res = syncManager.resendConfirmationEmail(email)
                                                isResendingEmail = false
                                                res.fold(
                                                    onSuccess = {
                                                        successMessage = "Doğrulama e-postası tekrar gönderildi. Lütfen gelen kutunuzu (ve spam klasörünüzü) kontrol edin."
                                                        errorMessage = null
                                                        errorAction = AuthHelperAction.NONE
                                                    },
                                                    onFailure = { ex ->
                                                        errorMessage = ex.localizedMessage ?: "Tekrar gönderilemedi."
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    enabled = !isResendingEmail,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = PillShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = if (isResendingEmail) "Gönderiliyor..." else "Onay E-postasını Tekrar Gönder",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Success Message Box
                    if (successMessage != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF10B981).copy(alpha = 0.12f))
                                .border(1.dp, Color(0xFF10B981).copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = successMessage ?: "",
                                color = Color(0xFF10B981),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary Action Button (Giriş Yap / Kayıt Ol)
                    Button(
                        onClick = {
                            val trimmedEmail = email.trim()
                            if (trimmedEmail.isBlank() || password.isBlank()) {
                                errorMessage = "Lütfen e-posta adresinizi ve şifrenizi girin."
                                errorAction = AuthHelperAction.NONE
                                return@Button
                            }
                            if (!trimmedEmail.contains("@") || !trimmedEmail.substringAfter("@").contains(".")) {
                                errorMessage = "Lütfen geçerli bir e-posta adresi girin."
                                errorAction = AuthHelperAction.NONE
                                return@Button
                            }
                            if (isSignUpTab && password != passwordConfirm) {
                                errorMessage = "Girdiğiniz şifreler birbiriyle eşleşmiyor."
                                errorAction = AuthHelperAction.NONE
                                return@Button
                            }
                            if (password.length < 6) {
                                errorMessage = "Şifreniz en az 6 karakter olmalıdır."
                                errorAction = AuthHelperAction.NONE
                                return@Button
                            }

                            isLoading = true
                            errorMessage = null
                            errorAction = AuthHelperAction.NONE
                            successMessage = null

                            scope.launch {
                                if (isSignUpTab) {
                                    val res = syncManager.signUp(trimmedEmail, password)
                                    isLoading = false
                                    res.fold(
                                        onSuccess = { result ->
                                            when (result) {
                                                is SignUpResult.LoggedIn -> {
                                                    successMessage = "Hesabınız oluşturuldu! Giriş yapılıyor..."
                                                    onAuthSuccess()
                                                }
                                                is SignUpResult.ConfirmationRequired -> {
                                                    pendingEmailConfirmation = result.email
                                                    isSignUpTab = false
                                                    errorMessage = null
                                                    errorAction = AuthHelperAction.NONE
                                                    successMessage = null
                                                }
                                            }
                                        },
                                        onFailure = { ex ->
                                            errorMessage = ex.localizedMessage ?: "Kayıt işlemi tamamlanamadı."
                                            errorAction = if (ex is AccountAlreadyExistsException) {
                                                AuthHelperAction.SWITCH_TO_SIGN_IN
                                            } else {
                                                AuthHelperAction.NONE
                                            }
                                        }
                                    )
                                } else {
                                    val res = syncManager.signIn(trimmedEmail, password)
                                    isLoading = false
                                    res.fold(
                                        onSuccess = {
                                            successMessage = "Giriş başarılı!"
                                            onAuthSuccess()
                                        },
                                        onFailure = { ex ->
                                            val msg = ex.localizedMessage ?: "Giriş yapılamadı. Lütfen bilgilerinizi kontrol edin."
                                            errorMessage = msg
                                            errorAction = if (msg.contains("doğrulanmamış", ignoreCase = true)) {
                                                AuthHelperAction.RESEND_CONFIRMATION
                                            } else {
                                                AuthHelperAction.NONE
                                            }
                                        }
                                    )
                                }
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = PillShape,
                        modifier = Modifier
                            .glowShadow(MaterialTheme.colorScheme.primary)
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = if (isSignUpTab) "Kayıt Ol ve Başla" else "Giriş Yap",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Divider with "veya"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = "veya",
                            modifier = Modifier.padding(horizontal = 12.dp),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Guest Mode Button
                    OutlinedButton(
                        onClick = onContinueAsGuest,
                        enabled = !isLoading,
                        shape = PillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = "Misafir Olarak Devam Et (Çevrimdışı)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Ecosystem Security Badge (site .badge)
            Row(
                modifier = Modifier
                    .glass(PillShape, MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), NotnessTokens.lineStrong)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tek Notness Hesabı • Kişisel İzole Bulut Koruması",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    // Forgot Password Recovery Dialog
    if (showForgotPasswordDialog) {
        var resetEmail by remember { mutableStateOf(email) }
        var resetLoading by remember { mutableStateOf(false) }
        var resetMessage by remember { mutableStateOf<String?>(null) }
        var resetError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!resetLoading) showForgotPasswordDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Şifre Sıfırlama Bağlantısı",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Notness hesabınıza bağlı e-posta adresinizi girin. Size şifre yenileme bağlantısı göndereceğiz. Bağlantıya tıkladığınızda uygulama içinde yeni şifrenizi belirleyebilirsiniz.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            resetError = null
                        },
                        label = { Text("E-posta Adresi") },
                        placeholder = { Text("ornek@eposta.com") },
                        leadingIcon = {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (resetError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = resetError ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }

                    if (resetMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = resetMessage ?: "", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = resetEmail.trim()
                        if (target.isBlank() || !target.contains("@")) {
                            resetError = "Lütfen geçerli bir e-posta adresi girin."
                            return@Button
                        }
                        resetLoading = true
                        resetError = null
                        resetMessage = null
                        scope.launch {
                            val res = syncManager.resetPasswordForEmail(target)
                            resetLoading = false
                            res.fold(
                                onSuccess = {
                                    resetMessage = "Şifre sıfırlama bağlantısı gönderildi! Lütfen gelen kutunuzu kontrol edin."
                                },
                                onFailure = { ex ->
                                    resetError = ex.localizedMessage ?: "Bağlantı gönderilemedi."
                                }
                            )
                        }
                    },
                    enabled = !resetLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = PillShape
                ) {
                    if (resetLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Bağlantı Gönder", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    enabled = !resetLoading
                ) {
                    Text("Kapat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}
