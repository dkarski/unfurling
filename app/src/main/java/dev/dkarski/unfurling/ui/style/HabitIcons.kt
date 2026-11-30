package dev.dkarski.unfurling.ui.style

import androidx.annotation.DrawableRes
import dev.dkarski.unfurling.R

/**
 * Icons to choose from, in the order of the picker. The keys are saved with habits and will be read by the browser app:
 * add freely, never rename or remove (move a key to [RetiredIcons] to stop offering it). They follow the Boxicons names.
 */
val HabitIcons: Map<String, Int> = linkedMapOf(
    "walk" to R.drawable.ic_habit_walk,
    "run" to R.drawable.ic_habit_run,
    "cycling" to R.drawable.ic_habit_cycling,
    "swim" to R.drawable.ic_habit_swim,
    "dumbbell" to R.drawable.ic_habit_dumbbell,
    "droplet" to R.drawable.ic_habit_droplet,
    "capsule" to R.drawable.ic_habit_capsule,
    "heart" to R.drawable.ic_habit_heart,
    "shower" to R.drawable.ic_habit_shower,
    "bed" to R.drawable.ic_habit_bed,
    "moon" to R.drawable.ic_habit_moon,
    "sun" to R.drawable.ic_habit_sun,
    "spa" to R.drawable.ic_habit_spa,
    "leaf" to R.drawable.ic_habit_leaf,
    // Unfurling's own, drawn from the fern of the illustrations in the weight of Boxicons.
    "crozier" to R.drawable.ic_habit_crozier,
    "frond" to R.drawable.ic_habit_frond,
    "leaf-droplet" to R.drawable.ic_habit_leaf_droplet,
    "bowl-hot" to R.drawable.ic_habit_bowl_hot,
    "restaurant" to R.drawable.ic_habit_restaurant,
    "coffee" to R.drawable.ic_habit_coffee,
    "wine" to R.drawable.ic_habit_wine,
    "cookie" to R.drawable.ic_habit_cookie,
    "brain" to R.drawable.ic_habit_brain,
    "book-open" to R.drawable.ic_habit_book_open,
    "pencil" to R.drawable.ic_habit_pencil,
    "headphone" to R.drawable.ic_habit_headphone,
    "smile" to R.drawable.ic_habit_smile,
    "music" to R.drawable.ic_habit_music,
    "palette" to R.drawable.ic_habit_palette,
    "code" to R.drawable.ic_habit_code,
    "world" to R.drawable.ic_habit_world,
    "trash" to R.drawable.ic_habit_trash,
    "wallet" to R.drawable.ic_habit_wallet,
    "group" to R.drawable.ic_habit_group,
    "phone" to R.drawable.ic_habit_phone,
    "dog" to R.drawable.ic_habit_dog,
    "phone-off" to R.drawable.ic_habit_phone_off,
    "tv" to R.drawable.ic_habit_tv,
    "joystick" to R.drawable.ic_habit_joystick,
    "alarm" to R.drawable.ic_habit_alarm,
    "briefcase" to R.drawable.ic_habit_briefcase,
    "block" to R.drawable.ic_habit_block,
    "star" to R.drawable.ic_habit_star,
    "body" to R.drawable.ic_habit_body,
    "wind" to R.drawable.ic_habit_wind,
    "landscape" to R.drawable.ic_habit_landscape,
    "lemon" to R.drawable.ic_habit_lemon,
    "home-alt" to R.drawable.ic_habit_home_alt,
    "recycle" to R.drawable.ic_habit_recycle,
    "chat" to R.drawable.ic_habit_chat,
    "bxs-cat" to R.drawable.ic_habit_bxs_cat,
    "notepad" to R.drawable.ic_habit_notepad,
    "basket" to R.drawable.ic_habit_basket,
)

/** No longer offered (the picker holds 41), but habits that have them keep showing them. */
private val RetiredIcons: Map<String, Int> = mapOf(
    "block" to R.drawable.ic_habit_block,
    "star" to R.drawable.ic_habit_star,
)

/** Suggested first: one or two per area of life. */
private val Preferred = listOf(
    "walk", "run", "cycling", "dumbbell", "droplet", "capsule", "heart", "bed", "sun", "leaf", "restaurant", "coffee",
    "brain", "book-open", "pencil", "music", "phone-off",
)

/**
 * [count] icons to show in the form: those no other habit has ([used]) first, then the rest; [current] always.
 * In the order of the picker, so that an icon is found in the same neighbourhood on both screens.
 */
fun suggestedIcons(used: Set<String>, current: String?, count: Int): List<String> {
    val byPreference = Preferred + (HabitIcons.keys - Preferred.toSet())
    val (taken, free) = byPreference.partition { it in used }
    val suggested = (free + taken).take(count)
    val shown = if (current == null || current in suggested || current !in HabitIcons) suggested else suggested.dropLast(1) + current
    return HabitIcons.keys.filter { it in shown }
}

/** Null for no icon and for a key this version does not know: the habit then shows its two letters. */
@DrawableRes
fun habitIconRes(key: String?): Int? = HabitIcons[key] ?: RetiredIcons[key]
