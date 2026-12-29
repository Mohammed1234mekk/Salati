package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Patterns
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.screens.ProfileNameStore
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Pending cross-provider credential captured when Firebase reports an existing account with the same email. */
data class PendingAccountLink(
    val credential: AuthCredential,
    val email: String,
    val incomingProviderId: String
)

/** In-memory coordinator for pending account-linking prompts across screens (never persisted to disk). */
object AccountLinkCoordinator {
    private val _pendingLink = MutableStateFlow<PendingAccountLink?>(null)
    val pendingLink: StateFlow<PendingAccountLink?> = _pendingLink.asStateFlow()

    fun setPending(link: PendingAccountLink) {
        _pendingLink.value = link
    }

    fun clear() {
        _pendingLink.value = null
    }
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun isValidEmailFormat(email: String): Boolean {
    val trimmed = email.trim()
    return trimmed.length in 5..160 && Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
}

fun mapFirebaseAuthError(error: Throwable, isEnglish: Boolean): String {
    val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
    return when (code) {
        "ERROR_INVALID_EMAIL" ->
            if (isEnglish) "Invalid email address." else "البريد الإلكتروني غير صحيح."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
            if (isEnglish) "Incorrect email or password." else "البريد الإلكتروني أو كلمة المرور غير صحيحة."
        "ERROR_USER_NOT_FOUND" ->
            if (isEnglish) "No account found with this email." else "لا يوجد حساب مسجّل بهذا البريد الإلكتروني."
        "ERROR_EMAIL_ALREADY_IN_USE" ->
            if (isEnglish) "This email is already registered (possibly via Google or GitHub). Sign in with that method first, then add a password in Settings to keep the exact same name and data."
            else "هذا البريد مسجّل بالفعل (غالباً عبر Google أو GitHub). سجّل الدخول به أولاً، ثم أضف كلمة مرور من الإعدادات لتكمل بنفس الاسم وكل بياناتك."
        "ERROR_WEAK_PASSWORD" ->
            if (isEnglish) "Password must be at least 6 characters." else "يجب أن تتكون كلمة المرور من 6 أحرف على الأقل."
        "ERROR_USER_DISABLED" ->
            if (isEnglish) "This account has been disabled." else "تم تعطيل هذا الحساب."
        "ERROR_TOO_MANY_REQUESTS" ->
            if (isEnglish) "Too many attempts. Please try again later." else "محاولات كثيرة، يرجى المحاولة لاحقاً."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            if (isEnglish) "This sign-in method is not enabled yet in Firebase Console."
            else "طريقة تسجيل الدخول هذه غير مفعّلة بعد في إعدادات Firebase."
        "ERROR_NETWORK_REQUEST_FAILED", "ERROR_WEB_NETWORK_REQUEST_FAILED" ->
            if (isEnglish) "Network error. Check your internet connection."
            else "خطأ في الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            if (isEnglish) "This email is already registered with another sign-in method. Sign in with your existing method to link both and keep your name and data."
            else "هذا البريد الإلكتروني مسجّل بالفعل بطريقة دخول أخرى. سجّل الدخول بطريقتك الأساسية لربط الطريقتين معاً والاستمرار بنفس الاسم وكل بياناتك."
        "ERROR_PROVIDER_ALREADY_LINKED" ->
            if (isEnglish) "This sign-in method is already linked to your account."
            else "طريقة الدخول هذه مرتبطة بحسابك بالفعل."
        "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
            if (isEnglish) "This sign-in method is already connected to another account."
            else "طريقة الدخول هذه مرتبطة بحساب آخر بالفعل."
        "ERROR_REQUIRES_RECENT_LOGIN" ->
            if (isEnglish) "Please sign out and sign in again before linking this method."
            else "لأمان حسابك، سجّل الخروج ثم ادخل مرة أخرى قبل ربط هذه الطريقة."
        "ERROR_WEB_CONTEXT_CANCELED" ->
            if (isEnglish) "Sign-in was cancelled."
            else "تم إلغاء تسجيل الدخول."
        "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
            if (isEnglish) "A sign-in window is already open. Please finish or close it."
            else "توجد نافذة تسجيل دخول مفتوحة بالفعل، أكملها أو أغلقها ثم حاول مجدداً."
        "ERROR_WEB_INTERNAL_ERROR" ->
            if (isEnglish) "Browser sign-in failed. Please try again."
            else "تعذّر إكمال تسجيل الدخول عبر المتصفح، يرجى المحاولة مجدداً."
        "ERROR_INVALID_USER_TOKEN", "ERROR_USER_TOKEN_EXPIRED" ->
            if (isEnglish) "Session expired. Please sign in again."
            else "انتهت صلاحية الجلسة، يرجى تسجيل الدخول مرة أخرى."
        else -> error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: if (isEnglish) "Authentication failed. Please try again." else "تعذّرت عملية تسجيل الدخول، يرجى المحاولة مجدداً."
    }
}

private fun getAppSigningSha1(context: Context): String? = runCatching {
    val pkg = context.packageName
    val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo ?: return null
        val sig = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners.firstOrNull()
        } else {
            signingInfo.signingCertificateHistory.firstOrNull()
        }
        sig?.toByteArray()
    } else {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        info.signatures?.firstOrNull()?.toByteArray()
    } ?: return null
    val md = MessageDigest.getInstance("SHA-1").digest(sigBytes)
    md.joinToString(":") { "%02X".format(it) }
}.getOrNull()

private fun mapCredentialError(context: Context, error: GetCredentialException): String {
    val raw = error.errorMessage?.toString().orEmpty().ifBlank { error.localizedMessage.orEmpty() }
    val lower = raw.lowercase()
    val sha1Hint = lazy {
        getAppSigningSha1(context)?.let { "\nبصمة SHA-1: $it" }.orEmpty()
    }
    return when {
        "28444" in lower || "developer console" in lower || "developer_error" in lower || "10:" in lower ->
            "إعدادات بصمة التوقيع (SHA-1) لهذا التطبيق غير مطابقة في Firebase Console (خطأ 28444).${sha1Hint.value}"
        "network" in lower || "7:" in lower || "timeout" in lower ->
            "تعذّر الاتصال بخدمات Google، تحقق من الإنترنت وحاول مجدداً."
        error is GetCredentialProviderConfigurationException ->
            "خدمات Google Play غير متوفرة أو غير محدّثة على هذا الهاتف."
        error is NoCredentialException ->
            "لم يتم العثور على حساب Google متاح للتسجيل، تأكد من وجود حساب Google على الهاتف."
        "reauth" in lower || "16:" in lower ->
            "تعذّرت مصادقة حساب Google، أضف بصمة SHA-1 التالية في Firebase Console تحت التطبيق ${context.packageName} أو جرّب الدخول بالبريد وكلمة المرور.${sha1Hint.value}\n($raw)"
        raw.isNotBlank() ->
            "فشل تسجيل الدخول بحساب Google: $raw"
        else ->
            "فشل تسجيل الدخول بحساب Google (${error.type})."
    }
}

private fun isConfigFailureDisguisedAsCancel(error: GetCredentialCancellationException): Boolean {
    val raw = (error.errorMessage?.toString().orEmpty() + " " + error.localizedMessage.orEmpty()).lowercase()
    if (raw.isBlank()) return false
    return listOf(
        "28444", "developer", "10:", "sha", "signature", "reauth",
        "16:", "client", "oauth", "network", "7:", "misconfig", "unregistered"
    ).any { it in raw }
}

suspend fun signInWithEmail(
    email: String,
    password: String,
    isEnglish: Boolean
): Result<FirebaseUser> = try {
    val cleanEmail = email.trim()
    require(isValidEmailFormat(cleanEmail)) {
        if (isEnglish) "Please enter a valid email address." else "أدخل بريداً إلكترونياً صحيحاً."
    }
    require(password.length >= 6) {
        if (isEnglish) "Password must be at least 6 characters." else "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
    }
    val authResult = Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
    val user = authResult.user
        ?: throw IllegalStateException(
            if (isEnglish) "Unable to retrieve signed-in account." else "تعذّر استرداد بيانات الحساب."
        )
    Result.success(user)
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: Exception) {
    Log.e("Auth", "Email sign-in failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}

suspend fun signUpWithEmail(
    context: Context,
    fullName: String,
    email: String,
    password: String,
    confirmPassword: String,
    isEnglish: Boolean
): Result<FirebaseUser> = try {
    val cleanName = fullName.trim().take(80)
    val cleanEmail = email.trim()
    require(cleanName.length >= 2) {
        if (isEnglish) "Please enter your full name." else "أدخل الاسم الكامل (حرفين على الأقل)."
    }
    require(isValidEmailFormat(cleanEmail)) {
        if (isEnglish) "Please enter a valid email address." else "أدخل بريداً إلكترونياً صحيحاً."
    }
    require(password.length >= 6) {
        if (isEnglish) "Password must be at least 6 characters." else "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
    }
    require(password == confirmPassword) {
        if (isEnglish) "Passwords do not match." else "كلمتا المرور غير متطابقتين."
    }

    val authResult = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
    val user = authResult.user
        ?: throw IllegalStateException(
            if (isEnglish) "Unable to create account." else "تعذّر إنشاء الحساب."
        )

    runCatching {
        user.updateProfile(
            UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build()
        ).await()
    }
    ProfileNameStore.saveName(context, user.uid, cleanName)
    runCatching { user.sendEmailVerification().await() }

    Result.success(user)
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: Exception) {
    Log.e("Auth", "Email sign-up failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}

suspend fun sendPasswordReset(
    email: String,
    isEnglish: Boolean
): Result<Unit> = try {
    val cleanEmail = email.trim()
    require(isValidEmailFormat(cleanEmail)) {
        if (isEnglish) "Please enter a valid email address." else "أدخل بريداً إلكترونياً صحيحاً."
    }
    Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
    Result.success(Unit)
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: Exception) {
    Log.e("Auth", "Password reset failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}

suspend fun resendEmailVerification(
    user: FirebaseUser,
    isEnglish: Boolean
): Result<Unit> = try {
    user.sendEmailVerification().await()
    Result.success(Unit)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.e("Auth", "Send verification email failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}

suspend fun reloadCurrentUser(): Result<FirebaseUser?> = try {
    val user = Firebase.auth.currentUser ?: return Result.success(null)
    user.reload().await()
    user.getIdToken(true).await()
    Result.success(Firebase.auth.currentUser)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.e("Auth", "User reload failed", e)
    Result.failure(e)
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit = {},
    onUnauthenticated: () -> Unit = {}
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("تعذر فتح نافذة تسجيل الدخول")
        return
    }
    val clientId = try {
        activity.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("إعدادات تسجيل الدخول بحساب جوجل غير متوفرة حالياً")
        return
    }
    val activeCredManager = CredentialManager.create(activity)
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = activeCredManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("نوع بيانات الاعتماد غير مدعوم (${cred.type})")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: type=${e.type} msg=${e.errorMessage ?: e.message}", e)
            if (isConfigFailureDisguisedAsCancel(e)) {
                onAuthError(mapCredentialError(activity, e))
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCustomException) {
            Log.e("Auth", "Google Sign-In custom error: type=${e.type} msg=${e.errorMessage}", e)
            onAuthError(mapCredentialError(activity, e))
        } catch (e: GetCredentialUnknownException) {
            Log.e("Auth", "Google Sign-In unknown error: type=${e.type} msg=${e.errorMessage}", e)
            onAuthError(mapCredentialError(activity, e))
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google Sign-In credential error: type=${e.type} msg=${e.errorMessage}", e)
            onAuthError(mapCredentialError(activity, e))
        } catch (e: FirebaseAuthUserCollisionException) {
            val pendingCred = e.updatedCredential
            val collisionEmail = e.email.orEmpty()
            if (e.errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" && pendingCred != null) {
                AccountLinkCoordinator.setPending(
                    PendingAccountLink(
                        credential = pendingCred,
                        email = collisionEmail,
                        incomingProviderId = "google.com"
                    )
                )
                onAuthCancelled()
            } else {
                Log.e("Auth", "Google Sign-In collision", e)
                onAuthError(mapFirebaseAuthError(e, isEnglish = false))
            }
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(mapFirebaseAuthError(e, isEnglish = false))
        }
    }
}

fun signOutGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onComplete: () -> Unit = {}
) {
    AccountLinkCoordinator.clear()
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onComplete()
            }
        }
    }
}

val GitHubLogoVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "GitHubMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Miter
        ) {
            // Standard GitHub Octocat mark path (24x24 viewport)
            moveTo(12f, 2f)
            curveTo(6.477f, 2f, 2f, 6.484f, 2f, 12.017f)
            curveTo(2f, 16.442f, 4.865f, 20.197f, 8.839f, 21.521f)
            curveTo(9.339f, 21.613f, 9.521f, 21.304f, 9.521f, 21.038f)
            curveTo(9.521f, 20.8f, 9.513f, 20.17f, 9.508f, 19.334f)
            curveTo(6.726f, 19.939f, 6.139f, 17.992f, 6.139f, 17.992f)
            curveTo(5.684f, 16.837f, 5.028f, 16.529f, 5.028f, 16.529f)
            curveTo(4.12f, 15.908f, 5.097f, 15.921f, 5.097f, 15.921f)
            curveTo(6.101f, 15.992f, 6.629f, 16.952f, 6.629f, 16.952f)
            curveTo(7.521f, 18.481f, 8.97f, 18.04f, 9.541f, 17.783f)
            curveTo(9.631f, 17.137f, 9.89f, 16.696f, 10.176f, 16.446f)
            curveTo(7.954f, 16.193f, 5.62f, 15.335f, 5.62f, 11.503f)
            curveTo(5.62f, 10.411f, 6.01f, 9.518f, 6.649f, 8.819f)
            curveTo(6.546f, 8.566f, 6.203f, 7.549f, 6.747f, 6.171f)
            curveTo(6.747f, 6.171f, 7.586f, 5.902f, 9.497f, 7.196f)
            curveTo(10.295f, 6.974f, 11.15f, 6.863f, 12f, 6.859f)
            curveTo(12.85f, 6.863f, 13.705f, 6.974f, 14.505f, 7.196f)
            curveTo(16.414f, 5.902f, 17.251f, 6.171f, 17.251f, 6.171f)
            curveTo(17.797f, 7.549f, 17.454f, 8.566f, 17.351f, 8.819f)
            curveTo(17.992f, 9.518f, 18.379f, 10.411f, 18.379f, 11.503f)
            curveTo(18.379f, 15.344f, 16.041f, 16.19f, 13.813f, 16.438f)
            curveTo(14.172f, 16.747f, 14.491f, 17.358f, 14.491f, 18.293f)
            curveTo(14.491f, 19.633f, 14.479f, 20.714f, 14.479f, 21.038f)
            curveTo(14.479f, 21.307f, 14.659f, 21.618f, 15.166f, 21.52f)
            curveTo(19.138f, 20.194f, 22f, 16.44f, 22f, 12.017f)
            curveTo(22f, 6.484f, 17.522f, 2f, 12f, 2f)
            close()
        }
    }.build()
}

private fun isGitHubCancelError(error: Throwable): Boolean {
    val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
    if (code == "ERROR_WEB_CONTEXT_CANCELED") return true
    val msg = error.localizedMessage.orEmpty().lowercase()
    return "canceled" in msg || "cancelled" in msg
}

val GoogleLogoVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "GoogleMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Blue segment
        path(fill = SolidColor(Color(0xFF4285F4))) {
            moveTo(22.56f, 12.25f)
            curveTo(22.56f, 11.47f, 22.49f, 10.72f, 22.36f, 10f)
            horizontalLineTo(12f)
            verticalLineTo(14.26f)
            horizontalLineTo(17.92f)
            curveTo(17.66f, 15.63f, 16.88f, 16.79f, 15.71f, 17.57f)
            verticalLineTo(20.34f)
            horizontalLineTo(19.28f)
            curveTo(21.36f, 18.42f, 22.56f, 15.6f, 22.56f, 12.25f)
            close()
        }
        // Green segment
        path(fill = SolidColor(Color(0xFF34A853))) {
            moveTo(12f, 23f)
            curveTo(14.97f, 23f, 17.46f, 22.02f, 19.28f, 20.34f)
            lineTo(15.71f, 17.57f)
            curveTo(14.73f, 18.23f, 13.48f, 18.63f, 12f, 18.63f)
            curveTo(9.14f, 18.63f, 6.71f, 16.7f, 5.84f, 14.1f)
            horizontalLineTo(2.18f)
            verticalLineTo(16.94f)
            curveTo(3.99f, 20.53f, 7.7f, 23f, 12f, 23f)
            close()
        }
        // Yellow segment
        path(fill = SolidColor(Color(0xFFFBBC05))) {
            moveTo(5.84f, 14.09f)
            curveTo(5.62f, 13.43f, 5.49f, 12.73f, 5.49f, 12f)
            curveTo(5.49f, 11.27f, 5.62f, 10.57f, 5.84f, 9.91f)
            verticalLineTo(7.07f)
            horizontalLineTo(2.18f)
            curveTo(1.43f, 8.55f, 1f, 10.22f, 1f, 12f)
            curveTo(1f, 13.78f, 1.43f, 15.45f, 2.18f, 16.93f)
            lineTo(5.03f, 14.71f)
            lineTo(5.84f, 14.09f)
            close()
        }
        // Red segment
        path(fill = SolidColor(Color(0xFFEA4335))) {
            moveTo(12f, 5.38f)
            curveTo(13.62f, 5.38f, 15.06f, 5.94f, 16.21f, 7.02f)
            lineTo(19.36f, 3.87f)
            curveTo(17.45f, 2.09f, 14.97f, 1f, 12f, 1f)
            curveTo(7.7f, 1f, 3.99f, 3.47f, 2.18f, 7.07f)
            lineTo(5.84f, 9.91f)
            curveTo(6.71f, 7.31f, 9.14f, 5.38f, 12f, 5.38f)
            close()
        }
    }.build()
}

/**
 * Checks if a GitHub OAuth sign-in finished after the Activity was recreated.
 */
fun checkPendingGitHubAuthResult(
    scope: CoroutineScope,
    isEnglish: Boolean = false,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val pending = runCatching { Firebase.auth.pendingAuthResult }.getOrNull() ?: return
    scope.launch {
        try {
            pending.await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            val pendingCred = e.updatedCredential
            val collisionEmail = e.email.orEmpty()
            if (e.errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" && pendingCred != null) {
                AccountLinkCoordinator.setPending(
                    PendingAccountLink(
                        credential = pendingCred,
                        email = collisionEmail,
                        incomingProviderId = "github.com"
                    )
                )
            } else {
                Log.e("Auth", "Pending GitHub Sign-In collision", e)
                onAuthError(mapFirebaseAuthError(e, isEnglish))
            }
        } catch (e: Exception) {
            if (!isGitHubCancelError(e)) {
                Log.e("Auth", "Pending GitHub Sign-In failed", e)
                onAuthError(mapFirebaseAuthError(e, isEnglish))
            }
        }
    }
}

/**
 * Launches Firebase GitHub OAuth sign-in with least-privilege `user:email` scope.
 * Never embeds any OAuth client secret in the app; Firebase handles token exchange server-side.
 * If the GitHub email already belongs to a Google or Email/Password account, captures the pending
 * credential in [AccountLinkCoordinator] so the user can link both accounts and keep their exact
 * UID, display name, settings, and data.
 */
fun onGitHubSignInClicked(
    context: Context,
    scope: CoroutineScope,
    isEnglish: Boolean = false,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError(
            if (isEnglish) "Unable to open sign-in window."
            else "تعذر فتح نافذة تسجيل الدخول"
        )
        return
    }
    val pending = runCatching { Firebase.auth.pendingAuthResult }.getOrNull()
    val provider = OAuthProvider.newBuilder("github.com")
        .setScopes(listOf("user:email"))
        .build()

    scope.launch {
        try {
            val resultTask = pending ?: Firebase.auth.startActivityForSignInWithProvider(activity, provider)
            resultTask.await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            val pendingCred = e.updatedCredential
            val collisionEmail = e.email.orEmpty()
            if (e.errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" && pendingCred != null) {
                AccountLinkCoordinator.setPending(
                    PendingAccountLink(
                        credential = pendingCred,
                        email = collisionEmail,
                        incomingProviderId = "github.com"
                    )
                )
                onAuthCancelled()
            } else {
                Log.e("Auth", "GitHub Sign-In collision", e)
                onAuthError(mapFirebaseAuthError(e, isEnglish))
            }
        } catch (e: Exception) {
            if (isGitHubCancelError(e)) {
                Log.w("Auth", "GitHub Sign-In flow cancelled by user")
                onAuthCancelled()
            } else {
                Log.e("Auth", "GitHub Sign-In failed", e)
                onAuthError(mapFirebaseAuthError(e, isEnglish))
            }
        }
    }
}

private suspend fun restoreProfileIfChanged(
    context: Context,
    user: FirebaseUser,
    existingName: String?,
    existingPhoto: Uri?
) {
    val needNameRestore = !existingName.isNullOrBlank() && user.displayName != existingName
    val needPhotoRestore = existingPhoto != null && user.photoUrl == null
    if (needNameRestore || needPhotoRestore) {
        val builder = UserProfileChangeRequest.Builder()
        if (needNameRestore) builder.setDisplayName(existingName)
        if (needPhotoRestore) builder.setPhotoUri(existingPhoto)
        runCatching { user.updateProfile(builder.build()).await() }
    }
    val keptName = existingName?.takeIf { it.isNotBlank() }
        ?: user.displayName?.takeIf { it.isNotBlank() }
    if (!keptName.isNullOrBlank()) {
        ProfileNameStore.saveName(context, user.uid, keptName)
    }
    runCatching { user.reload().await() }
}

private suspend fun preserveProfileAndLink(
    context: Context,
    user: FirebaseUser,
    credential: AuthCredential
): FirebaseUser {
    val existingName = user.displayName?.takeIf { it.isNotBlank() }
        ?: ProfileNameStore.getSavedName(context, user.uid)
    val existingPhoto = user.photoUrl
    val linked = try {
        user.linkWithCredential(credential).await().user ?: user
    } catch (e: FirebaseAuthException) {
        if (e.errorCode == "ERROR_PROVIDER_ALREADY_LINKED") {
            user
        } else {
            throw e
        }
    }
    restoreProfileIfChanged(context, linked, existingName, existingPhoto)
    return Firebase.auth.currentUser ?: linked
}

suspend fun linkEmailPasswordToCurrentUser(
    context: Context,
    password: String,
    isEnglish: Boolean
): Result<FirebaseUser> = try {
    val user = Firebase.auth.currentUser
        ?: throw IllegalStateException(
            if (isEnglish) "Please sign in first." else "يرجى تسجيل الدخول أولاً."
        )
    val email = user.email?.trim().orEmpty()
    require(isValidEmailFormat(email)) {
        if (isEnglish) "No valid email is attached to this account."
        else "لا يوجد بريد إلكتروني صالح مرتبط بهذا الحساب."
    }
    require(password.length >= 6) {
        if (isEnglish) "Password must be at least 6 characters."
        else "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
    }
    val credential = EmailAuthProvider.getCredential(email, password)
    Result.success(preserveProfileAndLink(context, user, credential))
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: Exception) {
    Log.e("Auth", "Link Email/Password failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}

fun linkGoogleToCurrentUser(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    isEnglish: Boolean = false,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {}
) {
    val user = Firebase.auth.currentUser ?: run {
        onError(if (isEnglish) "Please sign in first." else "يرجى تسجيل الدخول أولاً.")
        return
    }
    val activity = context.findActivity() ?: run {
        onError(if (isEnglish) "Unable to open Google sign-in." else "تعذر فتح نافذة Google.")
        return
    }
    val clientId = try {
        activity.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onError(if (isEnglish) "Google sign-in is not configured." else "إعدادات Google غير متوفرة حالياً.")
        return
    }
    val activeCredManager = CredentialManager.create(activity)
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
        .build()
    scope.launch {
        try {
            val cred = activeCredManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                preserveProfileAndLink(activity, user, GoogleAuthProvider.getCredential(token, null))
                onSuccess()
            } else {
                onError(if (isEnglish) "Unsupported credential type." else "نوع بيانات الاعتماد غير مدعوم.")
            }
        } catch (e: GetCredentialCancellationException) {
            if (isConfigFailureDisguisedAsCancel(e)) {
                onError(mapCredentialError(activity, e))
            } else {
                onCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            onError(mapCredentialError(activity, e))
        } catch (e: Exception) {
            Log.e("Auth", "Link Google failed", e)
            onError(mapFirebaseAuthError(e, isEnglish))
        }
    }
}

fun linkGitHubToCurrentUser(
    context: Context,
    scope: CoroutineScope,
    isEnglish: Boolean = false,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {}
) {
    val user = Firebase.auth.currentUser ?: run {
        onError(if (isEnglish) "Please sign in first." else "يرجى تسجيل الدخول أولاً.")
        return
    }
    val activity = context.findActivity() ?: run {
        onError(if (isEnglish) "Unable to open GitHub sign-in." else "تعذر فتح نافذة GitHub.")
        return
    }
    val existingName = user.displayName?.takeIf { it.isNotBlank() }
        ?: ProfileNameStore.getSavedName(activity, user.uid)
    val existingPhoto = user.photoUrl
    val provider = OAuthProvider.newBuilder("github.com")
        .setScopes(listOf("user:email"))
        .build()
    scope.launch {
        try {
            val result = user.startActivityForLinkWithProvider(activity, provider).await()
            restoreProfileIfChanged(activity, result.user ?: user, existingName, existingPhoto)
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGitHubCancelError(e)) {
                onCancelled()
            } else {
                Log.e("Auth", "Link GitHub failed", e)
                onError(mapFirebaseAuthError(e, isEnglish))
            }
        }
    }
}

fun linkPendingWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    pending: PendingAccountLink,
    isEnglish: Boolean = false,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onError(if (isEnglish) "Unable to open Google sign-in." else "تعذر فتح نافذة Google.")
        return
    }
    val clientId = try {
        activity.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onError(if (isEnglish) "Google sign-in is not configured." else "إعدادات Google غير متوفرة حالياً.")
        return
    }
    val activeCredManager = CredentialManager.create(activity)
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
        .build()
    scope.launch {
        try {
            val cred = activeCredManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authRes = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val baseUser = authRes.user
                    ?: throw IllegalStateException(if (isEnglish) "Sign-in failed." else "تعذّر تسجيل الدخول.")
                preserveProfileAndLink(activity, baseUser, pending.credential)
                onSuccess()
            } else {
                onError(if (isEnglish) "Unsupported credential type." else "نوع بيانات الاعتماد غير مدعوم.")
            }
        } catch (e: GetCredentialCancellationException) {
            if (isConfigFailureDisguisedAsCancel(e)) {
                onError(mapCredentialError(activity, e))
            } else {
                onCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            onError(mapCredentialError(activity, e))
        } catch (e: Exception) {
            Log.e("Auth", "Link pending credential via Google failed", e)
            onError(mapFirebaseAuthError(e, isEnglish))
        }
    }
}

fun linkPendingWithGitHub(
    context: Context,
    scope: CoroutineScope,
    pending: PendingAccountLink,
    isEnglish: Boolean = false,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onError(if (isEnglish) "Unable to open GitHub sign-in." else "تعذر فتح نافذة GitHub.")
        return
    }
    val provider = OAuthProvider.newBuilder("github.com")
        .setScopes(listOf("user:email"))
        .build()
    scope.launch {
        try {
            val authRes = Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            val baseUser = authRes.user
                ?: throw IllegalStateException(if (isEnglish) "Sign-in failed." else "تعذّر تسجيل الدخول.")
            preserveProfileAndLink(activity, baseUser, pending.credential)
            onSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGitHubCancelError(e)) {
                onCancelled()
            } else {
                Log.e("Auth", "Link pending credential via GitHub failed", e)
                onError(mapFirebaseAuthError(e, isEnglish))
            }
        }
    }
}

suspend fun linkPendingWithEmailPassword(
    context: Context,
    pending: PendingAccountLink,
    password: String,
    isEnglish: Boolean = false
): Result<FirebaseUser> = try {
    val cleanEmail = pending.email.trim()
    require(isValidEmailFormat(cleanEmail)) {
        if (isEnglish) "Invalid account email." else "البريد الإلكتروني غير صالح."
    }
    require(password.length >= 6) {
        if (isEnglish) "Password must be at least 6 characters." else "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
    }
    val authRes = Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
    val baseUser = authRes.user
        ?: throw IllegalStateException(if (isEnglish) "Sign-in failed." else "تعذّر تسجيل الدخول.")
    Result.success(preserveProfileAndLink(context, baseUser, pending.credential))
} catch (e: CancellationException) {
    throw e
} catch (e: IllegalArgumentException) {
    Result.failure(e)
} catch (e: Exception) {
    Log.e("Auth", "Link pending credential via Email/Password failed", e)
    Result.failure(IllegalStateException(mapFirebaseAuthError(e, isEnglish), e))
}
