package com.z10cam.ui.miuix.liquid

// Adapted from Kyant0/AndroidLiquidGlass (Apache 2.0).
// Draws InnerShadowPainter directly onto ContentDrawScope (NO layer.record -> zero Compose 1.11
// LayoutNodeDrawScope.getDensity recursion and zero extra offscreen GPU layer allocation).

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope.Companion.DefaultBlendMode
import androidx.compose.ui.graphics.shadow.InnerShadowPainter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

@Immutable
internal data class InnerShadow(
    val radius: Dp = 16.dp,
    val spread: Dp = 0.dp,
    val offset: DpOffset = DpOffset.Zero,
    val color: Color = Color.Black.copy(alpha = 0.15f),
    val alpha: Float = 1f,
    val blendMode: BlendMode = DefaultBlendMode,
)

internal fun Modifier.innerShadow(
    shape: Shape,
    block: DrawScope.() -> InnerShadow?,
): Modifier = this then InnerShadowElement(shape, block)

private data class InnerShadowElement(
    val shape: Shape,
    val block: DrawScope.() -> InnerShadow?,
) : ModifierNodeElement<InnerShadowNode>() {
    override fun create(): InnerShadowNode = InnerShadowNode(shape, block)
    override fun update(node: InnerShadowNode) {
        node.shape = shape
        node.block = block
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "innerShadow"
        properties["shape"] = shape
    }
}

private class InnerShadowNode(
    var shape: Shape,
    var block: DrawScope.() -> InnerShadow?,
) : Modifier.Node(), DrawModifierNode {

    private var cachedShadow: InnerShadow? = null
    private var cachedShape: Shape? = null
    private var cachedPainter: InnerShadowPainter? = null

    override fun onDetach() {
        cachedPainter = null
        cachedShadow = null
        cachedShape = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.width <= 1f || size.height <= 1f) return
        val shadow = block() ?: return
        if (shadow.alpha <= 0.005f || (shadow.radius <= 0.dp && shadow.spread <= 0.dp)) return
        val painter = if (shadow == cachedShadow && shape == cachedShape && cachedPainter != null) {
            cachedPainter!!
        } else {
            InnerShadowPainter(
                shape = shape,
                shadow = Shadow(
                    radius = shadow.radius,
                    color = shadow.color,
                    spread = shadow.spread,
                    offset = shadow.offset,
                    alpha = shadow.alpha,
                    blendMode = shadow.blendMode,
                ),
            ).also {
                cachedShadow = shadow
                cachedShape = shape
                cachedPainter = it
            }
        }
        runCatching {
            with(painter) { draw(size) }
        }
    }
}
