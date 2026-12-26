/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
/*
   Copyright 2025 Kyant

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */

package com.music.bitchord.ui.components.backdrop.internal

import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val RoundedRectSDF = """
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

@Language("AGSL")
internal const val RoundedRectRefractionShaderString = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$RoundedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);
    
    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));
    
    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}"""

@Language("AGSL")
internal val RoundedRectRefractionWithDispersionShaderString = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;
uniform float magnification;

$RoundedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    float mag = max(magnification, 1.0);
    float2 centerOrigin = halfSize - offset;
    float2 magCoord = centerOrigin + centeredCoord / mag;
    
    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(magCoord);
    }
    sd = min(sd, 0.0);
    
    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));
    
    float2 refractedCoord = magCoord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;
    
    half4 color = half4(0.0);
    
    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;
    
    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;
    
    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;
    
    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;
    
    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;
    
    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;
    
    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;
    
    return color;
}"""

@Language("AGSL")
internal const val DefaultHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$RoundedRectSDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * intensity;
}"""

@Language("AGSL")
internal const val AmbientHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float angle;
uniform float falloff;

$RoundedRectSDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    float t = step(0.0, d);
    return half4(t, t, t, 1.0) * intensity;
}"""

@Language("AGSL")
internal const val LiquidGlassPillRefractionShaderString = """
uniform shader content;

uniform float2 resolution;
uniform float4 pillRect;
uniform float cornerRadius;
uniform float refractionStrength;
uniform float dispersion;
uniform float zoom;
uniform float bevelFraction;
uniform float dragProgress;
uniform float rimIntensity;
uniform float isDark;

$RoundedRectSDF

float meniscusProfile(float edgeT) {
    float circular = 1.0 - sqrt(max(0.0, 1.0 - edgeT * edgeT));
    float smoothT = edgeT * edgeT * (3.0 - 2.0 * edgeT);
    return mix(smoothT, circular, 0.65);
}

half4 samplePremulClamped(float2 uv, float2 maxCoord) {
    return content.eval(clamp(uv, float2(0.0), maxCoord));
}

half4 main(float2 coord) {
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
    float2 pillSize = max(pillRect.zw - pillRect.xy, float2(1.0));
    float2 halfSize = pillSize * 0.5;
    float2 center = (pillRect.xy + pillRect.zw) * 0.5;
    float2 p = coord - center;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));

    float sd = sdRoundedRect(p, halfSize, r);
    if (sd > 0.0) {
        return samplePremulClamped(coord, maxCoord);
    }

    float depth = -sd;
    float minDim = min(pillSize.x, pillSize.y);
    float bevelWidth = max(5.0, minDim * clamp(bevelFraction, 0.14, 0.40));
    float edgeT = clamp(1.0 - depth / bevelWidth, 0.0, 1.0);

    // Smooth outward surface normal along the rounded capsule perimeter.
    float gradR = min(r * 1.15, min(halfSize.x, halfSize.y));
    float2 n = gradSdRoundedRect(p, halfSize, gradR);
    float nLen = length(n);
    n = (nLen > 0.0001) ? (n / nLen) : float2(0.0, -1.0);

    // Subtle convex center lens magnification (~1.05x-1.10x).
    float2 normP = p / max(halfSize, float2(1.0));
    float radialSq = clamp(dot(normP, normP), 0.0, 1.0);
    float localZoom = mix(max(1.0, zoom), 1.0, radialSq * 0.22);
    float2 zoomedCoord = center + p / localZoom;

    // Strong curved Snell-like bevel displacement pulling edge content inward/outward
    // so icons, labels, and edges visibly bend as the pill border glides across them.
    float curve = meniscusProfile(edgeT);
    float disp = curve * refractionStrength * (1.0 + 0.35 * dragProgress);
    float2 refractedCoord = zoomedCoord - n * disp;

    // Chromatic dispersion strictly along the curved bevel rim (1-2.5 px).
    float caMask = pow(edgeT, 1.75);
    float caShift = dispersion * caMask * (1.0 + 0.25 * dragProgress);
    half4 baseSample = samplePremulClamped(refractedCoord, maxCoord);
    half4 col;
    if (caShift > 0.05) {
        half4 rSample = samplePremulClamped(refractedCoord - n * caShift, maxCoord);
        half4 bSample = samplePremulClamped(refractedCoord + n * caShift, maxCoord);
        half alpha = clamp((rSample.a + baseSample.a * 2.0 + bSample.a) * 0.25, 0.0, 1.0);
        half3 rgb = half3(rSample.r, baseSample.g, bSample.b);
        col = half4(min(rgb, half3(alpha)), alpha);
    } else {
        col = baseSample;
    }

    // Crisp top/bottom specular rim highlight + curved end catch.
    float rimBand = 1.0 - smoothstep(0.0, 3.2, depth);
    float topCatch = pow(max(0.0, -n.y), 1.35);
    float bottomCatch = pow(max(0.0, n.y), 1.65) * 0.68;
    float sideCatch = pow(abs(n.x), 2.4) * 0.38;
    float rimGlow = rimBand * (topCatch + bottomCatch + sideCatch) * rimIntensity;

    // Subtle inner bevel contrast ring to convey thick optical glass.
    float innerContrast = (1.0 - smoothstep(1.5, max(2.0, bevelWidth * 0.55), depth)) *
        smoothstep(0.0, 2.2, depth) * (0.04 + 0.03 * isDark) * rimIntensity;

    // Ultra-light top convex glass sheen (crystal clear interior).
    float sheen = (1.0 - smoothstep(-0.95, 0.25, n.y)) * (0.04 + 0.05 * (1.0 - isDark)) *
        (1.0 - 0.35 * dragProgress) * rimIntensity;

    float addWhite = rimGlow * (isDark > 0.5 ? 0.44 : 0.72) + sheen;
    half3 finalRgb = col.rgb * half(1.0 - innerContrast) + half3(half(addWhite) * col.a);
    finalRgb = clamp(finalRgb, half3(0.0), half3(col.a));
    return half4(finalRgb, col.a);
}"""

@Language("AGSL")
internal const val LiquidGlassEdgeRefractionShaderString = """
uniform shader content;

uniform float2 resolution;
uniform float4 pillRect;
uniform float cornerRadius;
uniform float refractionStrength;
uniform float dispersion;
uniform float bevelFraction;
uniform float rimIntensity;
uniform float isDark;

$RoundedRectSDF

half4 samplePremulClamped(float2 uv, float2 maxCoord) {
    return content.eval(clamp(uv, float2(0.0), maxCoord));
}

half4 main(float2 coord) {
    float2 maxCoord = max(resolution - float2(1.0), float2(1.0));
    float2 pillSize = max(pillRect.zw - pillRect.xy, float2(1.0));
    float2 halfSize = pillSize * 0.5;
    float2 center = (pillRect.xy + pillRect.zw) * 0.5;
    float2 p = coord - center;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));

    float sd = sdRoundedRect(p, halfSize, r);
    if (sd > 0.0) {
        return samplePremulClamped(coord, maxCoord);
    }

    float depth = -sd;
    float minDim = min(pillSize.x, pillSize.y);
    float bevelWidth = max(4.0, minDim * clamp(bevelFraction, 0.10, 0.32));
    if (depth >= bevelWidth) {
        return samplePremulClamped(coord, maxCoord);
    }

    float edgeT = clamp(1.0 - depth / bevelWidth, 0.0, 1.0);
    float curve = 1.0 - sqrt(max(0.0, 1.0 - edgeT * edgeT));
    float gradR = min(r * 1.15, min(halfSize.x, halfSize.y));
    float2 n = gradSdRoundedRect(p, halfSize, gradR);
    float nLen = length(n);
    n = (nLen > 0.0001) ? (n / nLen) : float2(0.0, -1.0);

    float disp = curve * refractionStrength;
    float2 refractedCoord = coord - n * disp;

    float caShift = dispersion * pow(edgeT, 1.85);
    half4 baseSample = samplePremulClamped(refractedCoord, maxCoord);
    half4 col;
    if (caShift > 0.05) {
        half4 rSample = samplePremulClamped(refractedCoord - n * caShift, maxCoord);
        half4 bSample = samplePremulClamped(refractedCoord + n * caShift, maxCoord);
        half alpha = clamp((rSample.a + baseSample.a * 2.0 + bSample.a) * 0.25, 0.0, 1.0);
        half3 rgb = half3(rSample.r, baseSample.g, bSample.b);
        col = half4(min(rgb, half3(alpha)), alpha);
    } else {
        col = baseSample;
    }

    float rimBand = 1.0 - smoothstep(0.0, 2.6, depth);
    float topCatch = pow(max(0.0, -n.y), 1.45);
    float bottomCatch = pow(max(0.0, n.y), 1.75) * 0.55;
    float rimGlow = rimBand * (topCatch + bottomCatch) * rimIntensity;
    half rimAdd = half(rimGlow * (isDark > 0.5 ? 0.28 : 0.48)) * col.a;
    half3 finalRgb = clamp(col.rgb + half3(rimAdd), half3(0.0), half3(col.a));
    return half4(finalRgb, col.a);
}"""
