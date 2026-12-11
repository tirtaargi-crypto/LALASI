// ChatCommon.kt - small pieces every chat page shares: avatars, clock and day labels, the status banner

package com.danrey.lalasi.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.danrey.lalasi.constants.ProfilePicUriKey
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.utils.rememberPreference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val AvatarColors = listOf(
    0xFF5E5CE6, 0xFF30D158, 0xFFFF375F, 0xFFFF9F0A, 0xFF0A84FF, 0xFFBF5AF2, 0xFF64D2FF, 0xFFE8336D, 0xFF1FA463, 0xFFFF6B4A,
).map { Color(it) }

/** the colour of LALASI CHAT, the global room */
val LalasiChatColor = Color(0xFF5E5CE6)

fun nameColor(name: String): Color = AvatarColors[(name.hashCode() and 0x7fffffff) % AvatarColors.size]

/** a round avatar: the first letter of the name on a colour taken from the name; groups get a people glyph */
@Composable
fun ChatAvatar(name: String, size: Dp, group: Boolean = false, modifier: Modifier = Modifier, photoUrl: String = "", online: Boolean = false, global: Boolean = false, localPic: String = "") {
    val bitmap = remember(photoUrl) { if (photoUrl.isBlank()) null else FirebaseChat.decodePhoto(photoUrl)?.asImageBitmap() }
    Box(modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size).clip(CircleShape).background(if (global) LalasiChatColor else nameColor(name).copy(alpha = 0.9f)),
        ) {
            val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
            when {
                // this account's own picture, straight from the profile settings: no wait for the server, nothing out of date
                localPic.isNotBlank() -> {
                    Text(initial, style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp, color = Color.White))
                    AsyncImage(
                        model = if (localPic.contains("://")) localPic else "file://$localPic",
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(size).clip(CircleShape),
                    )
                }
                bitmap != null -> androidx.compose.foundation.Image(
                    bitmap = bitmap, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape),
                )
                global -> Icon(Icons.Rounded.Public, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
                group -> Icon(Icons.Rounded.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.54f))
                else -> Text(
                    initial,
                    style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp, color = Color.White),
                )
            }
        }
        if (online) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.26f).clip(CircleShape).background(ChatPalette.canvas).padding(size * 0.04f)
                    .clip(CircleShape).background(Color(0xFF30D158)),
            )
        }
    }
}

/**
 * An avatar for the account [uid]. For this phone's own account the picture is the one from the profile settings (so a change there shows
 * at once everywhere in the chat); for everybody else it is [photoUrl], the picture that person keeps in their own settings.
 */
@Composable
fun PersonAvatar(uid: String, name: String, size: Dp, photoUrl: String = "", modifier: Modifier = Modifier, online: Boolean = false) {
    val me by ChatRepository.me.collectAsState()
    val (ownPic) = rememberPreference(ProfilePicUriKey, "")
    ChatAvatar(name, size, modifier = modifier, photoUrl = photoUrl, online = online, localPic = if (uid.isNotBlank() && uid == me.id) ownPic else "")
}

/** [PersonAvatar] that follows the person's profile live: a photo or name changed in their settings is here a moment later */
@Composable
fun LiveAvatar(uid: String, name: String, size: Dp, photoUrl: String = "", modifier: Modifier = Modifier, online: Boolean = false) {
    val live by remember(uid) { FirebaseChat.userFlow(uid) }.collectAsState(initial = null)
    PersonAvatar(uid, live?.displayName ?: name, size, live?.photoUrl ?: photoUrl, modifier, online)
}

private val clockFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.getDefault()) }
private val dateFormat = ThreadLocal.withInitial { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
private val fullFormat = ThreadLocal.withInitial { SimpleDateFormat("EEEE, d MMM yyyy HH:mm", Locale.getDefault()) }

fun clockOf(ts: Long): String = clockFormat.get()!!.format(Date(ts))
fun fullTimeOf(ts: Long): String = fullFormat.get()!!.format(Date(ts))

private fun dayStart(ts: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ts
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun sameDay(a: Long, b: Long) = dayStart(a) == dayStart(b)

fun dayLabel(ts: Long, now: Long = System.currentTimeMillis()): String {
    val d = (dayStart(now) - dayStart(ts)) / 86_400_000L
    return when {
        d <= 0L -> "Hari ini"
        d == 1L -> "Kemarin"
        else -> dateFormat.get()!!.format(Date(ts))
    }
}

/** the chat list's time: the clock today, "Kemarin", otherwise a short date */
fun listTimeOf(ts: Long): String = when (val label = dayLabel(ts)) {
    "Hari ini" -> clockOf(ts)
    else -> label
}

fun mmss(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
