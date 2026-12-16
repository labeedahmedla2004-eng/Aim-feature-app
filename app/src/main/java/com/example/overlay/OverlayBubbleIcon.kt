package com.example.overlay

import androidx.annotation.DrawableRes
import com.example.R

enum class OverlayBubbleIcon(
    val key: String,
    val label: String,
    @DrawableRes val drawableRes: Int
) {
    EAGLE_SKULL("eagle_skull", "Eagle Skull", R.drawable.ic_eagle_skull),
    PULSE("pulse", "Pulse Wave", R.drawable.ic_hud_pulse),
    RETICLE("reticle", "Reticle", R.drawable.ic_hud_reticle),
    SHIELD("shield", "Shield", R.drawable.ic_hud_shield),
    BOLT("bolt", "Bolt", R.drawable.ic_hud_bolt),
    TARGET("target", "Target", R.drawable.ic_hud_target);

    companion object {
        fun fromKey(key: String?): OverlayBubbleIcon {
            return entries.find { it.key.equals(key, ignoreCase = true) } ?: PULSE
        }
    }
}
