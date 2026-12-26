package com.example.videoagent

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * 2 high-impact web-media director macros (expanding VideoEditMacros from 45 -> 47):
 * - arrow_photo_reveal: Animated curved arrow pointing from speaker toward a soft-rounded
 *   vertical photo/editorial card (e.g., Trump speech, event photo, product shot) with optional
 *   caption, subtle Ken Burns drift, and synced swipe/shutter SFX.
 * - logo_vs_compare: Side-by-side rounded-squircle brand icon battle (e.g., ChatGPT vs Claude,
 *   GitHub vs GitLab) using FIT_CENTER padded ICON_BADGE tiles, labels, VS pill, sparkle VFX & SFX.
 */
object VideoEditMacrosMedia {

    val MEDIA_MACRO_IDS = listOf(
        "arrow_photo_reveal",
        "logo_vs_compare"
    )

    fun describeMediaMacros(): List<Pair<String, String>> = listOf(
        "arrow_photo_reveal" to "Animated curved arrow pointing from next to speaker into a soft-rounded vertical photo card (CENTER_CROP, Ken Burns drift, shadow/border, optional caption + SFX). Args: {macro, start_ms, end_ms, asset_id(or image_path), speaker_x?(0.32), speaker_y?(0.52), card_x?(0.74), card_y?(0.30), width_fraction?(0.34), frame_preset?(PORTRAIT_4_5|PORTRAIT_3_4|STORY_9_16|SQUARE_1_1|LANDSCAPE_16_9|POLAROID|ICON_BADGE), caption?, border_hex?, accent_hex?, corner_radius_fraction?(0.07), ken_burns?(true), rotation_degrees?(0)}",
        "logo_vs_compare" to "Side-by-side brand/app logo comparison using crisp rounded-squircle ICON_BADGE tiles (FIT_CENTER padded so logos never clip) + VS badge + labels + sparkle VFX + whoosh/ding SFX. Args: {macro, start_ms, end_ms, left_asset_id, right_asset_id, left_label?, right_label?, y_fraction?(0.28), badge_width?(0.21), left_bg_hex?('#FFFFFF'), right_bg_hex?('#FFFFFF'), accent_hex?, secondary_hex?}"
    )

    fun applyMediaMacro(
        macroId: String,
        macroObj: JSONObject,
        startMs: Long,
        endMs: Long,
        accent: String,
        highlight: String,
        secondary: String,
        anchor: TimelineAnchorSpace
    ): MacroApplicationResult? {
        return when (macroId) {
            "arrow_photo_reveal" -> {
                val assetId = macroObj.optString("asset_id", "").trim()
                val rawPath = macroObj.optString("image_path", assetId).trim()
                if (rawPath.isEmpty()) return null

                val cardX = macroObj.optDouble("card_x", macroObj.optDouble("x_fraction", 0.74)).toFloat().coerceIn(0.16f, 0.84f)
                val cardY = macroObj.optDouble("card_y", macroObj.optDouble("y_fraction", 0.30)).toFloat().coerceIn(0.14f, 0.78f)
                val speakerX = macroObj.optDouble("speaker_x", if (cardX >= 0.5f) 0.36 else 0.64).toFloat().coerceIn(0.08f, 0.92f)
                val speakerY = macroObj.optDouble("speaker_y", 0.50).toFloat().coerceIn(0.12f, 0.86f)
                val widthFrac = macroObj.optDouble("width_fraction", 0.34).toFloat().coerceIn(0.14f, 0.62f)
                val framePreset = ImageFramePreset.fromString(macroObj.optString("frame_preset", "PORTRAIT_4_5"))
                val fitMode = if (framePreset == ImageFramePreset.ICON_BADGE) ImageFitMode.FIT_CENTER else ImageFitMode.CENTER_CROP
                val corner = macroObj.optDouble("corner_radius_fraction", if (framePreset == ImageFramePreset.ICON_BADGE) 0.22 else 0.08)
                    .toFloat().coerceIn(0f, 0.5f)
                val rot = macroObj.optDouble("rotation_degrees", if (framePreset == ImageFramePreset.POLAROID) -3.2 else 0.0)
                    .toFloat().coerceIn(-24f, 24f)
                val borderHex = macroObj.optString("border_hex", if (framePreset == ImageFramePreset.POLAROID) "" else accent).trim()
                val frameColorHex = macroObj.optString(
                    "frame_color_hex",
                    when (framePreset) {
                        ImageFramePreset.ICON_BADGE -> "#FFFFFF"
                        ImageFramePreset.POLAROID -> "#FAF8F3"
                        else -> ""
                    }
                ).trim()
                val padding = macroObj.optDouble("padding_fraction", if (framePreset == ImageFramePreset.ICON_BADGE) 0.14 else 0.0)
                    .toFloat().coerceIn(0f, 0.35f)
                val caption = macroObj.optString("caption", macroObj.optString("label", "")).trim()
                val kenBurns = macroObj.optBoolean("ken_burns", framePreset != ImageFramePreset.ICON_BADGE)

                // Aim arrow tip neatly near the inner edge of the photo card (never stabbing through the center)
                val dx = cardX - speakerX
                val targetX = (cardX - (if (dx >= 0f) 1f else -1f) * (widthFrac * 0.52f)).coerceIn(0.08f, 0.92f)
                val targetY = cardY.coerceIn(0.10f, 0.86f)
                val imgStartMs = min(endMs - 250L, startMs + 220L)

                val calls = if (caption.isNotEmpty() && framePreset != ImageFramePreset.POLAROID) {
                    val aspectH = widthFrac / (framePreset.targetAspectRatio ?: 1f)
                    val capY = (cardY + aspectH * 0.34f + 0.055f).coerceIn(0.12f, 0.88f)
                    listOf(
                        TextCalloutItem(
                            text = caption,
                            startMs = min(endMs - 200L, imgStartMs + 140L),
                            endMs = endMs,
                            xFraction = cardX,
                            yFraction = capY,
                            style = CalloutFrameStyle.SOURCE_CITATION.name,
                            accentColorHex = accent,
                            animation = AnimationPreset.SLIDE_UP,
                            scale = 0.82f,
                            anchorSpace = anchor
                        )
                    )
                } else emptyList()

                MacroApplicationResult(
                    macroId = macroId,
                    imageOverlays = listOf(
                        ImageOverlayItem(
                            assetId = assetId,
                            imagePath = rawPath,
                            label = caption,
                            startMs = imgStartMs,
                            endMs = endMs,
                            xFraction = cardX,
                            yFraction = cardY,
                            widthFraction = widthFrac,
                            animation = AnimationPreset.ZOOM_OUT,
                            anchorSpace = anchor,
                            rotationDegrees = rot,
                            cornerRadiusFraction = corner,
                            borderHex = borderHex,
                            borderWidthFraction = if (borderHex.isNotBlank() && framePreset != ImageFramePreset.POLAROID) 0.006f else 0f,
                            kenBurnsEnabled = kenBurns,
                            shadowEnabled = true,
                            framePreset = framePreset,
                            fitMode = fitMode,
                            frameColorHex = frameColorHex,
                            paddingFraction = padding
                        )
                    ),
                    shapes = listOf(
                        DrawOnShapeItem(
                            shapeType = DrawOnShapeType.ARROW_CURVED,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = speakerX,
                            yFraction = speakerY,
                            targetXFraction = targetX,
                            targetYFraction = targetY,
                            colorHex = accent,
                            strokeWidthFraction = 0.0085f,
                            drawDurationMs = 420,
                            glowEnabled = true,
                            anchorSpace = anchor
                        )
                    ),
                    callouts = calls,
                    sfx = listOf(
                        SfxCueItem(type = SfxType.SWIPE_SOFT, startMs = startMs, volume = 0.48f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.CAMERA_SHUTTER, startMs = imgStartMs, volume = 0.50f, anchorSpace = anchor)
                    )
                )
            }

            "logo_vs_compare" -> {
                val leftAsset = macroObj.optString("left_asset_id", macroObj.optString("left_image_path", "")).trim()
                val rightAsset = macroObj.optString("right_asset_id", macroObj.optString("right_image_path", "")).trim()
                if (leftAsset.isEmpty() || rightAsset.isEmpty()) return null

                val leftLabel = macroObj.optString("left_label", "").trim()
                val rightLabel = macroObj.optString("right_label", "").trim()
                val yFrac = macroObj.optDouble("y_fraction", 0.28).toFloat().coerceIn(0.14f, 0.72f)
                val badgeW = macroObj.optDouble("badge_width", 0.21).toFloat().coerceIn(0.12f, 0.34f)
                val leftBg = macroObj.optString("left_bg_hex", "#FFFFFF").ifBlank { "#FFFFFF" }
                val rightBg = macroObj.optString("right_bg_hex", "#FFFFFF").ifBlank { "#FFFFFF" }
                val labelY = (yFrac + badgeW * 0.62f).coerceIn(0.18f, 0.88f)

                val calls = mutableListOf<TextCalloutItem>()
                calls += TextCalloutItem(
                    text = "VS",
                    startMs = min(endMs - 250L, startMs + 180L),
                    endMs = endMs,
                    xFraction = 0.50f,
                    yFraction = yFrac,
                    style = CalloutFrameStyle.STAT_KPI.name,
                    accentColorHex = highlight,
                    animation = AnimationPreset.BOUNCE,
                    scale = 0.82f,
                    anchorSpace = anchor
                )
                if (leftLabel.isNotEmpty()) {
                    calls += TextCalloutItem(
                        text = leftLabel,
                        startMs = startMs + 80L,
                        endMs = endMs,
                        xFraction = 0.25f,
                        yFraction = labelY,
                        style = CalloutFrameStyle.GRADIENT_PILL.name,
                        accentColorHex = accent,
                        animation = AnimationPreset.SLIDE_UP,
                        scale = 0.82f,
                        anchorSpace = anchor
                    )
                }
                if (rightLabel.isNotEmpty()) {
                    calls += TextCalloutItem(
                        text = rightLabel,
                        startMs = startMs + 220L,
                        endMs = endMs,
                        xFraction = 0.75f,
                        yFraction = labelY,
                        style = CalloutFrameStyle.GRADIENT_PILL.name,
                        accentColorHex = secondary,
                        animation = AnimationPreset.SLIDE_UP,
                        scale = 0.82f,
                        anchorSpace = anchor
                    )
                }

                MacroApplicationResult(
                    macroId = macroId,
                    imageOverlays = listOf(
                        ImageOverlayItem(
                            assetId = leftAsset,
                            imagePath = leftAsset,
                            label = leftLabel,
                            startMs = startMs,
                            endMs = endMs,
                            xFraction = 0.25f,
                            yFraction = yFrac,
                            widthFraction = badgeW,
                            animation = AnimationPreset.SLIDE_RIGHT,
                            anchorSpace = anchor,
                            cornerRadiusFraction = 0.24f,
                            borderHex = accent,
                            borderWidthFraction = 0.006f,
                            shadowEnabled = true,
                            framePreset = ImageFramePreset.ICON_BADGE,
                            fitMode = ImageFitMode.FIT_CENTER,
                            frameColorHex = leftBg,
                            paddingFraction = 0.14f
                        ),
                        ImageOverlayItem(
                            assetId = rightAsset,
                            imagePath = rightAsset,
                            label = rightLabel,
                            startMs = min(endMs - 250L, startMs + 160L),
                            endMs = endMs,
                            xFraction = 0.75f,
                            yFraction = yFrac,
                            widthFraction = badgeW,
                            animation = AnimationPreset.SLIDE_LEFT,
                            anchorSpace = anchor,
                            cornerRadiusFraction = 0.24f,
                            borderHex = secondary,
                            borderWidthFraction = 0.006f,
                            shadowEnabled = true,
                            framePreset = ImageFramePreset.ICON_BADGE,
                            fitMode = ImageFitMode.FIT_CENTER,
                            frameColorHex = rightBg,
                            paddingFraction = 0.14f
                        )
                    ),
                    callouts = calls,
                    vfx = listOf(
                        VfxOverlayItem(
                            effectType = VfxEffectType.SPARKLE_BURST,
                            startMs = startMs + 180L,
                            endMs = min(endMs, startMs + 900L),
                            xFraction = 0.50f,
                            yFraction = yFrac,
                            radiusFraction = 0.24f,
                            colorHex = highlight,
                            intensity = 0.75f,
                            anchorSpace = anchor
                        )
                    ),
                    sfx = listOf(
                        SfxCueItem(type = SfxType.WHOOSH, startMs = startMs, volume = 0.48f, anchorSpace = anchor),
                        SfxCueItem(type = SfxType.DING, startMs = startMs + 180L, volume = 0.50f, anchorSpace = anchor)
                    )
                )
            }

            else -> null
        }
    }
}
