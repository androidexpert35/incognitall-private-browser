package com.tony.incognitall.presentation.screen.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tony.incognitall.presentation.ui.theme.MotionTokens
import com.tony.incognitall.presentation.ui.theme.SwitchOff
import com.tony.incognitall.presentation.ui.theme.SwitchOn
import com.tony.incognitall.presentation.ui.theme.TextPrimary

/**
 * Drawing of a switch. It has no behaviour or semantics: the whole row that holds it is the control
 * and must be `toggleable`.
 *
 * @param checked Whether the switch is shown as on.
 */
@Composable
fun SwitchTrack(checked: Boolean, modifier: Modifier = Modifier) {
    val color by animateColorAsState(
        targetValue = if (checked) SwitchOn else SwitchOff,
        animationSpec = tween(MotionTokens.DurationShort),
        label = "switch_color",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = tween(MotionTokens.DurationShort),
        label = "switch_knob",
    )
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .background(color, CircleShape)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset(knobOffset.roundToPx(), 0) }
                .size(20.dp)
                .background(TextPrimary, CircleShape),
        )
    }
}
