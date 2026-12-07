package com.z10cam.ui.coui.liquid

// Adapted from Kyant0/AndroidLiquidGlass for coui-blur 2.1.0 (Apache 2.0).

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import io.github.suqi8.coui.kmp.blur.Backdrop

@Composable
internal fun rememberCombinedBackdrop(vararg backdrops: Backdrop): Backdrop =
    remember(*backdrops) { CombinedBackdrop(*backdrops) }

@Immutable
private class CombinedBackdrop(vararg val backdrops: Backdrop) : Backdrop {

    override val isCoordinatesDependent: Boolean = backdrops.any { it.isCoordinatesDependent }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Int,
    ) {
        for (backdrop in backdrops) {
            with(backdrop) {
                drawBackdrop(density, coordinates, layerBlock, downscaleFactor)
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CombinedBackdrop) return false
        return backdrops.contentEquals(other.backdrops)
    }

    override fun hashCode(): Int = backdrops.contentHashCode()
}
