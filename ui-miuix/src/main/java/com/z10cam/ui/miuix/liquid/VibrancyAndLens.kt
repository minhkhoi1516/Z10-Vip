package com.z10cam.ui.miuix.liquid

// Adapted from Kyant0/AndroidLiquidGlass & compose-miuix-ui/miuix (Apache 2.0).
// Directly drives Android 13+ (API 33+) android.graphics.RuntimeShader + RenderEffect chaining.

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader as AndroidRuntimeShader
import android.os.Build
import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.blur.BackdropEffectScope
import kotlin.math.ceil

private val vibrancyRenderEffect: AndroidRenderEffect by lazy {
    val cm = ColorMatrix().apply { setSaturation(1.5f) }
    AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
}

private val lensShaderCache = ThreadLocal<AndroidRuntimeShader>()
private val lensDispersionShaderCache = ThreadLocal<AndroidRuntimeShader>()

internal fun BackdropEffectScope.vibrancy() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val prev = renderEffect?.asAndroidRenderEffect()
    val next = if (prev != null) {
        AndroidRenderEffect.createChainEffect(vibrancyRenderEffect, prev)
    } else {
        vibrancyRenderEffect
    }
    renderEffect = next.asComposeRenderEffect()
}

internal fun BackdropEffectScope.lens(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    depthEffect: Boolean = false,
    @FloatRange(from = 0.0) chromaticAberration: Float = 0f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (refractionHeight <= 0.5f || refractionAmount <= 0.5f) return
    if (size.width <= 1f || size.height <= 1f) return
    val radii = shape.cornerRadiiPx(size, layoutDirection, this) ?: return

    runCatching {
        val useDispersion = chromaticAberration > 0f
        val shader = if (useDispersion) {
            lensDispersionShaderCache.get() ?: AndroidRuntimeShader(LENS_DISPERSION_SHADER).also {
                lensDispersionShaderCache.set(it)
            }
        } else {
            lensShaderCache.get() ?: AndroidRuntimeShader(LENS_SHADER).also {
                lensShaderCache.set(it)
            }
        }

        val paddingPx = padding
        if (paddingPx > 0f) {
            padding = (paddingPx - refractionAmount).coerceAtLeast(0f)
        }

        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
        shader.setFloatUniform("refractionHeight", refractionHeight)
        shader.setFloatUniform("refractionAmount", -refractionAmount)
        shader.setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
        if (useDispersion) {
            shader.setFloatUniform("chromaticAberration", chromaticAberration)
        }

        val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        val prev = renderEffect?.asAndroidRenderEffect()
        val chained = if (prev != null) {
            AndroidRenderEffect.createChainEffect(lensEffect, prev)
        } else {
            lensEffect
        }
        renderEffect = chained.asComposeRenderEffect()
    }
}

private fun Shape.cornerRadiiPx(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): FloatArray? {
    val maxRadius = ceil(size.minDimension / 2f)
    return when (this) {
        is CornerBasedShape -> {
            val tl = topStart.toPx(size, density).coerceAtMost(maxRadius)
            val tr = topEnd.toPx(size, density).coerceAtMost(maxRadius)
            val br = bottomEnd.toPx(size, density).coerceAtMost(maxRadius)
            val bl = bottomStart.toPx(size, density).coerceAtMost(maxRadius)
            if (layoutDirection == LayoutDirection.Ltr) {
                floatArrayOf(tl, tr, br, bl)
            } else {
                floatArrayOf(tr, tl, bl, br)
            }
        }
        else -> floatArrayOf(maxRadius, maxRadius, maxRadius, maxRadius)
    }
}

private const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

float sdRoundedRectangle(float2 coord, float2 halfSize, float4 radii) {
    float r = coord.x > 0.0
        ? (coord.y > 0.0 ? radii.z : radii.y)
        : (coord.y > 0.0 ? radii.w : radii.x);
    float2 q = abs(coord) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 gradSdRoundedRectangle(float2 coord, float2 halfSize, float4 radii) {
    float r = coord.x > 0.0
        ? (coord.y > 0.0 ? radii.z : radii.y)
        : (coord.y > 0.0 ? radii.w : radii.x);
    float2 q = abs(coord) - halfSize + r;
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(coord) * normalize(max(q, 0.0));
    } else {
        float gradX = step(q.y, q.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float sd = sdRoundedRectangle(centeredCoord, halfSize, cornerRadii);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);
    float4 maxGradRadius = float4(min(halfSize.x, halfSize.y));
    float4 gradRadius = min(cornerRadii * 1.5, maxGradRadius);
    float2 normal = gradSdRoundedRectangle(centeredCoord, halfSize, gradRadius);
    float refractedDistance = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float2 refractedDirection = normalize(normal + depthEffect * normalize(centeredCoord + 1e-5));
    float2 refractedCoord = coord + refractedDistance * refractedDirection;
    return content.eval(refractedCoord);
}
"""

private const val LENS_DISPERSION_SHADER = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

float sdRoundedRectangle(float2 coord, float2 halfSize, float4 radii) {
    float r = coord.x > 0.0
        ? (coord.y > 0.0 ? radii.z : radii.y)
        : (coord.y > 0.0 ? radii.w : radii.x);
    float2 q = abs(coord) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 gradSdRoundedRectangle(float2 coord, float2 halfSize, float4 radii) {
    float r = coord.x > 0.0
        ? (coord.y > 0.0 ? radii.z : radii.y)
        : (coord.y > 0.0 ? radii.w : radii.x);
    float2 q = abs(coord) - halfSize + r;
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(coord) * normalize(max(q, 0.0));
    } else {
        float gradX = step(q.y, q.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float sd = sdRoundedRectangle(centeredCoord, halfSize, cornerRadii);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);
    float4 maxGradRadius = float4(min(halfSize.x, halfSize.y));
    float4 gradRadius = min(cornerRadii * 1.5, maxGradRadius);
    float2 normal = gradSdRoundedRectangle(centeredCoord, halfSize, gradRadius);
    float refractedDistance = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float2 refractedDirection = normalize(normal + depthEffect * normalize(centeredCoord + 1e-5));
    float2 refractedCoord = coord + refractedDistance * refractedDirection;

    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / max(halfSize.x * halfSize.y, 1.0));
    float2 dispersedCoord = float2(0.0, 1.0) * refractedDistance * dispersionIntensity * 0.5;

    half4 red = content.eval(refractedCoord + dispersedCoord);
    half4 green = content.eval(refractedCoord);
    half4 blue = content.eval(refractedCoord - dispersedCoord);
    return half4(red.r, green.g, blue.b, (red.a + green.a + blue.a) / 3.0);
}
"""
