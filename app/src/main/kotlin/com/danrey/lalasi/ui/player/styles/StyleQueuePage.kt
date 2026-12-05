package com.danrey.lalasi.ui.player.styles

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.ui.player.QueueScreen

// the like button the queue page puts at the end of its header, and the room the title leaves for it
private val QueueHeaderEndInset = 72.dp

/**
 * The play queue over a style, from its queue button: the flagship's own queue page (history, now playing, next, the rows that
 * play on a tap, swipe away and reorder by a drag) on the player's own background, with the cover and title where the flagship's
 * header sits. Tapping the cover or the back gesture closes it. [onCoveredChange] says when it fills the screen, so the style
 * under it can stop drawing. The list is the one the player plays from (the queue manager's snapshot), so nothing here keeps a copy.
 */
@Composable
fun StyleQueuePage(
    open: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onCoveredChange: (Boolean) -> Unit = {},
) {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    StylePage(
        open = open,
        onClose = onClose,
        onCoveredChange = onCoveredChange,
        modifier = modifier,
        headerEndInset = QueueHeaderEndInset,
    ) {
        QueueScreen(
            onClose = onClose,
            // no seek bar or button column under this page: the list runs down to just above the navigation bar
            contentBottomInset = nav + 8.dp,
            controlsClearance = 24.dp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
