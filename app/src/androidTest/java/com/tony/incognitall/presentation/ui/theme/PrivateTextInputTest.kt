package com.tony.incognitall.presentation.ui.theme

import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivateTextInputTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fieldOnScreen_asksTheKeyboardNotToLearn() {
        composeRule.setContent { PrivateTextInput { Field() } }

        assertThat(noLearningRequested()).isTrue()
    }

    @Test
    fun fieldInDialog_asksTheKeyboardNotToLearn() {
        composeRule.setContent {
            PrivateTextInput {
                AppAlertDialog(
                    onDismissRequest = {},
                    confirmButton = { Text("OK") },
                    title = { Text("Title") },
                    text = { Field() },
                )
            }
        }

        assertThat(noLearningRequested()).isTrue()
    }

    @androidx.compose.runtime.Composable
    private fun Field() = BasicTextField("", onValueChange = {}, modifier = Modifier.testTag("field"))

    private fun noLearningRequested(): Boolean {
        val node = composeRule.onNodeWithTag("field").requestFocus().fetchSemanticsNode()
        val view: View = (node.root as RootForTest as ViewRootForTest).view
        val info = EditorInfo()
        composeRule.runOnIdle { view.onCreateInputConnection(info) }
        return info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
    }
}
