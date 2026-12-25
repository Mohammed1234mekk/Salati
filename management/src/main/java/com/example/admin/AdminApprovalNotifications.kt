package com.example.admin

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.R

/**
 * Posts local notifications for the Admin Approval System:
 * - To the Primary Owner when a new Pending admin request arrives.
 * - To the applicant when their request status updates (Approved / Rejected / Suspended).
 */
object AdminApprovalNotifications {
    private const val CHANNEL_ID = "salati_admin_approvals"
    private const val CHANNEL_NAME = "طلبات الانضمام للإدارة"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "إشعارات طلبات الانضمام وتحديثات صلاحية الإدارة"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notifyOwnerNewRequest(context: Context, applicantName: String, applicantEmail: String) {
        post(
            context = context,
            notificationId = 4100 + applicantEmail.hashCode().and(0x3FF),
            title = "طلب انضمام جديد للإدارة",
            body = "$applicantName ($applicantEmail) بانتظار موافقتك."
        )
    }

    fun notifyApplicantStatusChanged(context: Context, status: String) {
        val (title, body) = when (status.uppercase()) {
            "APPROVED" -> "تمت الموافقة على طلبك" to "أصبح لديك الآن صلاحية الدخول إلى لوحة إدارة صلاتي."
            "REJECTED" -> "تم رفض طلب الانضمام" to "قام المالك الأساسي برفض طلب دخولك إلى لوحة الإدارة."
            "SUSPENDED" -> "تم إيقاف حساب الإدارة" to "قام المالك الأساسي بإيقاف صلاحية وصولك مؤقتاً."
            else -> return
        }
        post(
            context = context,
            notificationId = 5100 + status.hashCode().and(0xFF),
            title = title,
            body = body
        )
    }

    fun notifyOwnerPasswordResetRequest(
        context: Context,
        adminName: String,
        adminEmail: String
    ) {
        post(
            context = context,
            notificationId = 6100 + adminEmail.hashCode().and(0x3FF),
            title = "طلب تغيير كلمة مرور أدمن",
            body = "$adminName ($adminEmail) — السبب: نسيان كلمة المرور. بانتظار موافقتك."
        )
    }

    fun notifyAdminPasswordResetStatus(context: Context, status: String) {
        val (title, body) = when (status.uppercase()) {
            "APPROVED" -> "تمت الموافقة على تغيير كلمة المرور" to
                "يمكنك الآن إرسال رابط إعادة التعيين الآمن إلى بريدك الإلكتروني قبل انتهاء الصلاحية."
            "REJECTED" -> "تم رفض طلب تغيير كلمة المرور" to
                "قام المالك الأساسي برفض طلب إعادة تعيين كلمة المرور."
            "EXPIRED" -> "انتهت صلاحية طلب تغيير كلمة المرور" to
                "انتهت مدة الموافقة، يرجى إرسال طلب جديد عند الحاجة."
            else -> return
        }
        post(
            context = context,
            notificationId = 7100 + status.hashCode().and(0xFF),
            title = title,
            body = body
        )
    }

    private fun post(context: Context, notificationId: Int, title: String, body: String) {
        try {
            ensureChannel(context)
            val nm = NotificationManagerCompat.from(context)
            if (!nm.areNotificationsEnabled()) return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission not granted; in-app banner still informs the user
        } catch (_: Exception) {
            // Never crash notification helper
        }
    }
}
