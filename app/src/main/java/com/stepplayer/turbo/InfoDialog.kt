package com.stepplayer.turbo

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import com.stepplayer.turbo.databinding.DialogInfoBinding

/** نافذة شرح داكنة بإطار نيوني مشطوف. */
object InfoDialog {
    fun show(context: Context, title: Int, body: Int) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val ui = DialogInfoBinding.inflate(LayoutInflater.from(context))
        ui.root.background = CutDrawable(context, "card")
        ui.title.setText(title)
        ui.body.setText(body)
        ui.close.setOnClickListener { dialog.dismiss() }
        dialog.setContentView(ui.root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        val width = context.resources.displayMetrics.widthPixels * 9 / 10
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
