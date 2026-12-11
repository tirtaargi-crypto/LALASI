package com.danrey.lalasi.ui.screens.playlist.poster

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

const val BG = "__bg"

enum class StudioTab(val label: String) { BACKGROUND("Foto"), MUSIC("Musik"), OBJECTS("Objek"), STICKERS("Stiker"), TEXT("Teks"), LAYERS("Lapisan") }

/** Editing state with snapshot-based undo/redo. Slider drags and gestures are grouped into one undo step (live + endTx). */
@Stable
class StudioState {
    var doc by mutableStateOf(PosterDoc())
    var selected by mutableStateOf<String?>(null)
    var tab by mutableStateOf(StudioTab.BACKGROUND)
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf<String?>(null)
    var undoCount by mutableIntStateOf(0)
    var redoCount by mutableIntStateOf(0)
    var inspecting by mutableStateOf(false)
    /** a slider is being dragged: the preview is drawn smaller until the finger lifts, so it keeps up */
    var dragging by mutableStateOf(false)

    /** Document as it looks *during* a finger gesture. Only the renderer and the selection overlay read it, so moving things never recomposes the panels. Folded into [doc] by [endTx]. */
    var preview by mutableStateOf<PosterDoc?>(null)
    val view: PosterDoc get() = preview ?: doc

    private val undoStack = ArrayList<PosterDoc>()
    private val redoStack = ArrayList<PosterDoc>()
    private var open = false

    private fun push() {
        undoStack.add(doc); if (undoStack.size > 80) undoStack.removeAt(0)
        redoStack.clear(); undoCount = undoStack.size; redoCount = 0
    }

    /** continuous edit (slider / drag): first call opens one undo step */
    fun live(f: (PosterDoc) -> PosterDoc) { if (!open) { push(); open = true }; doc = f(doc) }
    /** same as [live] but for drags / pinches: edits a cheap preview copy, committed to the real document when the finger lifts */
    fun gLive(f: (PosterDoc) -> PosterDoc) { if (!open) { push(); open = true }; preview = f(preview ?: doc) }
    fun gEdit(id: String, f: (Layer) -> Layer) = gLive { it.update(id, f) }
    /** background work (auto subject cut-out) lands here: applied to the live document, any gesture preview and the undo history, without becoming an undo step of its own */
    fun patch(f: (PosterDoc) -> PosterDoc) {
        doc = f(doc).syncDepthMarker(); preview = preview?.let { f(it).syncDepthMarker() }
        for (i in undoStack.indices) undoStack[i] = f(undoStack[i]).syncDepthMarker()
        for (i in redoStack.indices) redoStack[i] = f(redoStack[i]).syncDepthMarker()
    }
    fun endTx() { open = false; dragging = false; preview?.let { doc = it; preview = null } }
    fun commit(f: (PosterDoc) -> PosterDoc) { open = false; dragging = false; preview = null; push(); doc = f(doc).syncDepthMarker() }
    fun reset(newDoc: PosterDoc) { open = false; dragging = false; preview = null; undoStack.clear(); redoStack.clear(); undoCount = 0; redoCount = 0; doc = newDoc.syncDepthMarker(); selected = null; inspecting = false }

    fun undo() {
        open = false; dragging = false; preview = null
        if (undoStack.isEmpty()) return
        redoStack.add(doc); doc = undoStack.removeAt(undoStack.lastIndex)
        undoCount = undoStack.size; redoCount = redoStack.size; fixSelection()
    }

    fun redo() {
        open = false; dragging = false; preview = null
        if (redoStack.isEmpty()) return
        undoStack.add(doc); doc = redoStack.removeAt(redoStack.lastIndex)
        undoCount = undoStack.size; redoCount = redoStack.size; fixSelection()
    }

    private fun fixSelection() { val s = selected; if (s != null && s != BG && doc.layer(s) == null) { selected = null; inspecting = false } }

    fun select(id: String?) { selected = id; inspecting = id != null && id != BG }
    val layer: Layer? get() = doc.layer(selected)

    /** apply to the selected layer as one continuous edit */
    fun edit(id: String, f: (Layer) -> Layer) = live { it.update(id, f) }
    fun set(id: String, f: (Layer) -> Layer) = commit { it.update(id, f) }

    fun addLayer(pair: Pair<PosterDoc, Layer>) { commit { pair.first }; select(pair.second.id) }
}

/** which side of the poster a player stands on: -1 left, 1 right, 0 in the middle */
fun playerSide(x: Float): Int = when { x < .44f -> -1; x > .56f -> 1; else -> 0 }

/** tiltX, tiltY, rotation of the automatic pose: the same values as the "Miring kiri" / "Miring kanan" chips, so a side's pose is one the user can also pick by hand */
private fun autoTilt(side: Int, y: Float): FloatArray {
    // fitted against the reference poster (corner measurements of all four cards): the two upper cards are seen from below (top nearer: tiltX -10, tiltY 9,
    // top edge level), the two lower cards are almost frontal but leaning (tiltX +2, tiltY 5) and rotated 6 degrees so their top edge climbs towards the middle
    // of the poster. In between, the pose blends with the card's height.
    val f = ((y - .28f) / (.74f - .28f)).coerceIn(0f, 1f)
    fun lerp(a: Float, b: Float) = a + (b - a) * f
    val tx = lerp(-10f, 2f); val ty = lerp(9f, 5f); val rot = lerp(4f, -6f)
    return when (side) { -1 -> floatArrayOf(tx, ty, -rot); 1 -> floatArrayOf(tx, -ty, rot); else -> floatArrayOf(-10f, 0f, 0f) }
}

/** the glint sits on the card's top corner on the player's own side */
private fun autoGlint(side: Int): Float = if (side < 0) GLINT_TOP_LEFT else GLINT_TOP_RIGHT

/**
 * A player's starting pose from where it stands: turned toward the middle of the poster (left side = "Miring kiri", right side = "Miring kanan"),
 * floating ("Melayang", unless the user already chose another depth), with the glint on its top corner of that side.
 * The floating shadow falls toward the middle too (see the renderer), so a card on the left floats to the right.
 */
fun autoPlayerPose(l: Layer, keepRotation: Boolean = false): Layer {
    val side = playerSide(l.x); val t = autoTilt(side, l.y)
    val posed = l.copy(tiltX = t[0], tiltY = t[1], rotation = if (keepRotation) l.rotation else t[2], glintPos = autoGlint(side))
    return if (posed.depthStyle == 0) applyDepthStyle(posed, 1) else posed
}

/**
 * A player dragged anywhere on the poster keeps the automatic pose of the place it stands: turned toward the middle, leaning like the default left /
 * right card, the glint on its own corner. It follows continuously (a side change AND a change of height, the pose blends with the card's height), as
 * long as its pose is still the automatic one of where it was. A pose the user set by hand (chips or sliders) is left alone, and a rotation the
 * user is doing right now (pinch) is kept.
 */
fun followPlayerSide(old: Layer, moved: Layer): Layer {
    if (moved.type != LayerType.PLAYER) return moved
    fun near(p: Float, q: Float, tol: Float = .6f) = kotlin.math.abs(p - q) < tol
    val a = playerSide(old.x); val b = playerSide(moved.x)
    if (a == b && near(old.y, moved.y, .0005f)) return moved
    val ta = autoTilt(a, old.y); val tb = autoTilt(b, moved.y)
    if (!near(old.tiltX, ta[0]) || !near(old.tiltY, ta[1])) return moved
    val userRotating = !near(moved.rotation, old.rotation, .001f)
    return moved.copy(
        tiltX = tb[0], tiltY = tb[1],
        rotation = if (!userRotating && near(old.rotation, ta[2])) tb[2] else moved.rotation,
        glintPos = if (old.glintPos < 0f || near(old.glintPos, autoGlint(a), .01f)) autoGlint(b) else moved.glintPos,
    )
}

fun quickDepth(l: Layer, outline: Boolean = true): Layer = l.copy(
    depthStyle = 2, depthIntensity = .6f, shadowOn = true, shadowMode = 1, shadowOpacity = .5f, shadowBlur = .3f, shadowDist = .1f,
    shadowAngle = 90f, shadowSpread = 0f, edgeSoftness = .15f, elevation = .5f, highlight = .25f,
    outlineOn = outline, outlineWidth = .012f, outlineColor = android.graphics.Color.WHITE,
)

fun applyDepthStyle(l: Layer, style: Int): Layer = when (style) {
    0 -> l.copy(depthStyle = 0)
    1 -> l.copy(depthStyle = 1, shadowOn = true, shadowMode = 3, shadowBlur = .35f, shadowDist = .12f, shadowOpacity = .45f, outlineOn = false)
    2 -> quickDepth(l, false)
    3 -> l.copy(depthStyle = 3, shadowOn = true, shadowMode = 0, shadowColor = 0xFF1E1B3A.toInt(), shadowAngle = 45f, shadowOpacity = .55f, shadowBlur = .2f, shadowDist = .06f, outlineOn = false)
    4 -> l.copy(depthStyle = 4, shadowOn = true, shadowMode = 0, shadowBlur = .25f, shadowDist = .08f, shadowOpacity = .45f, outlineOn = true, outlineColor = android.graphics.Color.WHITE, outlineWidth = .02f)
    5 -> l.copy(depthStyle = 5, shadowOn = true, shadowMode = 0, shadowBlur = .3f, shadowDist = .08f, shadowOpacity = .5f, outlineOn = false)
    6 -> l.copy(depthStyle = 6, shadowOn = true, shadowMode = 0, shadowBlur = .05f, shadowDist = .06f, shadowOpacity = .5f, outlineOn = true, outlineColor = 0xFFF8F4EA.toInt(), outlineWidth = .035f)
    else -> l.copy(depthStyle = 7, shadowOn = true, shadowMode = 2, shadowBlur = 0f, shadowDist = .08f, shadowOpacity = 1f, shadowColor = android.graphics.Color.BLACK, outlineOn = true, outlineWidth = .03f)
}

/** reset transform + look of one object back to the defaults of its type */
fun resetLayer(l: Layer): Layer {
    val base = Layer(id = l.id, type = l.type, name = l.name, kind = l.kind, uri = l.srcUri ?: l.uri, srcUri = l.srcUri, text = l.text, songId = l.songId, color = l.color, color2 = l.color2, font = l.font)
    return base.copy(
        size = when (l.type) { LayerType.PLAYER -> .3f; LayerType.CHARACTER -> .55f; LayerType.IMAGE -> .4f; LayerType.TEXT -> l.size; LayerType.STICKER -> .28f; else -> 1f.coerceAtMost(effectDef(l.kind)?.size ?: 1f) },
        x = if (l.type == LayerType.EFFECT) effectDef(l.kind)?.x ?: .5f else .5f, y = if (l.type == LayerType.EFFECT) effectDef(l.kind)?.y ?: .5f else .5f,
        blend = when (l.type) { LayerType.EFFECT -> effectDef(l.kind)?.blend ?: 0; LayerType.STICKER -> stickerDef(l.kind)?.blend ?: 0; else -> 0 }, intensity = effectDef(l.kind)?.intensity ?: .6f,
        shadowOn = l.type == LayerType.PLAYER || (l.type == LayerType.STICKER && stickerDef(l.kind)?.light != true),
        shadowOpacity = if (l.type == LayerType.STICKER) .35f else .5f,
    ).let { if (l.type == LayerType.PLAYER) autoPlayerPose(it) else it }
}
