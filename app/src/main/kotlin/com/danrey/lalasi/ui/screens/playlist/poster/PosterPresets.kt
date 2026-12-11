package com.danrey.lalasi.ui.screens.playlist.poster

import android.graphics.Color

private class Slot(val x: Float, val y: Float, val size: Float, val rot: Float, val tiltY: Float)

/** Layer factories. A new poster starts empty: nothing is placed for the user except the players they pick. */
const val NEW_TEXT = "Ketik teks"

object PosterPresets {
    // Reference layout (poster studio photo): four cards around a centre character, two high and two low, the character stands in front of them.
    // Kept for portrait posters; wider canvases fall back to the balanced grid below.
    private fun referenceSlots(aspect: Float): List<Slot> {
        val s = minOf(.30f, .34f * aspect.coerceAtLeast(.5f) / PLAYER_ASPECT)
        return listOf(
            Slot(.23f, .31f, s, -3f, -18f), Slot(.78f, .26f, s, 3f, 18f), Slot(.21f, .755f, s * .97f, -3f, -18f),
            Slot(.80f, .72f, s, 3f, 18f), Slot(.50f, .93f, s * .72f, 0f, 0f),
        )
    }
    private fun scatterFor(aspect: Float): List<Slot> = if (aspect >= 1.15f) referenceSlots(aspect) else balancedGrid(aspect)
    // Four-player composition: two upright cards on the left and two on the right.
    // Card width adapts to poster aspect so both rows stay inside portrait, square and landscape canvases.
    private fun balancedGrid(aspect: Float): List<Slot> {
        val size = minOf(.22f, (aspect.coerceIn(.4f, 2.5f) * .36f) / PLAYER_ASPECT)
        return listOf(
            Slot(.26f, .28f, size, 0f, 0f), Slot(.74f, .28f, size, 0f, 0f),
            Slot(.26f, .72f, size, 0f, 0f), Slot(.74f, .72f, size, 0f, 0f),
            Slot(.50f, .50f, size, 0f, 0f),
        )
    }
    private val fan = listOf(
        Slot(.16f, .72f, .30f, -12f, 0f), Slot(.33f, .70f, .30f, -6f, 0f), Slot(.50f, .68f, .30f, 0f, 0f),
        Slot(.67f, .70f, .30f, 6f, 0f), Slot(.84f, .72f, .30f, 12f, 0f),
    )

    fun newPlayer(doc: PosterDoc, song: SongInfo, style: Int = 0): Pair<PosterDoc, Layer> {
        val nextCount = (doc.playerCount + 1).coerceAtMost(5)
        val slots = scatterFor(doc.aspect)
        val slot = slots[(nextCount - 1).coerceAtMost(slots.lastIndex)]
        val (addedDoc, added) = doc.add { id ->
            Layer(id = id, type = LayerType.PLAYER, name = song.title, songId = song.id, x = slot.x, y = slot.y, size = slot.size,
                rotation = slot.rot, tiltY = slot.tiltY, tiltX = 5f, playerStyle = style, shadowOn = true, shadowOpacity = .5f, shadowBlur = .35f, shadowDist = .12f)
        }
        // Reflow the first four players together. This prevents sequentially-added cards from
        // drifting into the old diagonal scatter composition.
        var index = 0
        val reflowed = addedDoc.copy(layers = addedDoc.layers.map { layer ->
            if (layer.type != LayerType.PLAYER) layer else {
                val target = slots[index.coerceAtMost(slots.lastIndex)]; index++
                autoPlayerPose(layer.copy(x = target.x, y = target.y, size = target.size))
            }
        })
        return reflowed to (reflowed.layer(added.id) ?: added)
    }

    fun newCharacter(doc: PosterDoc, path: String, name: String = "Karakter"): Pair<PosterDoc, Layer> = doc.add { id ->
        quickDepth(Layer(id = id, type = LayerType.CHARACTER, name = name, uri = path, srcUri = path, x = .5f, y = .66f, size = .55f), outline = false)
    }

    fun newImage(doc: PosterDoc, path: String): Pair<PosterDoc, Layer> = doc.add { id ->
        Layer(id = id, type = LayerType.IMAGE, name = "Foto", uri = path, srcUri = path, x = .5f, y = .4f, size = .4f, shadowOn = true, shadowOpacity = .4f, shadowBlur = .3f, shadowDist = .08f)
    }

    fun newSticker(doc: PosterDoc, def: StickerDef, x: Float = .5f, y: Float = .45f, size: Float = .28f, rot: Float = 0f, preset: Boolean = false): Pair<PosterDoc, Layer> = doc.add { id ->
        Layer(id = id, type = LayerType.STICKER, name = def.label, kind = def.key, x = x, y = y, size = size, rotation = rot, color = def.color, color2 = def.color2,
            blend = def.blend, shadowOn = !def.light, shadowOpacity = .3f, shadowBlur = .2f, shadowDist = .05f, preset = preset)
    }

    /** a new text starts plain: Inter Bold, white, no effects; the poster look comes from the type controls, not from a preset */
    fun newText(doc: PosterDoc, text: String = NEW_TEXT, x: Float = .5f, y: Float = .14f, size: Float = .085f, preset: Boolean = false, f: (Layer) -> Layer = { it }): Pair<PosterDoc, Layer> = doc.add { id ->
        f(Layer(id = id, type = LayerType.TEXT, name = text.lines().first().take(18), text = text, x = x, y = y, size = size, color = Color.WHITE, font = FONT_SANS, weight = 700, align = 1, lineHeight = 1f, preset = preset))
    }

    fun newEffect(doc: PosterDoc, def: EffectDef, preset: Boolean = false, f: (Layer) -> Layer = { it }): Pair<PosterDoc, Layer> = doc.add { id ->
        f(Layer(id = id, type = LayerType.EFFECT, name = def.label, kind = def.key, x = def.x, y = def.y, size = def.size, intensity = def.intensity, blend = def.blend, color = def.color, color2 = def.color2, preset = preset))
    }

    fun newFrame(doc: PosterDoc, def: FrameDef, overlay: Boolean, preset: Boolean = false, f: (Layer) -> Layer = { it }): Pair<PosterDoc, Layer> = doc.add { id ->
        f(Layer(id = id, type = if (overlay) LayerType.OVERLAY else LayerType.FRAME, name = def.label, kind = def.key, size = 1f, blend = def.blend, intensity = .6f,
            color = Color.WHITE, color2 = 0xFF111111.toInt(), opacity = if (overlay) .7f else 1f, preset = preset))
    }

    fun withPlayerLayout(doc: PosterDoc, variant: Int, style: Int): PosterDoc {
        val slots = when (variant) { 1 -> balancedGrid(doc.aspect); 2 -> fan; else -> scatterFor(doc.aspect) }
        var i = 0
        return doc.copy(layers = doc.layers.map {
            if (it.type == LayerType.PLAYER) {
                val s = slots[i.coerceAtMost(slots.lastIndex)]; i++
                autoPlayerPose(it.copy(x = s.x, y = s.y, size = s.size, rotation = s.rot, playerStyle = style), keepRotation = true)
            } else it
        })
    }
}
