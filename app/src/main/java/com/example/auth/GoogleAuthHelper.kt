package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.Patterns
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.ui.screens.ProfileNameStore
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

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
            if (isEnglish) "This email is already registered." else "هذا البريد الإلكتروني مسجّل بالفعل."
        "ERROR_WEAK_PASSWORD" ->
            if (isEnglish) "Password must be at least 6 characters." else "يجب أن تتكون كلمة المرور من 6 أحرف على الأقل."
        "ERROR_USER_DISABLED" ->
            if (isEnglish) "This account has been disabled." else "تم تعطيل هذا الحساب."
        "ERROR_TOO_MANY_REQUESTS" ->
            if (isEnglish) "Too many attempts. Please try again later." else "محاولات كثيرة، يرجى المحاولة لاحقاً."
        "ERROR_OPERATION_NOT_ALLOWED" ->
            if (isEnglish) "Email/Password sign-in is not enabled yet in Firebase Console."
            else "طريقة الدخول بالبريد وكلمة المرور غير مفعّلة بعد في إعدادات Firebase."
        "ERROR_NETWORK_REQUEST_FAILED" ->
            if (isEnglish) "Network error. Check your internet connection."
            else "خطأ في الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى."
        else -> error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: if (isEnglish) "Authentication failed. Please try again." else "تعذّرت عملية تسجيل الدخول، يرجى المحاولة مجدداً."
    }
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
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("إعدادات تسجيل الدخول بحساب جوجل غير متوفرة حالياً")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("نوع بيانات الاعتماد غير مدعوم")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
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
