package com.example.vaku.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.vaku.R

/** [id] is what is saved on the phone, so never rename one that has shipped. */
@Immutable
data class VakuAvatar(val id: String, val label: String, @DrawableRes val res: Int)

val VakuAvatars = listOf(
    VakuAvatar("fox", "Fox", R.drawable.avatar_fox),
    VakuAvatar("cat", "Cat", R.drawable.avatar_cat),
    VakuAvatar("panda", "Panda", R.drawable.avatar_panda),
    VakuAvatar("bear", "Bear", R.drawable.avatar_bear),
    VakuAvatar("bunny", "Bunny", R.drawable.avatar_bunny),
    VakuAvatar("frog", "Frog", R.drawable.avatar_frog),
    VakuAvatar("penguin", "Penguin", R.drawable.avatar_penguin),
    VakuAvatar("owl", "Owl", R.drawable.avatar_owl),
    VakuAvatar("koala", "Koala", R.drawable.avatar_koala),
    VakuAvatar("lion", "Lion", R.drawable.avatar_lion),
    VakuAvatar("chick", "Chick", R.drawable.avatar_chick),
    VakuAvatar("octopus", "Octopus", R.drawable.avatar_octopus),
    VakuAvatar("robot", "Robot", R.drawable.avatar_robot),
    VakuAvatar("alien", "Alien", R.drawable.avatar_alien),
    VakuAvatar("astronaut", "Astronaut", R.drawable.avatar_astronaut),
    VakuAvatar("mountain", "Mountain", R.drawable.avatar_mountain),
    VakuAvatar("sunset_wave", "Sunset wave", R.drawable.avatar_sunset_wave),
    VakuAvatar("cactus", "Cactus", R.drawable.avatar_cactus),
)

/** null for "no avatar chosen" and for an id this version doesn't know: the initial letter is shown then. */
fun avatarFor(id: String?): VakuAvatar? = VakuAvatars.firstOrNull { it.id == id }

/** The signed-in person's avatar, for the small profile button in screen headers. Kept up to date by MainActivity. */
object CurrentAvatar {
    var id by mutableStateOf<String?>(null)
}