package id.applock.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import id.applock.R
import id.applock.core.Pin
import kotlin.math.roundToInt

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

internal data class Palette(
    val paper: Int,
    val ink: Int,
    val muted: Int,
    val line: Int,
    val panel: Int,
    val blue: Int,
    val onBlue: Int,
    val input: Int,
    val error: Int
)

private val daylight = Palette(
    paper = 0xfff5f6f8.toInt(), ink = 0xff181b22.toInt(), muted = 0xff555e6e.toInt(),
    line = 0xffdce0e6.toInt(), panel = 0xffffffff.toInt(), blue = 0xff244eb7.toInt(),
    onBlue = Color.WHITE, input = 0xffe9ecf2.toInt(), error = 0xffa12626.toInt()
)
private val night = Palette(
    paper = 0xff14161b.toInt(), ink = 0xfff1f2f6.toInt(), muted = 0xffafb7c6.toInt(),
    line = 0xff353a46.toInt(), panel = 0xff20232a.toInt(), blue = 0xffb4c6ff.toInt(),
    onBlue = 0xff12204b.toInt(), input = 0xff272b34.toInt(), error = 0xffffa5a5.toInt()
)
internal val Context.nightMode: Boolean
    get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
internal val Context.ui: Palette get() = if (nightMode) night else daylight
internal object AppColors {
    val gate = 0xff181b22.toInt()
    val gateMuted = 0xffc4c5cc.toInt()
}

@SuppressLint("ViewConstructor") // Created programmatically, never inflated from XML.
internal class Screen(
    context: Context,
    dark: Boolean = false,
    scrollContent: Boolean = true,
    centerContent: Boolean = false
) : FrameLayout(context) {
    var onKeyboardVisibilityChanged: ((Boolean) -> Unit)? = null
    val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    private val header = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val footer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var horizontalInset = 0
    private var layoutWidth = 0

    init {
        setBackgroundColor(if (dark) AppColors.gate else context.ui.paper)
        val appearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        val body = if (scrollContent) {
            ScrollView(context).apply {
                isFillViewport = true
                clipToPadding = false
                isVerticalScrollBarEnabled = false
                val content = if (centerContent) CenteredScrollContent(context, column) else column
                addView(content, FrameLayout.LayoutParams(-1, -2))
            }
        } else column
        val shell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addBlock(header)
            addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
            addBlock(footer)
        }
        addView(shell, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        setOnApplyWindowInsetsListener { _, insets ->
            (context as? Activity)?.window?.decorView?.windowInsetsController
                ?.setSystemBarsAppearance(if (dark || context.nightMode) 0 else appearance, appearance)
            val safe = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
            )
            horizontalInset = maxOf(safe.left, safe.right)
            shell.setPadding(horizontalInset, safe.top, horizontalInset, safe.bottom)
            applyGutters()
            onKeyboardVisibilityChanged?.invoke(insets.isVisible(WindowInsets.Type.ime()))
            insets
        }
        requestApplyInsets()
    }

    fun setHeader(view: View) {
        header.addBlock(view)
        applyGutters()
    }

    fun setFooter(view: View) {
        footer.addBlock(view)
        applyGutters()
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        layoutWidth = MeasureSpec.getSize(widthSpec)
        applyGutters()
        super.onMeasure(widthSpec, heightSpec)
    }

    private fun applyGutters() {
        val available = (layoutWidth - horizontalInset * 2).coerceAtLeast(0)
        val comfortableMargin = context.dp(if (available in 1 until context.dp(360)) 16 else 24)
        val gutter = maxOf(comfortableMargin, (available - context.dp(480)) / 2)
        header.setPadding(gutter, if (header.childCount > 0) context.dp(4) else 0, gutter, 0)
        column.setPadding(gutter, context.dp(16), gutter, context.dp(16))
        val footerSpacing = footer.childCount > 0
        footer.setPadding(gutter, if (footerSpacing) context.dp(8) else 0, gutter, if (footerSpacing) context.dp(12) else 0)
    }

}

@SuppressLint("ViewConstructor") // The viewport measures the content before centering it.
private class CenteredScrollContent(context: Context, private val content: View) : FrameLayout(context) {
    init { addView(content, LayoutParams(-1, -2)) }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        content.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        setMeasuredDimension(width, resolveSize(content.measuredHeight, heightSpec))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val offset = ((height - content.measuredHeight) / 2).coerceAtLeast(0)
        content.layout(0, offset, width, offset + content.measuredHeight)
    }
}

internal fun Context.label(value: CharSequence, size: Float, color: Int = ui.ink, headline: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = Typeface.create(if (headline) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        if (headline) {
            letterSpacing = -0.035f
            isAccessibilityHeading = true
        }
    }

internal fun Context.surface(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
    if (stroke != null) setStroke(dp(1), stroke)
}

internal fun Context.action(
    value: CharSequence,
    primary: Boolean = false,
    dark: Boolean = false,
    onClick: () -> Unit
) = Button(this).apply {
    text = value
    isAllCaps = false
    textSize = 15f
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    minHeight = context.dp(48)
    minimumHeight = context.dp(48)
    setTextColor(when {
        dark -> Color.WHITE
        primary -> context.ui.onBlue
        else -> context.ui.blue
    })
    val fill = when {
        primary && dark -> Color.WHITE
        primary -> context.ui.blue
        else -> Color.TRANSPARENT
    }
    if (primary && dark) setTextColor(AppColors.gate)
    background = RippleDrawable(
        ColorStateList.valueOf(if (dark && !primary || primary && !dark) 0x30ffffff else 0x181846bf),
        context.surface(fill, 14),
        context.surface(Color.WHITE, 14)
    )
    setPadding(context.dp(12), 0, context.dp(12), 0)
    setOnClickListener { onClick() }
}

internal fun LinearLayout.addBlock(view: View, top: Int = 0) {
    addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })
}

internal fun Context.toolbar(
    title: String,
    back: (() -> Unit)? = null,
    trailing: View? = null
) = FrameLayout(this).apply {
    minimumHeight = dp(56)
    if (back != null) {
        addView(ImageButton(context).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(context.ui.ink)
            contentDescription = "Kembali"
            background = RippleDrawable(
                ColorStateList.valueOf(0x161846bf), null, context.surface(Color.WHITE, 24)
            )
            setOnClickListener { back() }
        }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START or Gravity.CENTER_VERTICAL))
        addView(label(title, 22f, headline = true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
            marginStart = dp(48)
            marginEnd = dp(48)
        })
    } else {
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(56)
            addView(label(title, 27f, headline = true), LinearLayout.LayoutParams(0, -2, 1f))
            if (trailing != null) addView(trailing, LinearLayout.LayoutParams(-2, -2))
        }, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
    }
}

@Suppress("UseSwitchCompatOrMaterialCode")
internal fun Context.switchControl(
    title: String,
    checked: Boolean,
    description: String? = null,
    change: (Boolean) -> Unit
) = Switch(this).apply {
    text = if (description == null) title else SpannableString(title + "\n" + description).apply {
        val start = title.length + 1
        setSpan(RelativeSizeSpan(.875f), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(context.ui.muted), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    setTextColor(context.ui.ink)
    textSize = 16f
    gravity = Gravity.CENTER_VERTICAL
    minHeight = dp(60)
    switchMinWidth = dp(40)
    switchPadding = dp(12)
    setPadding(0, dp(8), 0, dp(8))
    isChecked = checked
    val checkedStates = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    trackTintList = ColorStateList(checkedStates, intArrayOf(context.ui.blue, context.ui.muted))
    thumbTintList = ColorStateList(checkedStates, intArrayOf(context.ui.onBlue, Color.WHITE))
    background = RippleDrawable(ColorStateList.valueOf(0x161846bf), null, context.surface(Color.WHITE, 8))
    setOnCheckedChangeListener { _, value -> change(value) }
}

internal fun Context.settingsGroup(vararg rows: View) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = surface(context.ui.panel, 16)
    setPadding(dp(16), 0, dp(16), 0)
    rows.forEachIndexed { index, row ->
        if (index > 0) addView(View(context).apply { setBackgroundColor(context.ui.line) }, LinearLayout.LayoutParams(-1, dp(1)))
        addBlock(row)
    }
}

internal fun Context.settingAction(title: String, onClick: () -> Unit) = action(title, onClick = onClick).apply {
    gravity = Gravity.START or Gravity.CENTER_VERTICAL
    minHeight = context.dp(56)
    minimumHeight = context.dp(56)
    setPadding(0, context.dp(8), 0, context.dp(8))
}

@SuppressLint("ViewConstructor") // Created programmatically, never inflated from XML.
internal class PinForm(
    context: Context,
    title: CharSequence,
    hint: CharSequence,
    private val onComplete: (String) -> Unit
) : LinearLayout(context) {
    private val entered = StringBuilder()
    private val indicators = context.label("", 19f).apply { gravity = Gravity.CENTER }
    private val status = context.label("", 14f, context.ui.error).apply {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        minHeight = context.dp(24)
    }
    private val keys = mutableListOf<Button>()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addBlock(context.label(title, 32f, headline = true).apply { gravity = Gravity.CENTER })
        addBlock(context.label(hint, 15f, context.ui.muted).apply { gravity = Gravity.CENTER }, 8)
        addBlock(indicators, 14)
        addBlock(status, 4)
        val keypad = object : LinearLayout(context) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                val width = minOf(View.MeasureSpec.getSize(widthSpec), context.dp(288))
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), heightSpec)
            }
        }.apply { orientation = VERTICAL }
        val values = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        for (row in values.chunked(3)) {
            val line = LinearLayout(context)
            for (value in row) {
                val item = if (value.isEmpty()) {
                    View(context)
                } else {
                    context.action(value) { press(value) }.apply {
                        textSize = 23f
                        minHeight = context.dp(56)
                        minimumHeight = context.dp(56)
                        setTextColor(context.ui.ink)
                        background = RippleDrawable(
                            ColorStateList.valueOf(0x181846bf), context.surface(context.ui.input, 14),
                            context.surface(Color.WHITE, 14)
                        )
                        if (value == "⌫") contentDescription = "Hapus angka terakhir"
                        keys.add(this)
                    }
                }
                line.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginStart = context.dp(4)
                    marginEnd = context.dp(4)
                })
            }
            keypad.addBlock(line, 8)
        }
        addView(keypad, LayoutParams(-1, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        updateIndicators()
    }

    fun showError(message: CharSequence, allowInput: Boolean = true) {
        status.text = message
        keys.forEach { it.isEnabled = allowInput }
    }

    private fun press(value: String) {
        status.text = ""
        if (value == "⌫") {
            if (entered.isNotEmpty()) entered.deleteCharAt(entered.lastIndex)
        } else {
            entered.append(value)
        }
        updateIndicators()
        if (entered.length == Pin.LENGTH) {
            val pin = entered.toString()
            entered.clear()
            updateIndicators()
            onComplete(pin)
        }
    }

    private fun updateIndicators() {
        indicators.text = List(Pin.LENGTH) { if (it < entered.length) "●" else "○" }.joinToString(" ")
        indicators.contentDescription = context.getString(R.string.pin_progress, entered.length, Pin.LENGTH)
    }
}

internal fun PinForm.refreshCooldown(showWrong: Boolean = false) {
    val remaining = Pin.cooldownLeft(context)
    when {
        remaining > 0 -> {
            showError("Coba lagi dalam %d detik.".format((remaining + 999) / 1000), allowInput = false)
            postDelayed({ if (isAttachedToWindow) refreshCooldown() }, 1000)
        }
        showWrong -> showError("PIN salah. Coba lagi.")
        else -> showError("")
    }
}

@Suppress("DEPRECATION")
internal fun Activity.setupWindow() {
    window.setDecorFitsSystemWindows(false)
    if (Build.VERSION.SDK_INT < 35) {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
    }
    window.isNavigationBarContrastEnforced = false
}
