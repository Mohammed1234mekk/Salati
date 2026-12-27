package com.example.admin

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AdminMemberEntry(
    val email: String,
    val displayName: String,
    val phone: String,
    val role: String = "ADMIN",
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    val isManager: Boolean get() = role.equals("MANAGER", ignoreCase = true)
}

/**
 * Local app-private store for co-admin accounts added while operating in PIN-only
 * mode (or mirrored alongside the cloud /admins collection when signed in as owner).
 * Cloud authorization is always enforced server-side in Firestore rules.
 */
class AdminDirectoryManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadLocalAdmins(): List<AdminMemberEntry> {
        val raw = prefs.getString(KEY_ADMINS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val email = normalizeEmail(obj.optString("email"))
                    val name = obj.optString("displayName").trim()
                    val phone = normalizePhone(obj.optString("phone"))
                    val role = if (obj.optString("role").equals("MANAGER", ignoreCase = true)) "MANAGER" else "ADMIN"
                    if (isValidEmail(email) && name.isNotEmpty() && isValidPhone(phone)) {
                        add(
                            AdminMemberEntry(
                                email = email,
                                displayName = name,
                                phone = phone,
                                role = role,
                                addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveLocalAdmins(entries: List<AdminMemberEntry>) {
        val arr = JSONArray()
        entries
            .distinctBy { normalizeEmail(it.email) }
            .forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("email", normalizeEmail(entry.email))
                        put("displayName", entry.displayName.trim().take(80))
                        put("phone", normalizePhone(entry.phone))
                        put("role", if (entry.isManager) "MANAGER" else "ADMIN")
                        put("addedAtMillis", entry.addedAtMillis)
                    }
                )
            }
        prefs.edit().putString(KEY_ADMINS_JSON, arr.toString()).apply()
    }

    fun addOrUpdateLocal(
        displayName: String,
        rawEmail: String,
        rawPhone: String,
        role: String = "ADMIN"
    ): Result<AdminMemberEntry> {
        val cleanName = displayName.trim().take(80)
        val cleanEmail = normalizeEmail(rawEmail)
        val cleanPhone = normalizePhone(rawPhone)
        val cleanRole = if (role.equals("MANAGER", ignoreCase = true)) "MANAGER" else "ADMIN"
        when {
            cleanName.isEmpty() -> return Result.failure(IllegalArgumentException("أدخل اسم المشرف"))
            !isValidEmail(cleanEmail) -> return Result.failure(IllegalArgumentException("أدخل بريد جوجل إلكتروني صحيح"))
            cleanEmail == AdminPinManager.ADMIN_EMAIL.lowercase() -> return Result.failure(
                IllegalArgumentException("هذا الحساب مسجل بالفعل كمشرف رئيسي")
            )
            !isValidPhone(cleanPhone) -> return Result.failure(
                IllegalArgumentException("أدخل رقم هاتف صحيح (7 إلى 24 رقماً)")
            )
        }
        val entry = AdminMemberEntry(
            email = cleanEmail,
            displayName = cleanName,
            phone = cleanPhone,
            role = cleanRole,
            addedAtMillis = System.currentTimeMillis()
        )
        val updated = loadLocalAdmins().filterNot { it.email == cleanEmail } + entry
        saveLocalAdmins(updated)
        return Result.success(entry)
    }

    fun removeLocal(rawEmail: String) {
        val cleanEmail = normalizeEmail(rawEmail)
        val updated = loadLocalAdmins().filterNot { it.email == cleanEmail }
        saveLocalAdmins(updated)
    }

    companion object {
        private const val PREFS_NAME = "salati_admin_directory"
        private const val KEY_ADMINS_JSON = "co_admins_json"
        private val EMAIL_REGEX = Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$")
        private val PHONE_REGEX = Regex("^\\+?[0-9\\s\\-]{7,24}$")

        fun normalizeEmail(raw: String): String = raw.trim().lowercase()
        fun normalizePhone(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")
        fun isValidEmail(email: String): Boolean {
            val e = normalizeEmail(email)
            return e.length in 5..160 && EMAIL_REGEX.matches(e)
        }
        fun isValidPhone(phone: String): Boolean {
            val p = normalizePhone(phone)
            return p.length in 7..24 && PHONE_REGEX.matches(p)
        }
    }
}
