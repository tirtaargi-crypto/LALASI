package com.danrey.lalasi.ui.component

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.danrey.lalasi.ui.theme.LalasiInk

/**
 * The brand mark, decoded once per process. App.onCreate warms it on Dispatchers.IO, so the first
 * Compose frame (loading overlay, Home) finds it ready instead of decoding a PNG on the main thread,
 * and Home being rebuilt never decodes it again. If a composition gets here first it waits for the
 * one decode in flight (or does it itself) - never twice. Same file, same pixels as before.
 */
object LalasiLogoCache {
    @Volatile
    private var cached: ImageBitmap? = null

    /** one piece of the mark, cut from the same PNG: [x], [y] is where it sits on the 1200 x 800 logo canvas */
    class Fragment(val image: ImageBitmap, val x: Int, val y: Int)

    @Volatile
    private var cachedFragments: List<Fragment>? = null

    /**
     * The mark's four pieces (note, orbit arc, L, orbit tail), in that order. Each is the original logo with
     * everything else made transparent, so the four laid at their x/y rebuild the logo pixel for pixel.
     * Warmed in App.onCreate; null when an asset is missing (the launch screen then fades the whole mark in).
     */
    fun loadFragments(context: Context): List<Fragment>? {
        cachedFragments?.let { return it }
        synchronized(this) {
            cachedFragments?.let { return it }
            val app = context.applicationContext
            val decoded = runCatching {
                FragmentSpecs.map { (name, x, y) ->
                    app.assets.open("lalasi_logo_$name.png").use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream) ?: error("fragment $name")
                        Fragment(bmp.asImageBitmap(), x, y)
                    }
                }
            }.getOrNull()
            cachedFragments = decoded
            return decoded
        }
    }

    // name, x, y on the logo canvas (cut from lalasi_official_logo.png with 2 px of transparent margin)
    private val FragmentSpecs = listOf(
        Triple("note", 239, 110),
        Triple("arc", 711, 171),
        Triple("l", 582, 279),
        Triple("tail", 130, 462),
    )

    fun load(context: Context): ImageBitmap? {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val decoded = runCatching {
                context.applicationContext.assets.open("lalasi_official_logo.png").use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
            cached = decoded
            return decoded
        }
    }
}

/**
 * Loads the brand mark from app assets instead of Android drawable resource resolution.
 * This avoids crashes on devices/build variants where the merged drawable resolves to
 * an XML bitmap wrapper that Compose painterResource cannot decode.
 */
@Composable
fun LalasiLogo(
    modifier: Modifier = Modifier,
    contentDescription: String? = "LALASI",
    contentScale: ContentScale = ContentScale.Fit,
    /** the mark is a white shape; by default it is drawn in the theme's ink (white on Gelap, near-black on Terang). Pass [Color.Unspecified] to keep it white. */
    tint: Color = LalasiInk,
) {
    val context = LocalContext.current
    val bitmap = remember(context) { LalasiLogoCache.load(context) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint),
            modifier = modifier,
        )
    }
}
