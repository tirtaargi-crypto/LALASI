package com.danrey.lalasi.ui.component

import android.graphics.Paint
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/*
 * LiquidBubbleGlass (Android 13+): the nav bubble, drawn by ONE AGSL pass.
 *
 *  - body: fully transparent (the shader writes nothing inside the bubble except light and a faint shade),
 *  - lips: the part of the bubble that reaches out past the bar's top and bottom edge. Flat inner edge on the bar's edge,
 *    big round outer corners, inset from the bubble's sides (like the reference). The lip is "bar sdf > 0 AND inside the lip
 *    rounded rect", so at either end of the bar it automatically bends round the capsule: a C on the left, a reversed C on the right.
 *  - edge: rainbow dispersion (red/green/blue bands sit at slightly different depths = refraction split) + a slowly turning
 *    thin-film hue, brightest where the rim faces the light.
 *  - the tab icons are NOT touched (no lens on the icon row).
 *
 * Frame cost: one drawRect, one shader, zero texture reads, no saveLayer, no allocation per frame
 * (uniforms are quantised and only pushed when something moved). The bar's glass shader (NavGlassRefraction) still does the
 * real refraction of the picture inside the bar; this pass only adds what lies outside it.
 */

private const val BubbleAgsl = """
uniform float2 bC;
uniform float2 bH;
uniform float bR;
uniform float lipD;
uniform float inset;
uniform float2 endAmt;
uniform float hue;
uniform float alpha;
uniform float px;
uniform float light;

half3 spectrum(float h) {
    return half3(0.5 + 0.5 * cos(6.2831853 * (h + float3(0.0, 0.33333, 0.66667))));
}

float sdR(float2 p, float2 hs, float r) {
    float2 q = abs(p) - (hs - float2(r));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float bell(float x, float w) {
    float t = x / w;
    return exp(-t * t);
}

half4 main(float2 c) {
    float2 pb = c - bC;
    float db = sdR(pb, bH, bR);              // < 0 inside the bubble
    if (db > 1.0) return half4(0.0);
    float aaB = clamp(0.5 - db, 0.0, 1.0);

    // lip INSIDE the bubble (the bubble stays inside the bar): a flat strip along its top and bottom, depth lipD,
    // inset from the sides, round outer corners; at a bar end a band along the bubble's rim as well -> the C
    float iL = inset * (1.0 - endAmt.x);
    float iR = inset * (1.0 - endAmt.y);
    float2 lipC = float2(bC.x + (iL - iR) * 0.5, bC.y);
    float2 lipH = float2(bH.x - (iL + iR) * 0.5, bH.y);
    float dl = sdR(c - lipC, lipH, bR * 0.92);
    float deFlat = abs(pb.y) - (bH.y - lipD);          // > 0 inside the strip
    float sdFlat = max(dl, -deFlat);
    // at a bar end the lip grows into a full band along the bubble's rim on that side (thickness follows how close the
    // bubble is to the end, so it grows and fades smoothly), and the strip and the band are joined with a smooth
    // minimum: the inner corner is a round fillet and the lip tapers into rounded tips, as in the reference
    float mm = clamp(endAmt.x * smoothstep(-0.15 * bH.x, 0.55 * bH.x, -pb.x)
                   + endAmt.y * smoothstep(-0.15 * bH.x, 0.55 * bH.x, pb.x), 0.0, 1.0);
    float lipE = lipD * (1.0 + 0.18 * mm);
    float sdBand = max(db, -db - lipE * mm);
    float kk = lipD * 0.55;
    float hh = max(kk - abs(sdFlat - sdBand), 0.0) / kk;
    float dLip = min(sdFlat, sdBand) - hh * hh * kk * 0.25;
    float aaL = clamp(0.5 - dLip, 0.0, 1.0);
    float de = mix(deFlat, lipE + db, mm);

    float2 dir = normalize(pb + float2(0.0001));
    float lit = 0.5 + 0.5 * dot(dir, float2(-0.62, -0.78));

    float3 L = float3(0.0);   // light added (premultiplied)
    float D = 0.0;            // smoke (alpha only)

    // 1. thin outline on the whole bubble: crisp, quiet
    float edge = bell(db + 0.9 * px, 0.8 * px);
    float3 edgeCol = float3(1.0) * (0.30 + 0.35 * lit);
    L += edgeCol * edge * 0.55;

    // rainbow rim along the WHOLE outline (lip, ends, C): red / green / blue bands at three depths = refraction split,
    // plus a thin-film hue that turns round the bubble
    float dO = -db;
    float3 split = float3(bell(dO - 1.2 * px, 1.5 * px), bell(dO - 2.4 * px, 1.5 * px), bell(dO - 3.6 * px, 1.5 * px));
    half3 film = spectrum(atan(pb.y, pb.x) * 0.15915494 + hue);
    L += split * (0.50 + 0.40 * lit) + float3(film) * bell(dO - 2.6 * px, 3.2 * px) * (0.42 + 0.30 * lit);

    // 2. the lip
    if (aaL > 0.0) {
        float3 lL = float3(0.0);
        float lD = 0.0;
        float dOut = -db;                        // depth from the bubble's rim, px
        float s = clamp(dOut / max(lipD, 8.0 * px), 0.0, 1.0);

        // clear body: only a faint smoke deeper in, and a soft milky rise toward the outer rim (convex glass)
        lD += (0.05 * (1.0 - s) + 0.03) * (light > 0.5 ? 0.4 : 1.0);
        lL += float3(1.0) * (0.04 + 0.10 * s * s) * (0.6 + 0.4 * lit);

        // the lip's inner flat edge (on the bar): a fine bright line with its own tiny split
                float eR = bell(de - 0.6 * px, 0.7 * px);
        float eB = bell(de - 1.6 * px, 0.7 * px);
        lL += float3(eR * 0.55, (eR + eB) * 0.30, eB * 0.60) * (0.5 + 0.5 * lit);

        // dark thin line just outside the rim gives the edge its depth
        lD += bell(dOut - 0.2 * px, 0.7 * px) * 0.10;
        // (lip layers are scaled by their own coverage below)
        L += lL * aaL;
        D += lD * aaL;
    }

    float a = clamp(D + max(L.r, max(L.g, L.b)), 0.0, 1.0);
    float k = alpha * aaB;
    return half4(half3(min(L, float3(a))) * half(k), half(a * k));
}
"""

@RequiresApi(33)
internal class LiquidBubbleGlass {
    private val shader: Any = createAgslShader(BubbleAgsl)
    private val paint = Paint().also { it.shader = shader.asAgslPaintShader() }
    private val key = FloatArray(16)
    private val next = FloatArray(16)
    private var has = false

    private fun q(v: Float) = Math.round(v * 2f) / 2f
    private fun q64(v: Float) = Math.round(v * 64f) / 64f

    /**
     * Draw in the bar's own coordinates. [bl],[bt],[bw],[bh] the bubble's box, the bar is (0,0,[barW],[barH]).
     * [endL]/[endR] 0..1: how much the bubble sits on that end of the bar. [hue] 0..1 turn of the film, [alpha] 0..1.
     */
    fun draw(
        scope: DrawScope,
        bl: Float, bt: Float, bw: Float, bh: Float,
        barW: Float, barH: Float,
        endL: Float, endR: Float,
        hue: Float, alpha: Float, light: Boolean,
    ) {
        if (alpha <= 0.004f || bw <= 4f || bh <= 4f) return
        val px = scope.density
        val n = next
        n[0] = q(bl + bw / 2f); n[1] = q(bt + bh / 2f); n[2] = q(bw / 2f); n[3] = q(bh / 2f)
        // corner 31% of the height (the reference), growing to a full stadium at a bar end so it wraps the capsule
        val e = maxOf(endL, endR)
        n[4] = q(bh * (0.31f + 0.19f * e))
        n[5] = q(bh * 0.215f)
        n[8] = q(bw * 0.175f); n[6] = 0f; n[7] = 0f
        n[9] = q64(endL); n[10] = q64(endR)
        n[11] = Math.round(hue * 180f) / 180f
        n[12] = q64(alpha); n[13] = px; n[14] = if (light) 1f else 0f
        if (!(has && n.contentEquals(key))) {
            val s = shader
            s.setAgslUniform("bC", n[0], n[1])
            s.setAgslUniform("bH", n[2], n[3])
            s.setAgslUniform("bR", n[4])
            s.setAgslUniform("lipD", n[5])
            s.setAgslUniform("inset", n[8])
            s.setAgslUniform("endAmt", n[9], n[10])
            s.setAgslUniform("hue", n[11])
            s.setAgslUniform("alpha", n[12])
            s.setAgslUniform("px", n[13])
            s.setAgslUniform("light", n[14])
            n.copyInto(key)
            has = true
        }
        val pad = 3f * px
        scope.drawIntoCanvas { c ->
            c.nativeCanvas.drawRect(bl - pad, bt - pad, bl + bw + pad, bt + bh + pad, paint)
        }
    }
}
