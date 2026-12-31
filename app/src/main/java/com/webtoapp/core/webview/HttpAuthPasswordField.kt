package com.webtoapp.core.webview

import com.webtoapp.ui.design.applyDialogCheck
import com.webtoapp.ui.design.applyDialogField
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import com.webtoapp.core.i18n.Strings

internal fun LinearLayout.addHttpAuthPasswordField(initialPassword: String = "") {
    val password = EditText(context).apply {
        applyDialogField()
        tag = "auth_password"
        hint = Strings.httpAuthPassword
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        setText(initialPassword)
    }
    addView(password)
    addView(CheckBox(context).apply {
        applyDialogCheck()
        text = Strings.httpAuthShowPassword
        setOnCheckedChangeListener { _, checked ->
            val variation = if (checked) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                else InputType.TYPE_TEXT_VARIATION_PASSWORD
            password.inputType = InputType.TYPE_CLASS_TEXT or variation
            password.setSelection(password.length())
        }
    })
}
