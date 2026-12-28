package com.stepplayer.turbo

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/** فئة خاصة حتى لا يتعارض المزود مع مزودات المكتبات. */
class ShareProvider : FileProvider()

/** يرسم بطاقة النتيجة ويفتح قائمة المشاركة. */
object ShareCard {
    fun share(context: Context, score: Int, code: String?) {
        val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 1080f, 1350f, 0xFF07070C.toInt(), 0xFF241033.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, 1350f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        paint.color = 0xFFFF2E63.toInt()
        canvas.drawRect(36f, 36f, 1044f, 1314f, paint)
        paint.style = Paint.Style.FILL

        BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_art)?.let {
            canvas.drawBitmap(it, null, Rect(390, 100, 690, 400), paint)
        }
        fun line(value: String, y: Float, size: Float, color: Int) {
            paint.textAlign = Paint.Align.CENTER
            paint.isFakeBoldText = true
            paint.textSize = size
            paint.color = color
            canvas.drawText(value, 540f, y, paint)
        }
        line("Step Player Turbo", 500f, 76f, 0xFFFFF4F6.toInt())
        line(context.getString(R.string.share_title), 590f, 44f, 0xFF00F0FF.toInt())
        line("$score", 830f, 220f, 0xFFFF8C00.toInt())
        line("/ 1000", 900f, 44f, 0xFF9D93B5.toInt())
        line(context.getString(R.string.share_rank, Warmup.rankName(context)), 1020f, 56f, 0xFFFFF4F6.toInt())
        line(context.getString(R.string.share_streak, Warmup.streak(context).toString()), 1100f, 48f, 0xFFFF2E63.toInt())
        if (code != null) line(context.getString(R.string.share_code, code), 1220f, 52f, 0xFF00F0FF.toInt())

        try {
            val folder = File(context.cacheDir, "share").apply { mkdirs() }
            val file = File(folder, "step-player-turbo.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("", uri)
            context.startActivity(Intent.createChooser(send, context.getString(R.string.share_result)))
        } catch (_: IOException) {
            Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.share_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
