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
uniform float hueShift;
uniform float rainbow;
uniform float frostA;
uniform float frostTone;
uniform float lite;

// a smooth spectrum: 0..1 round the colour wheel (red, yellow, green, cyan, blue, magenta and back)
half3 spectrum(float h) {
    return half3(0.5 + 0.5 * cos(6.2831853 * (h + float3(0.0, 0.33333, 0.66667))));
}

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
    // under the held bubble the bar's own rim grows into a deeper, stronger lip (the lip of the reference): it reaches further
    // in, pulls the picture harder and splits it more, fading out smoothly to either side of the bubble
    float nearK = 0.0;
    if (lensK > 0.0) {
        nearK = (1.0 - smoothstep(lensH.x * 0.55, lensH.x * 1.3, abs(c.x - lensC.x))) * press;
    }
    float bevelE = bevel * (1.0 + 0.60 * nearK);
    float pullE = pull * (1.0 + 1.00 * nearK);
    if (bd < 0.0 && bd > -bevelE) {
        float u = 1.0 + bd / bevelE;
        float prof = u * u * (1.0 + 0.8 * u) * 0.5556;
        float2 g = sdNormal(p, hs, boxR);
        off = -g * (pullE * prof);
        ca = disp * prof * (1.0 + 0.9 * nearK);
        shade = prof;
        if (rimA > 0.0) {
            rim = clamp(1.0 + bd / rimW, 0.0, 1.0);
            float l = dot(g, float2(-0.62, -0.78));
            float lp0 = max(l, 0.0);
            float lm0 = max(-l, 0.0);
            spec = (lp0 * lp0 + 0.55 * lm0 * lm0) * (1.0 + 0.9 * nearK);
        }
    }

    // 2. the bubble (lit tab / held): it magnifies, and it has a glass lip of its own along its top, bottom and ends,
    //    the same lip the bar has, so a bubble at the end of the bar bends the picture like the bar's own end does
    float lrim = 0.0;
    float lshade = 0.0;
    float lspec = 0.0;
    float rbw = 0.0;   // how much rainbow the bubble's lip throws here (0 outside the lip)
    float rbh = 0.0;   // where on the colour wheel this bit of the lip sits
    float lcv = 1.0;   // the lip's curvature: +1 convex (hugs the capsule's end), -1 concave dish (middle of the bar)
    float2 lgl = float2(0.0, -1.0);   // the lip's surface normal here
    float lfres = 0.0; // 0 at the lip's inner edge .. 1 at its rim (grazing light, Fresnel)
    float lreach = 0.0;
    float frost = 0.0;   // how much milky body the bubble has here (0 outside it)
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
                // 4.0.0: a milky body, a little brighter toward the top, so the bubble is solid glass and not a clear window
                frost = soft * (1.0 - 0.22 * (lp.y / lensH.y * 0.5 + 0.5));
                off = off - lp * (m * soft);
                ca = ca + 0.09 * lr * lensK * soft;

                float2 gn = sdNormal(lp, lensH, lensR);
                // WHERE the bubble sits along the bar shapes its lip, and the shape is continuous in that position, so a
                // moving bubble morphs its lip instead of switching: 0 in the middle of the bar .. 1 at either end
                float dEnd = abs(lensC.x - hs.x) / max(1.0, hs.x - lensH.x);
                float e = smoothstep(0.35, 0.95, dEnd);
                float cv = e * 2.0 - 1.0;          // -1 concave dish (middle) .. 0 flat .. +1 convex, hugging the capsule (end)
                float wall = lensC.x < hs.x ? -1.0 : 1.0;
                float lb = lensH.y * (0.50 + 0.16 * e);     // thickness: a little thicker where it wraps the end
                float lipK = 0.7 + 0.3 * press;
                // which bits of the rim are lip: the top and the bottom, and at an end also the side facing the wall
                float side = max(gn.x * wall, 0.0);
                float vw = max(smoothstep(0.28, 0.85, abs(gn.y)), e * smoothstep(0.2, 0.85, side));
                lcv = cv;
                lgl = gn;
                if (ld > -lb) {
                    float lu = 1.0 + ld / lb;
                    float lprof = lu * lu * (1.0 + 0.8 * lu) * 0.5556 * vw;
                    // at an end the lip's normal turns toward the bar's own outward normal: it follows the capsule
                    float2 gB = sdNormal(c - hs, hs, boxR);
                    float2 gl = normalize(mix(gn, gB, 0.55 * e));
                    // depth of the bend: deeper where the lip is strongly curved, either way
                    float depthL = lensH.y * (0.26 + 0.16 * abs(cv)) * lipK;
                    // convex: the picture is pulled in along the normal; concave: it is pushed out; flat (in between):
                    // it only shears sideways, so the lip never vanishes while it turns inside out
                    float2 tg = float2(-gl.y, gl.x);
                    float shear = gn.x < 0.0 ? -1.0 : 1.0;
                    off = off - gl * (depthL * cv * lprof * soft) + tg * (depthL * 0.30 * (1.0 - abs(cv)) * lprof * soft * shear);
                    ca = ca + disp * lipK * lprof * soft * (0.6 + 0.4 * abs(cv));
                    lshade = lprof;
                    lgl = gl;
                    lfres = lu * lu * lu;
                    lreach = lensH.y * 0.55;
                    // the rainbow lip: weight follows the same profile, so it is thickest at the very rim and gone
                    // before the clear middle; the hue follows the rim's direction, so it runs round the bubble
                    rbw = lprof * soft * rainbow;
                    rbh = atan(gn.y, gn.x) * 0.15915494 + hueShift;
                }
                // the light comes from the top left; a concave dish catches it on the far wall, so the lit side flips
                float ll = dot(lgl, float2(-0.62, -0.78)) * clamp(lcv * 2.0, -1.0, 1.0);
                float llp = max(ll, 0.0);
                float llm = max(-ll, 0.0);
                lspec = llp * llp + 0.55 * llm * llm + 0.10 * (1.0 - abs(lcv));
                // a soft specular falloff at the rim, not a drawn line: wide, and only where the surface faces the light
                lrim = clamp(1.0 + ld / (rimW * 2.4), 0.0, 1.0) * max(vw, 0.25) * (0.35 + 0.65 * press);
            }
        }
    }

    half4 col;
    if (rbw > 0.002 && lite < 0.5) {
        // real dispersion: the picture under the lip is sampled at four 'wavelengths' that are each bent by a
        // different amount along the pull, then added back with the weight of their colour, so a bright edge behind
        // the glass smears into a full rainbow (blue bent most, red least) instead of a thin red / blue fringe
        half3 acc = half3(0.0);
        half3 wsum = half3(0.0);
        half amax = 0.0;
        float spread = (0.22 + 0.85 * rbw) * (disp * 3.0);
        for (int i = 0; i < 4; i++) {
            float t = float(i) / 3.0;
            half3 w = half3(
                max(1.0 - abs(t - 0.85) * 2.6, 0.0),
                max(1.0 - abs(t - 0.50) * 2.6, 0.0),
                max(1.0 - abs(t - 0.15) * 2.6, 0.0)
            );
            half4 sm = content.eval(c + off * (1.0 + spread * (t - 0.5)));
            acc += sm.rgb * w;
            wsum += w;
            amax = max(amax, sm.a);
        }
        col = half4(acc / max(wsum, half3(0.001)), amax);
    } else if (dot(off, off) == 0.0) {
        col = content.eval(c);
    } else {
        half4 cr = content.eval(c + off * (1.0 + ca));
        half4 cg = content.eval(c + off);
        half4 cb = content.eval(c + off * (1.0 - ca));
        col = half4(cr.r, cg.g, cb.b, max(cr.a, max(cg.a, cb.a)));
    }

    // the milky body of the bubble (under the icons: the row above is a layer of its own)
    if (frost > 0.0 && frostA > 0.0) {
        col.rgb = mix(col.rgb, half3(half(frostTone)) * col.a, half(clamp(frostA * frost, 0.0, 0.85)));
    }

    // 3. smoked bezel and the lights on the rims
    float add = 0.0;
    if (rimA > 0.0 && shade > 0.0) {
        // a soft inner glow over the whole lip, and the thin bright edge on top of it
        add = shade * (0.03 + 0.12 * spec) * rimA + rim * rim * (0.26 + 1.0 * spec) * rimA;
    }
    float lshadeK = lshade * 0.32 * (0.5 + 0.18 * (1.0 - lcv));   // a dish is deeper, so it is darker inside
    col.rgb = col.rgb * half(1.0 - bezelDark * (shade + lshadeK)) + half3(half(add)) * col.a;
    if (lrim > 0.0 || lshade > 0.0) {
        // the lights on the bubble's lip take their colour and strength from what is behind the glass: a bright
        // picture gets a gentler glint, a dark one a stronger glint, and the light is tinted by the picture itself
        half ca2 = max(col.a, half(0.01));
        half3 env = col.rgb / ca2;
        float lum = dot(env, half3(0.299, 0.587, 0.114));
        float gain = 1.0 - 0.45 * lum;
        half3 sp = mix(half3(1.0), clamp(env * half(1.8), half3(0.55), half3(1.0)), half(0.35));
        float glint = (lshade * (0.03 + 0.14 * lspec) + lrim * lrim * (0.04 + 0.85 * lspec)) * gain;
        col.rgb = col.rgb + sp * half(glint) * col.a;
        // reflection of the surroundings: the lip mirrors the picture next to it (convex) or across the dish (concave),
        // strongest at the rim (Fresnel), so it changes with whatever the bar is over
        if (lshade > 0.0 && lreach > 0.0 && lite < 0.5) {
            float dir = clamp(lcv * 2.0, -1.0, 1.0);
            half4 refl = content.eval(c + lgl * (lreach * dir));
            col.rgb = col.rgb + refl.rgb * half(abs(dir) * lfres * lshade * 0.30 * gain) * col.a;
        }
    }
    if (rbw > 0.002) {
        // thin-film colour laid over the lip: a soft rainbow wash across the lip and a brighter, finer line of it on
        // the very edge, bright where the rim faces the light
        half3 film = spectrum(rbh);
        float edge = lrim * lrim;
        float wash = rbw * rbw * (0.30 + 0.25 * lspec);
        float line = edge * (0.38 + 0.45 * lspec) * rainbow;
        col.rgb = col.rgb * half(1.0 - 0.35 * wash) + film * half(wash + line) * col.a;
    }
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
     * @param hue 0..1 turn of the rainbow round the bubble's lip; [rainbow] 0..1 how strong that lip is
     */
    fun effect(
        w: Float, h: Float, radius: Float, bevel: Float, pull: Float,
        rimW: Float, rimA: Float, disp: Float, bezelDark: Float,
        lensL: Float, lensT: Float, lensR: Float, lensB: Float, lensK: Float, press: Float,
        hue: Float = 0f, rainbow: Float = 1f,
        frost: Float = 0f, frostTone: Float = 1f, lite: Boolean = false,
    ): androidx.compose.ui.graphics.RenderEffect {
        val n = next
        // 4.0.0: the numbers are rounded to steps nobody can see, so the object is rebuilt only when something really moved
        // (a held bubble that is not travelling keeps its effect; the slowly turning rainbow rebuilds it a few times a second)
        n[0] = w; n[1] = h; n[2] = radius; n[3] = bevel; n[4] = pull
        n[5] = rimW; n[6] = rimA; n[7] = disp; n[8] = bezelDark
        n[9] = q2(lensL); n[10] = q2(lensT); n[11] = q2(lensR); n[12] = q2(lensB); n[13] = q64(lensK); n[14] = q64(press)
        n[15] = Math.round(hue * 180f) / 180f; n[16] = q64(rainbow)
        n[17] = q64(frost); n[18] = frostTone; n[19] = if (lite) 1f else 0f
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
        s.setAgslUniform("lensC", (n[9] + n[11]) * 0.5f, (n[10] + n[12]) * 0.5f)
        s.setAgslUniform("lensH", ((n[11] - n[9]) * 0.5f).coerceAtLeast(1f), ((n[12] - n[10]) * 0.5f).coerceAtLeast(1f))
        s.setAgslUniform("lensR", minOf((n[12] - n[10]) * 0.5f, (n[11] - n[9]) * 0.5f).coerceAtLeast(1f))
        s.setAgslUniform("lensK", n[13])
        s.setAgslUniform("press", n[14])
        s.setAgslUniform("hueShift", n[15])
        s.setAgslUniform("rainbow", n[16])
        s.setAgslUniform("frostA", n[17])
        s.setAgslUniform("frostTone", n[18])
        s.setAgslUniform("lite", n[19])
        val made = agslRenderEffect(s, "content").asComposeRenderEffect()
        n.copyInto(key)
        has = true
        cached = made
        return made
    }
}

private const val NAV_GLASS_KEY = 20

private fun q2(v: Float): Float = Math.round(v * 2f) / 2f
private fun q64(v: Float): Float = Math.round(v * 64f) / 64f

/**
 * 4.0.0: true on phones that start in the lighter glass pass (low-RAM devices). Every other phone starts in the full pass and
 * drops to the light one by itself only if it cannot keep the frame rate while the bubble is dragged. The shader stays either way.
 */
internal fun navGlassStartsLite(context: android.content.Context): Boolean {
    val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager ?: return false
    return am.isLowRamDevice || am.memoryClass <= 128
}
