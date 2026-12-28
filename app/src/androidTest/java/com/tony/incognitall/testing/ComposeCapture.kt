package com.tony.incognitall.testing

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.test.platform.app.InstrumentationRegistry
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProportionalDensity
import java.io.File

/*
 * Visual checks. MainActivity is FLAG_SECURE, so screenshots of the app are black: content is
 * drawn in the plain test activity of createComposeRule() and captured from the semantics tree.
 */

/** Sets [content] with the app theme and scaling, as MainActivity does. */
fun ComposeContentTestRule.setAppContent(content: @Composable () -> Unit) {
    setContent {
        ProportionalDensity {
            IncognitAllPrivateBrowserTheme(content)
        }
    }
}

/**
 * Saves this node as `<name>.png`. Under Gradle the file is copied to
 * `app/build/outputs/connected_android_test_additional_output/`.
 */
fun SemanticsNodeInteraction.saveCapture(name: String): File {
    val outputDir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        ?.let(::File)
        ?: checkNotNull(InstrumentationRegistry.getInstrumentation().targetContext.externalCacheDir)
    outputDir.mkdirs()
    val file = File(outputDir, "$name.png")
    val bitmap = captureToImage().asAndroidBitmap()
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    return file
}
