// Dimensions.kt

package com.danrey.lalasi.constants

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

const val CONTENT_TYPE_HEADER = 0
const val CONTENT_TYPE_LIST = 1
const val CONTENT_TYPE_SONG = 2
const val CONTENT_TYPE_ARTIST = 3
const val CONTENT_TYPE_ALBUM = 4
const val CONTENT_TYPE_PLAYLIST = 5

// 14dp gap above the bar (to the mini player) + 76dp bar + 16dp lift off the system navigation
val NavigationBarHeight = 106.dp
val SlimNavBarHeight = 90.dp
// as tall as the nav bar (LiquidBarHeight, 76dp) so the pill and the bar's collapsed circle are the same size side by side
val MiniPlayerHeight = 76.dp
val MinMiniPlayerHeight = 16.dp
val MiniPlayerBottomSpacing = 4.dp
val QueuePeekHeight = 64.dp
val AppBarHeight = 64.dp

val ListItemHeight = 64.dp
val SuggestionItemHeight = 56.dp
val SearchFilterHeight = 48.dp
val ListThumbnailSize = 48.dp
val SmallGridThumbnailHeight = 104.dp
val GridThumbnailHeight = 164.dp
val AlbumThumbnailSize = 144.dp

var ThumbnailCornerRadius by mutableStateOf(6.dp)
var GridThumbnailCornerRadius by mutableStateOf(12.dp)

val PlayerHorizontalPadding = 32.dp

val NavigationBarAnimationSpec = spring<Dp>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessLow
)

val BottomSheetAnimationSpec = spring<Dp>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

val BottomSheetSoftAnimationSpec = spring<Dp>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessLow
)
