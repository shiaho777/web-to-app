package com.webtoapp.ui.design

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.shape.MaterialShapeDrawable
import com.webtoapp.core.shell.ShellConfig
import com.webtoapp.ui.theme.AppThemeType
import com.webtoapp.ui.theme.AppThemes
import com.webtoapp.ui.theme.RuntimeSurface
import com.webtoapp.ui.theme.raisedSurface
import com.webtoapp.ui.theme.tonalSurfaces
import kotlin.math.roundToInt

private fun dialogPalette(context: Context, config: ShellConfig?): ColorScheme {
    if (config == null) return RuntimeSurface.colors
    val night = when (config.darkMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    val type = AppThemeType.entries.firstOrNull { it.name == config.themeType } ?: AppThemeType.KIMI_NO_NAWA
    val theme = AppThemes.getTheme(type)
    val base = if (night) theme.darkColors else theme.lightColors
    return (config.runtimeColors?.forDevice(context)?.apply(base, night) ?: base).tonalSurfaces()
}

internal class WtaNativeDialog(
    owner: Context,
    config: ShellConfig? = null,
    private val palette: ColorScheme = dialogPalette(owner, config)
) : AlertDialog.Builder(
    owner,
    if (palette.surface.luminance() < palette.onSurface.luminance()) android.R.style.Theme_Material_Dialog_Alert
    else android.R.style.Theme_Material_Light_Dialog_Alert
) {
    private val density = owner.resources.displayMetrics.density
    private fun px(value: Int) = (value * density).roundToInt()
    private fun surface(color: Color, radius: Int) = MaterialShapeDrawable().apply {
        setCornerSize(radius * density)
        fillColor = ColorStateList.valueOf(color.toArgb())
    }

    override fun setTitle(title: CharSequence?): WtaNativeDialog {
        setCustomTitle(TextView(context).apply {
            text = title
            textSize = 20f
            setTextColor(palette.onSurface.toArgb())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPaddingRelative(px(24), px(22), px(24), px(12))
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        return this
    }

    override fun setItems(items: Array<out CharSequence>?, listener: DialogInterface.OnClickListener?): WtaNativeDialog {
        val rows = items?.toList().orEmpty()
        setAdapter(object : ArrayAdapter<CharSequence>(context, android.R.layout.simple_list_item_1, rows) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (convertView as? TextView ?: TextView(context).apply {
                    setTextColor(palette.onSurface.toArgb())
                    setPaddingRelative(px(24), px(12), px(24), px(12))
                    minHeight = px(52)
                    gravity = Gravity.CENTER_VERTICAL
                    textSize = 16f
                }).apply { text = rows[position] }
            }
        }, listener)
        return this
    }

    override fun create(): AlertDialog = super.create().also { dialog ->
        val animate = WtaMotion.motionEnabled &&
            (android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled())
        dialog.window?.setWindowAnimations(if (animate) com.webtoapp.R.style.WtaDialogMotion else 0)
        dialog.window?.setBackgroundDrawable(surface(palette.raisedSurface, 28))
        dialog.setOnShowListener {
            dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(palette.onSurfaceVariant.toArgb())
            dialog.listView?.divider = null
            val confirm = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            val cancel = dialog.getButton(DialogInterface.BUTTON_NEGATIVE)
            val extra = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
            confirm?.let { styleButton(it, true) }
            cancel?.let { styleButton(it, false) }
            extra?.let { styleButton(it, false) }
        }
    }

    private fun styleButton(button: Button, primary: Boolean) {
        val ink = if (primary) palette.onPrimary else palette.primary
        button.isAllCaps = false
        button.setTextColor(ink.toArgb())
        button.backgroundTintList = null
        button.background = RippleDrawable(
            ColorStateList.valueOf(ink.copy(alpha = .14f).toArgb()),
            surface(if (primary) palette.primary else Color.Transparent, 28),
            surface(ink, 28)
        )
        button.setPaddingRelative(px(16), px(8), px(16), px(8))
        button.minimumHeight = px(48)
    }
}

internal fun EditText.applyDialogField() {
    val colors = RuntimeSurface.colors
    val density = resources.displayMetrics.density
    val inset = (14 * density).roundToInt()
    val focused = intArrayOf(android.R.attr.state_focused)
    val shape = MaterialShapeDrawable().apply {
        setCornerSize(16 * density)
        fillColor = ColorStateList(
            arrayOf(focused, intArrayOf()),
            intArrayOf(colors.surfaceContainerHighest.toArgb(), colors.surfaceContainerLow.toArgb())
        )
    }
    backgroundTintList = null
    background = shape
    setTextColor(colors.onSurface.toArgb())
    setHintTextColor(colors.onSurfaceVariant.toArgb())
    setPaddingRelative(inset, inset, inset, inset)
    minimumHeight = (54 * density).roundToInt()
}

internal fun CheckBox.applyDialogCheck() {
    val colors = RuntimeSurface.colors
    setTextColor(colors.onSurface.toArgb())
    buttonTintList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(colors.primary.toArgb(), colors.onSurfaceVariant.toArgb())
    )
}
