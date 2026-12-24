package com.ruwano.launcher.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * What a row, a card or a key shows while it is pressed ([pressed], over its own fill and under its words) and while a
 * keyboard or a D-pad stands on it (a ring inside its edge: a card clips what is drawn outside). Every `clickable`,
 * `toggleable` and `selectable` gets it from the theme; the filled buttons have colors of their own ([RuwanoButton]).
 */
internal data class RuwanoIndication(val pressed: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, pressed)

    private class Node(private val source: InteractionSource, private val pressed: Color) : Modifier.Node(), DrawModifierNode {
        private val presses = mutableSetOf<PressInteraction.Press>()
        private var focuses = 0

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> presses += i
                        is PressInteraction.Release -> presses -= i.press
                        is PressInteraction.Cancel -> presses -= i.press
                        is FocusInteraction.Focus -> focuses++
                        is FocusInteraction.Unfocus -> focuses--
                    }
                    invalidateDraw()
                }
            }
        }

        override fun onDetach() {
            presses.clear()
            focuses = 0
        }

        override fun ContentDrawScope.draw() {
            if (presses.isNotEmpty()) drawRect(pressed)
            drawContent()
            if (focuses > 0) ring(-(RuwanoFocusRingGap + RuwanoFocusRingWidth).toPx())
        }
    }
}

internal val RuwanoRowIndication = RuwanoIndication(RuwanoSurfaceRaisedPressed)

/** The focus ring around a filled button, [RuwanoFocusRingGap] outside its edge. */
internal fun Modifier.focusRing(on: Boolean): Modifier = drawWithContent {
    drawContent()
    if (on) ring(RuwanoFocusRingGap.toPx())
}

/** A ring whose inner edge is [out] px outside the bounds (inside them when negative). */
private fun DrawScope.ring(out: Float) {
    val width = RuwanoFocusRingWidth.toPx()
    val away = out + width / 2
    val corner = (RuwanoRadius.toPx() + away).coerceAtLeast(0f)
    drawRoundRect(
        RuwanoFocusRing,
        topLeft = Offset(-away, -away),
        size = Size(size.width + 2 * away, size.height + 2 * away),
        cornerRadius = CornerRadius(corner),
        style = Stroke(width),
    )
}
