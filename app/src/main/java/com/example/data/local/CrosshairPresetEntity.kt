package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle

@Entity(tableName = "crosshair_presets")
data class CrosshairPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val style: String,
    val colorArgb: Long,
    val thicknessDp: Float,
    val gapDp: Float,
    val lengthDp: Float,
    val centerDotEnabled: Boolean,
    val centerDotSizeDp: Float,
    val outlineEnabled: Boolean,
    val opacity: Float,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toConfig(): CrosshairConfig = CrosshairConfig(
        style = CrosshairStyle.entries.find { it.name == style } ?: CrosshairStyle.CLASSIC_CROSS,
        colorArgb = colorArgb,
        thicknessDp = thicknessDp,
        gapDp = gapDp,
        lengthDp = lengthDp,
        centerDotEnabled = centerDotEnabled,
        centerDotSizeDp = centerDotSizeDp,
        outlineEnabled = outlineEnabled,
        opacity = opacity
    )

    companion object {
        fun fromConfig(name: String, config: CrosshairConfig): CrosshairPresetEntity =
            CrosshairPresetEntity(
                name = name,
                style = config.style.name,
                colorArgb = config.colorArgb,
                thicknessDp = config.thicknessDp,
                gapDp = config.gapDp,
                lengthDp = config.lengthDp,
                centerDotEnabled = config.centerDotEnabled,
                centerDotSizeDp = config.centerDotSizeDp,
                outlineEnabled = config.outlineEnabled,
                opacity = config.opacity
            )
    }
}
