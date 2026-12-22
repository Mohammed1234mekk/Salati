package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.SalatiCloudRepository
import com.example.domain.model.UserPreferences
import com.example.ui.i18n.tr
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Persists whether a signed-in Google user has completed their mandatory full name.
 */
object ProfileNameStore {
    private const val PREFS_NAME = "salati_profile_prefs"
    private const val KEY_PREFIX = "saved_name_"

    fun getSavedName(context: Context, uid: String): String? {
        if (uid.isBlank()) return null
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_PREFIX$uid", null)
            ?.trim()
            ?.takeIf { it.length >= 2 }
    }

    fun hasSavedName(context: Context, uid: String): Boolean =
        getSavedName(context, uid) != null

    fun saveName(context: Context, uid: String, name: String) {
        if (uid.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_PREFIX$uid", name.trim().take(80))
            .apply()
    }
}

/**
 * Non-dismissible mandatory full-name prompt shown immediately after Google Sign-In
 * until the user confirms their name. Saves to local prefs, Firebase Auth profile,
 * and Firestore /users/{uid}.
 */
@Composable
fun MandatoryNameDialog(
    context: Context,
    user: FirebaseUser,
    prefs: UserPreferences,
    allowDismiss: Boolean = false,
    onDismiss: () -> Unit = {},
    onSaved: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var nameInput by remember(user.uid) {
        mutableStateOf(
            ProfileNameStore.getSavedName(context, user.uid)
                ?: user.displayName?.trim().orEmpty()
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            if (allowDismiss && !isSaving) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = allowDismiss,
            dismissOnClickOutside = allowDismiss
        ),
        shape = RoundedCornerShape(24.dp),
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = tr("أدخل اسمك لإكمال التسجيل", "Enter your name to continue"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr(
                        "الاسم إجباري بعد تسجيل الدخول بحساب جوجل ليظهر بشكل صحيح في الدعم والمنتدى.",
                        "Your name is required after signing in with Google so it appears accurately in support & the forum."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        if (it.length <= 80) {
                            nameInput = it
                            errorMsg = null
                        }
                    },
                    label = { Text(tr("الاسم الكامل (إجباري)", "Full name (required)")) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = errorMsg != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mandatory_name_input")
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = nameInput.trim()
                    if (clean.length < 2) {
                        errorMsg = if (prefs.appLanguage == com.example.domain.model.AppLanguage.ENGLISH) {
                            "Please enter at least 2 characters."
                        } else {
                            "يُرجى إدخال اسم صحيح (حرفين على الأقل)."
                        }
                        return@Button
                    }
                    isSaving = true
                    errorMsg = null
                    scope.launch {
                        // Persist locally immediately so dialog doesn't loop if offline
                        ProfileNameStore.saveName(context, user.uid, clean)
                        runCatching {
                            user.updateProfile(
                                UserProfileChangeRequest.Builder()
                                    .setDisplayName(clean)
                                    .build()
                            ).await()
                        }
                        runCatching {
                            SalatiCloudRepository(context).saveUserSettings(prefs, clean)
                        }
                        isSaving = false
                        onSaved(clean)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
                    .testTag("mandatory_name_submit_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(tr("حفظ والمتابعة", "Save & Continue"), fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}
