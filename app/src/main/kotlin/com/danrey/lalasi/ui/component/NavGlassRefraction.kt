package com.danrey.lalasi.ui.component

import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.dp

/*
 * Liquid glass for the NAV BAR only (AGSL, Android 13+). The mini player has no refraction and no shader.
 *
 * ONE pass over the bar's glass layer does everything the reference video shows:
 *  - bevel: a band along the bar's rim where the picture is pulled in along the surface normal (strongest at the rim,
 *    falling off smoothly), so what is behind the bar smears and squeezes at its edge like a thick glass lip;
 *  - dispersion: red and blue are bent a little differently inside that band, so the lip splits into colour;
 *  - bezel shade: the lip is a touch darker than the middle (smoked glass);
 *  - rim light: a thin bright edge, brightest top-left with a softer bounce bottom-right (it replaces the stack of
 *    outline strokes the bar used to draw on top, so the bar draws less);
 *  - lens: the lit tab / the held bubble magnifies what is under it, more at its rim, with the same colour split and,
 *    while held, its own rim light.
 *
 * Cost: a pixel in the middle of the bar takes one texture read. Only the lip and the lens take three.
 * Below Android 13 nothing of this exists and the bar looks as before.
 */

/** how far the lip reaches in from the bar's edge, and how hard it pulls the picture at the rim (dp) */
// kept in proportion to the bar's 68dp height (20 / 16 at 84dp), and in line with the mini player's 64dp pill below
internal val NavGlassBevel = 16.dp
internal val NavGlassPull = 13.dp

/** the bright edge's width (dp) */
internal val NavGlassRimWidth = 2.dp

/** red/blue split at the rim, as a share of the pull */
internal const val NavGlassDispersion = 0.28f

/** the bar's backdrop blur: lighter than the mini player's, so the lip has a picture to bend (was 14) */
internal const val NavGlassBlurRadius = 7f

/** how dark the bezel is under the shader (smoked glass): dark theme / light theme */
internal const val NavGlassBezelDark = 0.30f
internal const val NavGlassBezelLight = 0.07f

/** the mini player's glass: the same lip, a little lower (its height is 64dp). It bends only the glass behind the pill, never the cover or the text. */
internal val PillGlassBevel = 18.dp
internal val PillGlassPull = 13.dp

/** strength of the lit tab's lens at rest (1 is a held bubble) */
internal const val NavGlassLensRest = 0.55f

private const val NavGlassAgsl = """
uniform shader content;
uniform float2 boxSize;
uniform float boxR;
uniform float bevel;
uniform float pull;
uniform float rimW;
uniform float rimA;
uniform float disp;
uniform float bezelDark;
uniform float2 lensC;
uniform float2 lensH;
uniform float lensR;
uniform float lensK;
uniform float press;

float sdRound(float2 p, float2 hs, float r) {
    float2 q = abs(p) - (hs - float2(r));
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

// the outward normal of a rounded box at p (inside it): the same rule for the bar and for the bubble
float2 sdNormal(float2 p, float2 hs, float r) {
    float2 q = abs(p) - (hs - float2(r));
    float2 n = float2(0.0, 1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        n = normalize(q);
    } else if (q.x > q.y) {
        n = float2(1.0, 0.0);
    }
    return n * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

half4 main(float2 c) {
    float2 hs = boxSize * 0.5;
    float2 p = c - hs;
    float bd = sdRound(p, hs, boxR);

    float2 off = float2(0.0);
    float ca = 0.0;
    float shade = 0.0;
    float rim = 0.0;
    float spec = 0.0;

    // 1. the glass lip of the bar: pulled inward along the normal, hardest at the rim
    if (bd < 0.0 && bd > -bevel) {
        float u = 1.0 + bd / bevel;
        float prof = u * u * (1.0 + 0.8 * u) * 0.5556;
        float2 g = sdNormal(p, hs, boxR);
        off = -g * (pull * prof);
        ca = disp * prof;
        shade = prof;
        if (rimA > 0.0) {
            rim = clamp(1.0 + bd / rimW, 0.0, 1.0);
            float l = dot(g, float2(-0.62, -0.78));
            float lp0 = max(l, 0.0);
            float lm0 = max(-l, 0.0);
            spec = lp0 * lp0 + 0.55 * lm0 * lm0;
        }
    }

    // 2. the bubble (lit tab / held): it magnifies, and it has a glass lip of its own along its top, bottom and ends,
    //    the same lip the bar has, so a bubble at the end of the bar bends the picture like the bar's own end does
    float lrim = 0.0;
    float lshade = 0.0;
    float lspec = 0.0;
    if (lensK > 0.0) {
        float2 lp = c - lensC;
        if (abs(lp.x) < lensH.x && abs(lp.y) < lensH.y) {
            float ld = sdRound(lp, lensH, lensR);
            if (ld < 0.0) {
                float depth = clamp(-ld / lensR, 0.0, 1.0);
                float t = 1.0 - depth;
                float lr = t * t * (0.8 + 0.2 * t);
                float m = lensK * (0.14 + 0.34 * lr);
                float soft = clamp(-ld / 1.5, 0.0, 1.0);
                off = off - lp * (m * soft);
                ca = ca + 0.09 * lr * lensK * soft;

                float2 gn = sdNormal(lp, lensH, lensR);
                float lb = lensH.y * 0.62;
                float lipK = 0.7 + 0.3 * press;
                if (ld > -lb) {
                    float lu = 1.0 + ld / lb;
                    float lprof = lu * lu * (1.0 + 0.8 * lu) * 0.5556;
                    off = off - gn * (lensH.y * 0.34 * lipK * lprof * soft);
                    ca = ca + disp * lipK * lprof * soft;
                    lshade = lprof;
                }
                float ll = dot(gn, float2(-0.62, -0.78));
                float llp = max(ll, 0.0);
                float llm = max(-ll, 0.0);
                lspec = llp * llp + 0.55 * llm * llm;
                lrim = clamp(1.0 + ld / rimW, 0.0, 1.0) * (0.45 + 0.55 * press);
            }
        }
    }

    half4 col;
    if (dot(off, off) == 0.0) {
        col = content.eval(c);
    } else {
        half4 cr = content.eval(c + off * (1.0 + ca));
        half4 cg = content.eval(c + off);
        half4 cb = content.eval(c + off * (1.0 - ca));
        col = half4(cr.r, cg.g, cb.b, max(cr.a, max(cg.a, cb.a)));
    }

    // 3. smoked bezel and the lights on the rims
    float add = 0.0;
    if (rimA > 0.0 && shade > 0.0) {
        // a soft inner glow over the whole lip, and the thin bright edge on top of it
        add = shade * (0.03 + 0.12 * spec) * rimA + rim * rim * (0.26 + 1.0 * spec) * rimA;
    }
    if (lrim > 0.0) {
        add = add + lshade * (0.02 + 0.09 * lspec) + lrim * lrim * (0.22 + 0.60 * lspec);
    }
    col.rgb = col.rgb * half(1.0 - bezelDark * (shade + 0.5 * lshade)) + half3(half(add)) * col.a;
    col.rgb = min(col.rgb, half3(col.a));
    return col;
}
"""

/**
 * The nav bar's refraction effect, rebuilt only when one of its numbers changes: a still bar asks for the same
 * effect every time and gets the same object back (no allocation, no redraw). One instance per bar.
 * The shader travels as `Any` (see AgslShader.kt), so this class can be loaded before Android 13 without harm.
 */
@RequiresApi(33)
internal class NavGlassRefraction {
    private val shader: Any = createAgslShader(NavGlassAgsl)
    private val key = FloatArray(NAV_GLASS_KEY)
    private val next = FloatArray(NAV_GLASS_KEY)
    private var has = false
    private var cached: androidx.compose.ui.graphics.RenderEffect? = null

    /**
     * @param w,h the bar's size in px; the glass is a stadium of corner [radius] at the layer's origin
     * @param rimA 0 turns the rim light off (the iOS look keeps its plain hairline)
     * @param lensL,lensT,lensR,lensB the lit tab / held bubble; with [lensK] 0 the lens is off
     * @param press 0..1 how held the bubble is (only the held bubble gets a rim light)
     */
    fun effect(
        w: Float, h: Float, radius: Float, bevel: Float, pull: Float,
        rimW: Float, rimA: Float, disp: Float, bezelDark: Float,
        lensL: Float, lensT: Float, lensR: Float, lensB: Float, lensK: Float, press: Float,
    ): androidx.compose.ui.graphics.RenderEffect {
        val n = next
        n[0] = w; n[1] = h; n[2] = radius; n[3] = bevel; n[4] = pull
        n[5] = rimW; n[6] = rimA; n[7] = disp; n[8] = bezelDark
        n[9] = lensL; n[10] = lensT; n[11] = lensR; n[12] = lensB; n[13] = lensK; n[14] = press
        val hit = cached
        if (has && hit != null && n.contentEquals(key)) return hit

        val s = shader
        s.setAgslUniform("boxSize", w, h)
        s.setAgslUniform("boxR", radius)
        s.setAgslUniform("bevel", bevel.coerceAtLeast(1f))
        s.setAgslUniform("pull", pull)
        s.setAgslUniform("rimW", rimW.coerceAtLeast(0.5f))
        s.setAgslUniform("rimA", rimA)
        s.setAgslUniform("disp", disp)
        s.setAgslUniform("bezelDark", bezelDark)
        s.setAgslUniform("lensC", (lensL + lensR) * 0.5f, (lensT + lensB) * 0.5f)
        s.setAgslUniform("lensH", ((lensR - lensL) * 0.5f).coerceAtLeast(1f), ((lensB - lensT) * 0.5f).coerceAtLeast(1f))
        s.setAgslUniform("lensR", ((lensB - lensT) * 0.5f).coerceAtLeast(1f))
        s.setAgslUniform("lensK", lensK)
        s.setAgslUniform("press", press)
        val made = agslRenderEffect(s, "content").asComposeRenderEffect()
        n.copyInto(key)
        has = true
        cached = made
        return made
    }
}

private const val NAV_GLASS_KEY = 15
