package com.danrey.lalasi.ui.player.styles

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.ui.player.LyricsScreen

/**
 * The song's whole lyrics over a style, from its menu: the flagship's own lyrics page on the
 * player's own background (the one the flagship's lyrics sit on, not the style seen through a
 * veil), with the cover and title where the flagship's header sits. Tapping the cover or the back
 * gesture closes it. [onCoveredChange] says when it fills the screen, so the style under it can
 * stop drawing.
 */
@Composable
fun StyleLyricsPage(
    open: Boolean,
    onClose: () -> Unit,
    screenHeight: Dp,
    modifier: Modifier = Modifier,
    onCoveredChange: (Boolean) -> Unit = {},
    onSwitchSource: (() -> Unit)? = null,
) {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    StylePage(open = open, onClose = onClose, onCoveredChange = onCoveredChange, modifier = modifier) {
        LyricsScreen(
            onClose = onClose,
            screenHeight = screenHeight,
            contentBottomInset = nav + 28.dp,
            onSwitchSource = onSwitchSource,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
