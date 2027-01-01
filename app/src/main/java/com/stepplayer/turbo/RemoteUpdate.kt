package com.stepplayer.turbo

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.firebase.firestore.FirebaseFirestore
import java.lang.ref.WeakReference

/**
 * نافذة التحديث أو الرسالة العامة من config/app_update، بجانب فاحص GitHub.
 * enabled=false: فاحص GitHub وحده. إصدار أحدث: نافذة تحديث (ويُستغنى عن GitHub).
 * غير ذلك: رسالة عامة مع بقاء فاحص GitHub.
 */
object RemoteUpdate {
    private const val TIMEOUT = 6000L

    private data class Config(
        val enabled: Boolean,
        val force: Boolean,
        val versionCode: Long,
        val versionName: String,
        val link: String,
        val messageAr: String,
        val messageEn: String
    ) {
        /** الرسالة بلغة الهاتف، وإن كانت فارغة فالأخرى. */
        fun message(): String {
            val arabic = Resources.getSystem().configuration.locales[0].language == "ar"
            val first = if (arabic) messageAr else messageEn
            return first.ifEmpty { if (arabic) messageEn else messageAr }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var host = WeakReference<MainActivity>(null)
    private var config: Config? = null
    private var fetching = false
    private var fetched = false
    private var dismissed = false

    private val fallback = Runnable { host.get()?.let { UpdateChecker.check(it) } }

    /** fresh = فتح جديد للشاشة لا إعادة إنشاء لها، فتُقرأ الوثيقة من جديد. */
    fun check(activity: MainActivity, fresh: Boolean) {
        host = WeakReference(activity)
        if (fresh) {
            fetched = false
            dismissed = false
        }
        if (fetched) {
            present()
            return
        }
        if (fetching) return
        fetching = true
        handler.postDelayed(fallback, TIMEOUT)
        FirebaseFirestore.getInstance().collection("config").document("app_update").get()
            .addOnCompleteListener { task ->
                handler.removeCallbacks(fallback)
                fetching = false
                fetched = true
                if (!task.isSuccessful) Log.w("RemoteUpdate", "read failed", task.exception)
                config = if (task.isSuccessful) task.result?.data?.let(::parse) else null
                present()
            }
    }

    private fun parse(data: Map<String, Any>): Config {
        fun text(key: String) = (data[key] as? String)?.trim().orEmpty()
        return Config(
            data["enabled"] as? Boolean ?: false,
            data["force_update"] as? Boolean ?: false,
            (data["version_code"] as? Number)?.toLong() ?: 0L,
            text("version_name"),
            // لا يُفتح إلا رابط https
            text("apk_url").takeIf { it.startsWith("https://") }.orEmpty(),
            text("message_ar"),
            text("message_en")
        )
    }

    private fun present() {
        val activity = host.get() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val current = config?.takeIf { it.enabled }
        if (current != null && current.versionCode > BuildConfig.VERSION_CODE) {
            showUpdate(activity, current)
            return
        }
        UpdateChecker.check(activity)
        if (current != null && !dismissed && current.message().isNotEmpty()) showMessage(activity, current)
    }

    private fun showUpdate(activity: MainActivity, update: Config) {
        // دون رابط صالح لا إجبار، وإلا علق المستخدم
        val forced = update.force && update.link.isNotEmpty()
        if (dismissed && !forced) return
        val builder = AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_title, update.versionName))
            .setMessage(update.message())
            .setCancelable(!forced)
        if (update.link.isEmpty()) {
            builder.setPositiveButton(R.string.remote_ok) { _, _ -> dismissed = true }
        } else {
            builder.setPositiveButton(R.string.remote_update, null)
            builder.setNeutralButton(R.string.remote_copy, null)
            if (!forced) builder.setNegativeButton(R.string.update_later) { _, _ -> dismissed = true }
        }
        val dialog = show(activity, builder)
        if (update.link.isEmpty()) return
        // أزرار لا تغلق النافذة: تبقى ظاهرة بعد العودة من المتصفح
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener { open(activity, update.link) }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { copy(activity, update.link) }
    }

    private fun showMessage(activity: MainActivity, news: Config) {
        val builder = AlertDialog.Builder(activity)
            .setTitle(R.string.app_name)
            .setMessage(news.message())
        if (news.link.isEmpty()) {
            builder.setPositiveButton(R.string.remote_ok) { _, _ -> dismissed = true }
        } else {
            builder.setPositiveButton(R.string.remote_open) { _, _ ->
                dismissed = true
                open(activity, news.link)
            }
            builder.setNegativeButton(R.string.remote_ok) { _, _ -> dismissed = true }
        }
        show(activity, builder)
    }

    private fun show(activity: MainActivity, builder: AlertDialog.Builder): AlertDialog {
        val dialog = builder.create()
        dialog.setOnCancelListener { dismissed = true }
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = dialog.dismiss()
        })
        dialog.show()
        return dialog
    }

    private fun open(activity: MainActivity, link: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.no_link_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copy(activity: MainActivity, link: String) {
        activity.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("apk", link))
        Toast.makeText(activity, R.string.remote_copied, Toast.LENGTH_SHORT).show()
    }
}
