package com.thelightphone.sdk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE, qualifiers = "w411dp-h472dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LightTextLayoutTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun `400 character monospace line wraps without horizontal overflow in LP3 viewport`() {
        val text = "x".repeat(400)
        lateinit var layout: TextLayoutResult
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            activity.get().setContent {
                LightTheme {
                    Box(Modifier.size(411.dp, 472.dp).padding(12.dp)) {
                        LightText(
                            text = text,
                            variant = LightTextVariant.Detail,
                            monospace = true,
                            modifier = Modifier.fillMaxWidth(),
                            onTextLayout = { layout = it },
                        )
                    }
                }
            }
            compose.waitForIdle()
            assertTrue(layout.lineCount > 3, "The native text layout must wrap the unbroken line")
            assertFalse(layout.didOverflowWidth)
            for (offset in text.indices) {
                val glyph = layout.getBoundingBox(offset)
                assertTrue(glyph.left >= 0f && glyph.right <= layout.size.width, "Glyph $offset escaped the text viewport")
            }
        } finally {
            activity.pause().stop().destroy()
        }
    }
}
