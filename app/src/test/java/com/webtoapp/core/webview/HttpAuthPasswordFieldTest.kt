package com.webtoapp.core.webview

import android.app.Application
import android.text.method.PasswordTransformationMethod
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HttpAuthPasswordFieldTest {
    @Test
    fun `new and prefilled passwords are masked until revealed`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val sample = "sample123"
        for (initialPassword in listOf("", sample)) {
            val layout = LinearLayout(context)
            layout.addHttpAuthPasswordField(initialPassword)
            val password = layout.findViewWithTag<EditText>("auth_password")
            val toggle = layout.getChildAt(1) as CheckBox
            assertThat(toggle.isChecked).isFalse()
            assertThat(password.text.toString()).isEqualTo(initialPassword)
            if (initialPassword.isEmpty()) password.append(sample)

            assertThat(password.transformationMethod).isInstanceOf(PasswordTransformationMethod::class.java)
            val masked = displayedText(password)
            assertThat(masked).hasLength(sample.length)
            assertThat(masked.toSet()).containsNoneIn(sample.toSet())
            toggle.performClick()
            assertThat(displayedText(password)).isEqualTo(sample)
            toggle.performClick()
            assertThat(displayedText(password)).isEqualTo(masked)
            assertThat(password.text.toString()).isEqualTo(sample)
            assertThat(password.selectionStart).isEqualTo(sample.length)
        }
    }

    private fun displayedText(field: EditText): String =
        (field.transformationMethod?.getTransformation(field.text, field) ?: field.text).toString()
}
