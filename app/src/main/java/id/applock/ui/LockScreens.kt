package id.applock.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import id.applock.R

internal class LockScreen(
    context: Context,
    target: String,
    biometricLabel: String?,
    onPin: () -> Unit,
    onBiometric: () -> Unit,
    onHome: () -> Unit
) {
    private val feedback: TextView = context.label("", 15f, AppColors.gateMuted).apply {
        gravity = Gravity.CENTER
        visibility = View.GONE
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    val content = Screen(context, dark = true, centerContent = true).apply {
        column.apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_lock)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(context.dp(32), context.dp(32)))
            addBlock(context.label("%s terkunci".format(target), 30f, Color.WHITE, headline = true).apply {
                gravity = Gravity.CENTER
            }, 16)
            addBlock(feedback, 8)
        }
        setFooter(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addBlock(context.action("Masukkan PIN App Lock", primary = true, dark = true, onClick = onPin))
            if (biometricLabel != null) addBlock(context.action(biometricLabel, dark = true, onClick = onBiometric))
            addBlock(context.action("Ke layar utama HP", dark = true, onClick = onHome))
        })
    }

    fun showFeedback(message: String) {
        feedback.visibility = View.VISIBLE
        feedback.text = message
    }
}

internal fun Context.pinScreen(form: PinForm, back: (() -> Unit)?) = Screen(this, centerContent = true).apply {
    setHeader(toolbar("App Lock", back))
    column.addBlock(form)
}
