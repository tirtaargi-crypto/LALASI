// ChatEmoji.kt - the emoji panel (category tabs and a grid) used by the message box and by "more reactions"

package com.danrey.lalasi.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class EmojiGroup(val icon: String, val emojis: List<String>)

private fun g(icon: String, list: String) = EmojiGroup(icon, list.trim().split(Regex("\\s+")))

private val Groups = listOf(
    g("😀", "😀 😃 😄 😁 😆 😅 😂 🤣 🥲 ☺️ 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥸 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 ☹️ 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🫡 🤭 🫢 🤫 🫠 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕"),
    g("👍", "👍 👎 👊 ✊ 🤛 🤜 🤞 ✌️ 🤟 🤘 👌 🤌 🤏 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 🖖 👋 🤙 💪 🙏 🤝 👏 🙌 🫶 👐 🤲 ✍️ 💅 🤳 🫰 🫵 🫱 🫲"),
    g("❤️", "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ 💌 💋 🔥 ✨ 🌟 ⭐ 💫 💥 💯 💢 💦 💤 🎉 🎊 🎁 🎈"),
    g("🎵", "🎵 🎶 🎧 🎤 🎼 🎹 🥁 🎷 🎺 🎸 🪕 🎻 📻 🎙️ 🔊 🔉 🔈 🔇 🎚️ 🎛️ 📀 💿 🪩 🕺 💃 🎬 🎮 🎯 🎲 🎭 🎨"),
    g("🐶", "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🐬 🐳 🦈 🌸 🌹 🌻 🌼 🌲 🌴 🍀 🍁"),
    g("🍔", "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍒 🍑 🥭 🍍 🥥 🥑 🍅 🌽 🥕 🍞 🧀 🍳 🥞 🥓 🍔 🍟 🍕 🌭 🌮 🌯 🍜 🍝 🍣 🍤 🍙 🍚 🍦 🍩 🍪 🎂 🍰 🍫 🍬 ☕ 🍵 🧋 🥤 🍺 🍷"),
    g("⚽", "⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥊 🥋 ⛳ 🏹 🎣 🛹 🚴 🏊 🏄 🧗 🏆 🥇 🥈 🥉 🏅 🚗 🚕 🚌 🏍️ 🚲 ✈️ 🚀 🛸 🏠 🏝️ ⛰️ 🌍 🌙 ☀️ ⛅ 🌧️ ⚡ ❄️ 🌈"),
    g("💡", "⌚ 📱 💻 ⌨️ 🖥️ 📷 🎥 📺 🔋 💡 🔦 📚 📖 ✏️ 📝 📌 📎 ✂️ 🔒 🔑 🛒 💰 💳 ✅ ❌ ❓ ❗ ⚠️ 🚫 ♻️ 🔔 🔕 🏁 🚩"),
)

/** the quick reactions that appear above a pressed message */
val QuickReactions = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

@Composable
fun EmojiPanel(onPick: (String) -> Unit, modifier: Modifier = Modifier, height: Dp = 300.dp, background: Color = ChatPalette.card) {
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxWidth().height(height).background(background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Groups.forEachIndexed { i, group ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (i == tab) ChatPalette.overlay else Color.Transparent)
                        .clickable { tab = i },
                ) { Text(group.icon, fontSize = 20.sp) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(44.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
        ) {
            items(Groups[tab].emojis) { e ->
                Box(Modifier.height(46.dp).clip(RoundedCornerShape(10.dp)).clickable { onPick(e) }, contentAlignment = Alignment.Center) {
                    Text(e, fontSize = 27.sp)
                }
            }
        }
    }
}
