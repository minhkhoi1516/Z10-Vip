package com.z10cam.core.shaders

import android.graphics.Color
import android.graphics.RuntimeShader
import android.os.Build

/**
 * Authentic OriginOS 7 GPU AGSL Shaders (ported for Android 16 RuntimeShader on Snapdragon 8s Gen 4).
 * Zero system APK replacement required — runs hardware-accelerated on Adreno GPU both inside
 * Z10 Vip's live previews and inside SystemUI Origin Island / Lockscreen hooks.
 */
object OriginOs7Shaders {

    /**
     * OriginOS 7 Big Island Diffuse Light (G2 continuous squircle SDF + dual diagonal specular stroke + inner soft bloom).
     */
    const val BIG_ISLAND_DIFFUSE_LIGHT_AGSL = """
uniform float2 size;
uniform float4 ovalColor1;
uniform float4 ovalColor2;
uniform int enableOval;
uniform float cornerRadius;
uniform float4 strokeColor1;
uniform float4 strokeColor2;
uniform float strokeWidth;
uniform float glowIntensity;
uniform float glowRadius;
uniform float4 shadowColor;
uniform int enableRect;
uniform float uAlpha;
uniform int isG2Style;
uniform float uPhase;

const float gradientWidth = 0.14;
const float diagonalOffset = 0.15;

float roundedRectSDF(float2 point, float2 dimensions, float radius) {
    float halfMinSize = min(dimensions.x, dimensions.y) * 0.5;
    float r = min(radius, halfMinSize);
    float2 center = dimensions * 0.5;
    float2 p = point - center;
    float2 halfSize = dimensions * 0.5 - float2(r);
    float2 comp = abs(p) - halfSize;
    if (isG2Style == 1 && r < halfMinSize) {
        float k = max(r * 0.22, 0.5);
        float2 sm = float2(0.0);
        for (int i = 0; i < 2; i++) {
            float x = comp[i];
            if (x > k) {
                sm[i] = x;
            } else if (x < -k) {
                sm[i] = 0.0;
            } else {
                sm[i] = (x + k) * (x + k) / (4.0 * k);
            }
        }
        return length(max(sm, 0.0)) + min(max(comp.x, comp.y), 0.0) - r;
    }
    return length(max(comp, 0.0)) + min(max(comp.x, comp.y), 0.0) - r;
}

float4 blendMixed(float4 src, bool srcPre, float4 dst, bool dstPre) {
    float3 sp = srcPre ? src.rgb : src.rgb * src.a;
    float3 dp = dstPre ? dst.rgb : dst.rgb * dst.a;
    return float4(sp + dp * (1.0 - src.a), src.a + dst.a * (1.0 - src.a));
}

half4 calculateOvalEffect(float2 fragCoord) {
    float drift = sin(uPhase) * 0.12;
    float2 centerPos = float2(size.x * (0.5 + drift), size.y * 0.96);
    float2 radii1 = max(float2(size.x * 0.44, size.y * 0.48), float2(1.0));
    float2 radii2 = max(float2(size.x * 0.30, size.y * 0.28), float2(1.0));
    float2 d1v = (fragCoord - centerPos) / radii1;
    float2 d2v = (fragCoord - centerPos) / radii2;
    float d1 = dot(d1v, d1v);
    float d2 = dot(d2v, d2v);
    float a1 = d1 <= 1.0 ? (1.0 - sqrt(d1)) : 0.0;
    float a2 = d2 <= 1.0 ? (1.0 - sqrt(d2)) : 0.0;
    half4 c1 = half4(ovalColor1.rgb, ovalColor1.a * a1);
    half4 c2 = half4(ovalColor2.rgb, ovalColor2.a * a2);
    float4 col = float4(c2.rgb * c2.a, c2.a) + float4(c1.rgb * c1.a, c1.a) * (1.0 - c2.a);
    return half4(col);
}

half4 calculateStrokeEffect(float dist, float2 coord) {
    if (dist > 0.0) return half4(0.0);
    float2 uv = coord / max(size, float2(1.0));
    float sf = 0.0;
    if (dist > -strokeWidth && dist <= 0.0) {
        sf = smoothstep(0.5, -0.5, dist) - smoothstep(-strokeWidth + 0.5, -strokeWidth - 0.5, dist);
    }
    float shift = sin(uPhase * 0.85) * 0.18;
    float d1 = (uv.x + shift) * (1.0 - diagonalOffset) - uv.y + diagonalOffset;
    float d2 = (1.0 - uv.x - shift) * (1.0 - diagonalOffset) - uv.y + diagonalOffset;
    half4 outCol = half4(0.0);
    float op2 = smoothstep(gradientWidth, -gradientWidth, d2) * sf;
    if (op2 > 0.001) {
        outCol = mix(outCol, half4(strokeColor2.rgb, strokeColor2.a * op2), op2);
    }
    float op1 = smoothstep(gradientWidth, -gradientWidth, d1) * sf;
    if (op1 > 0.001) {
        outCol = mix(outCol, half4(strokeColor1.rgb, strokeColor1.a * op1), op1);
    }
    return outCol;
}

half4 main(float2 fragCoord) {
    half4 finalColor = half4(0.0);
    if (enableRect != 0) {
        float dist = roundedRectSDF(fragCoord, size, cornerRadius);
        if (dist <= 0.0) {
            float glowEnd = -max(glowRadius, 1.0);
            float gf = 0.0;
            if (dist >= glowEnd) {
                float t = clamp((dist - glowEnd) / (0.0 - glowEnd), 0.0, 1.0);
                gf = t * t * t * (t * (t * 6.0 - 15.0) + 10.0) * glowIntensity;
            }
            float ny = fragCoord.y / max(size.y, 1.0);
            float vg = mix(shadowColor.a * 0.32, shadowColor.a * 0.82, ny);
            float4 glowCol = float4(shadowColor.rgb * (vg * gf), vg * gf);
            float4 stCol = float4(calculateStrokeEffect(dist, fragCoord));
            float4 stPre = float4(stCol.rgb * stCol.a, stCol.a);
            float4 rectCol = stPre + glowCol * (1.0 - stPre.a);
            finalColor = half4(blendMixed(rectCol, true, float4(finalColor), true));
        }
    }
    if (enableOval != 0) {
        half4 ov = calculateOvalEffect(fragCoord);
        finalColor = half4(blendMixed(float4(ov), true, float4(finalColor), true));
    }
    return finalColor * half(clamp(uAlpha, 0.0, 1.0));
}
"""

    /**
     * OriginOS 7 Small Pill Island Diffuse Light (G2 squircle SDF + 3-stop horizontal diffuse + dual edge highlights).
     */
    const val SMALL_ISLAND_DIFFUSE_LIGHT_AGSL = """
uniform float2 size;
uniform float4 linearLeft;
uniform float4 linearMiddle;
uniform float4 linearRight;
uniform float linearMidOffset;
uniform float cornerRadius;
uniform float4 strokeColor1;
uniform float4 strokeColor2;
uniform float strokeWidth;
uniform float uAlpha;
uniform float uPhase;

float roundedRectSDF(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    float k = max(r * 0.42, 0.5);
    float2 sm = float2(0.0);
    for (int i = 0; i < 2; i++) {
        if (q[i] > k) sm[i] = q[i];
        else if (q[i] < -k) sm[i] = 0.0;
        else {
            float t = q[i] / k;
            sm[i] = k * (0.25 * t * t + 0.5 * t + 0.25);
        }
    }
    return min(max(q.x, q.y), 0.0) + length(sm) - r;
}

half4 main(float2 fragCoord) {
    float2 halfDim = size * 0.5;
    float2 local = fragCoord - halfDim;
    float r = min(cornerRadius, min(halfDim.x, halfDim.y));
    float dist = roundedRectSDF(local, halfDim, r);
    if (dist > 1.0) return half4(0.0);

    float2 uv = fragCoord / max(size, float2(1.0));
    float mid = clamp(linearMidOffset + sin(uPhase) * 0.14, 0.2, 0.8);
    half4 lin = uv.x < mid
        ? mix(half4(linearLeft), half4(linearMiddle), half(uv.x / mid))
        : mix(half4(linearMiddle), half4(linearRight), half((uv.x - mid) / (1.0 - mid)));

    float edgeFade = smoothstep(-max(strokeWidth * 3.8, 10.0), 0.0, dist) * smoothstep(0.6, -0.6, dist);
    half4 fillGlow = half4(lin.rgb * lin.a * half(edgeFade * 0.55), lin.a * half(edgeFade * 0.55));

    float sw = max(strokeWidth, 1.5);
    float ring = smoothstep(0.5, -0.5, dist) - smoothstep(-sw + 0.5, -sw - 0.5, dist);
    float shift = cos(uPhase * 0.9) * 0.25;
    float d1 = -(uv.x + shift) * 0.5 - uv.y + 0.72;
    float d2 = -(uv.x - shift) * 1.4 - uv.y + 1.55;
    float f1 = smoothstep(0.28, -0.28, d1) * ring;
    float f2 = smoothstep(0.30, -0.30, d2) * ring;

    half4 s1 = half4(strokeColor1.rgb * strokeColor1.a * f1, strokeColor1.a * f1);
    half4 s2 = half4(strokeColor2.rgb * strokeColor2.a * f2, strokeColor2.a * f2);
    half4 strokeCol = s2 + s1 * (1.0 - s2.a);

    half4 combined = strokeCol + fillGlow * (1.0 - strokeCol.a);
    return combined * half(clamp(uAlpha, 0.0, 1.0));
}
"""

    /**
     * OriginOS 7 G2 Liquid Glass Specular Inner Stroke Highlight (dual opposing specular arcs gliding along G2 border).
     */
    const val INNER_STROKE_HIGHLIGHT_AGSL = """
uniform float2 uResolution;
uniform float uRotateAngle;
uniform float uRadius;
uniform float uBorderWidth;
uniform float4 uTintA;
uniform float4 uTintB;
uniform float uAlpha;

float sdRoundedBoxG2(float2 p, float2 b, float r) {
    float2 q = abs(p);
    float2 rb = max(b - r, float2(0.0));
    float rectDist = min(max(q.x - rb.x, q.y - rb.y), 0.0);
    float2 corner = max(q - rb, 0.0);
    float cornerDist = pow(pow(corner.x, 3.0) + pow(corner.y, 3.0), 0.3333333) - r;
    return rectDist + cornerDist;
}

float arcAlpha(float deg, float arcL, float arcR) {
    float d = mod(deg, 360.0);
    if (d < 0.0) d += 360.0;
    if (d > 360.0 - arcL) return smoothstep(arcL, 0.0, 360.0 - d);
    if (d < arcR) return smoothstep(arcR, 0.0, d);
    return 0.0;
}

half4 main(float2 fragCoord) {
    float2 halfDim = uResolution * 0.5;
    float2 p = fragCoord - halfDim;
    float r = min(uRadius, min(halfDim.x, halfDim.y));
    float d = sdRoundedBoxG2(p, halfDim, r);
    if (d > 0.6 || d < -uBorderWidth - 1.0) return half4(0.0);

    float ring = smoothstep(0.6, -0.4, d) - smoothstep(-uBorderWidth + 0.5, -uBorderWidth - 0.6, d);
    float ang = degrees(atan(p.y, p.x)) + uRotateAngle;
    float a1 = arcAlpha(ang, 62.0, 62.0);
    float a2 = arcAlpha(ang + 180.0, 62.0, 62.0);

    float3 col = uTintA.rgb * a1 + uTintB.rgb * a2 + float3(1.0) * (0.28 * max(a1, a2));
    float a = clamp(max(a1, a2) * ring * uAlpha + 0.14 * ring * uAlpha, 0.0, 1.0);
    return half4(half3(col) * half(a), half(a));
}
"""

    /**
     * OriginOS 7 5-Hump Gaussian Wave Scan Light (adapted from res/raw/waves_scan_light_effect.agsl for MilkyWave).
     */
    const val WAVES_SCAN_LIGHT_AGSL = """
uniform float2 uSize;
uniform float uAlpha;
uniform float uBaseLevel;
uniform float4 uHumpX0;
uniform float uHumpX4;
uniform float4 uHumpH0;
uniform float uHumpH4;
uniform float uSigma;
uniform float4 uColorLeft;
uniform float4 uColorRight;

float computeCurve(float x) {
    float inv2s2 = 1.0 / max(2.0 * uSigma * uSigma, 1.0);
    float y = uBaseLevel;
    float d0 = x - uHumpX0.x; y -= uHumpH0.x * exp(-d0 * d0 * inv2s2);
    float d1 = x - uHumpX0.y; y -= uHumpH0.y * exp(-d1 * d1 * inv2s2);
    float d2 = x - uHumpX0.z; y -= uHumpH0.z * exp(-d2 * d2 * inv2s2);
    float d3 = x - uHumpX0.w; y -= uHumpH0.w * exp(-d3 * d3 * inv2s2);
    float d4 = x - uHumpX4;   y -= uHumpH4   * exp(-d4 * d4 * inv2s2);
    return y;
}

half4 main(float2 fragCoord) {
    float upGrad = max(uSize.y * 0.14, 4.0);
    float midGrad = max(uSize.y * 0.03, 1.5);
    float downGrad = max(uSize.y * 0.55, 8.0);
    float dis = fragCoord.y - computeCurve(fragCoord.x);
    float a = 0.0;
    if (dis < -upGrad - midGrad * 0.5 || dis > downGrad + midGrad * 0.5) {
        a = 0.0;
    } else if (dis <= -midGrad * 0.5) {
        a = 0.82 * (1.0 - abs(dis + midGrad * 0.5) / upGrad);
    } else if (dis >= midGrad * 0.5) {
        a = 0.82 * (1.0 - abs(dis - midGrad * 0.5) / downGrad);
    } else {
        a = 0.82 + 0.18 * (1.0 - abs(dis) / (midGrad * 0.5));
    }
    float t = clamp(fragCoord.x / max(uSize.x, 1.0), 0.0, 1.0);
    float3 rgb = mix(uColorLeft.rgb, uColorRight.rgb, t);
    float fa = smoothstep(0.0, 1.0, a) * clamp(uAlpha, 0.0, 1.0);
    return half4(half3(rgb) * half(fa), half(fa));
}
"""

    /**
     * OriginOS 7 Os7TouchLight Radial + Hollow Ring Ripple (exact port of res/raw/touch_light_radial_gradient.agsl).
     */
    const val TOUCH_LIGHT_RADIAL_AGSL = """
uniform float2 uCenter;
uniform float uRadius;
uniform float3 uColor;
uniform float uAlpha;
uniform float uGradientSplitRatio;
uniform float uGradientHoldAlphaRatio;
uniform float uGradientInnerCurve;
uniform float uRingActive;
uniform float uRingRadius;
uniform float uRingHollowRatio;
uniform float uRingInnerFeather;
uniform float uRingAlpha;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float dist = distance(fragCoord, uCenter);
    if (dist >= uRadius || uRadius <= 0.5) return half4(0.0);
    float t = dist / uRadius;
    float holdAlpha = uAlpha * uGradientHoldAlphaRatio;
    float splitRatio = clamp(uGradientSplitRatio, 0.0, 1.0);
    float a;
    if (splitRatio <= 0.0) {
        a = holdAlpha;
    } else if (t <= splitRatio) {
        float innerT = t / splitRatio;
        float easeOut = innerT * (2.0 - innerT);
        float smStep = innerT * innerT * (3.0 - 2.0 * innerT);
        float eased = mix(easeOut, smStep, clamp(uGradientInnerCurve, 0.0, 1.0));
        a = uAlpha + (holdAlpha - uAlpha) * eased;
    } else {
        float outerT = (t - splitRatio) / max(1.0 - splitRatio, 0.001);
        a = holdAlpha * (1.0 - smoothstep(0.0, 1.0, outerT));
    }
    if (uRingActive > 0.5 && uRingRadius > 0.001) {
        float ringNorm = dist / max(uRingRadius, 0.001);
        float ife = clamp(uRingInnerFeather, 0.001, 0.499);
        float punchMask = (1.0 - smoothstep(uRingHollowRatio - ife, uRingHollowRatio + ife, ringNorm)) * uRingAlpha;
        a = a * (1.0 - punchMask);
    }
    if (a > 0.0) {
        float2 warped = fragCoord + float2(sin(fragCoord.y * 0.10), cos(fragCoord.x * 0.10));
        float seed = uRadius * 0.013 + uCenter.x * 0.0071 + uCenter.y * 0.0113;
        float2 sampleCoord = warped + float2(fract(seed * 7.0), fract(seed * 11.0)) * 64.0;
        float dither = (hash12(sampleCoord) - hash12(sampleCoord + float2(7.0, 13.0))) * (5.0 / 255.0);
        a = clamp(a + dither, 0.0, 1.0);
    }
    return half4(half3(uColor) * half(a), half(a));
}
"""

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun createOrNull(source: String): RuntimeShader? {
        if (!isSupported()) return null
        return runCatching { RuntimeShader(source) }.getOrNull()
    }

    fun setColor4(shader: RuntimeShader, name: String, argb: Int, alphaScale: Float = 1f) {
        val r = Color.red(argb) / 255f
        val g = Color.green(argb) / 255f
        val b = Color.blue(argb) / 255f
        val a = (Color.alpha(argb) / 255f) * alphaScale
        shader.setFloatUniform(name, r, g, b, a)
    }

    fun setColor3(shader: RuntimeShader, name: String, argb: Int) {
        shader.setFloatUniform(
            name,
            Color.red(argb) / 255f,
            Color.green(argb) / 255f,
            Color.blue(argb) / 255f,
        )
    }
}
