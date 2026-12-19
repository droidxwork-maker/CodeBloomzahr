package com.example.videoagent

import android.graphics.Bitmap
import android.graphics.Canvas
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoDualFrameTransitionTests {

    @Test
    fun transitionCatalog_containsClassicAndDualFrameTypesWithAliases() {
        assertEquals(20, TransitionType.entries.size)
        assertEquals(10, TransitionType.entries.count { it.isDualFrame })
        assertEquals(10, TransitionType.entries.count { !it.isDualFrame })
        assertEquals(6, TransitionMood.entries.size)
        assertEquals(3, TransitionBackdropStyle.entries.size)

        assertEquals(TransitionType.CIRCLE_CAROUSEL_LEFT, TransitionType.fromString("carousel"))
        assertEquals(TransitionType.CIRCLE_CAROUSEL_RIGHT, TransitionType.fromString("wheel_right"))
        assertEquals(TransitionType.CARD_FLIP_3D, TransitionType.fromString("flip_3d"))
        assertEquals(TransitionType.CUBE_ROTATE, TransitionType.fromString("cube"))
        assertEquals(TransitionType.FILMSTRIP_SLIDE, TransitionType.fromString("film_roll"))
        assertEquals(TransitionType.SPLIT_CURTAIN, TransitionType.fromString("glass_door"))
        assertEquals(TransitionType.PORTAL_ZOOM_CARD, TransitionType.fromString("through_card"))
        assertEquals(TransitionType.POLAROID_SWIPE, TransitionType.fromString("polaroid"))
        assertEquals(TransitionType.IRIS_CIRCLE_REVEAL, TransitionType.fromString("aperture"))
        assertEquals(TransitionType.STACK_DECK_SLIDE, TransitionType.fromString("card_deck"))
    }

    @Test
    fun transitionCueItem_jsonRoundTripAndLegacyBackwardCompatibility() {
        val original = TransitionCueItem(
            id = "trn_abc",
            type = TransitionType.CIRCLE_CAROUSEL_LEFT,
            atMs = 8_400L,
            durationMs = 680,
            colorHex = "#38BDF8",
            secondaryColorHex = "#FFD43B",
            mood = TransitionMood.EPIC,
            pairedFx = true,
            backdropStyle = TransitionBackdropStyle.GRADIENT_GLOW,
            reason = "pivot: بریم سراغ ۳ سایت خفن",
            anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
        )
        val restored = TransitionCueItem.fromJson(original.toJson())
        assertEquals("trn_abc", restored.id)
        assertEquals(TransitionType.CIRCLE_CAROUSEL_LEFT, restored.type)
        assertEquals(8_400L, restored.atMs)
        assertEquals(680, restored.durationMs)
        assertEquals("#38BDF8", restored.colorHex)
        assertEquals("#FFD43B", restored.secondaryColorHex)
        assertEquals(TransitionMood.EPIC, restored.mood)
        assertTrue(restored.pairedFx)
        assertEquals(TransitionBackdropStyle.GRADIENT_GLOW, restored.backdropStyle)
        assertEquals("pivot: بریم سراغ ۳ سایت خفن", restored.reason)
        assertEquals(TimelineAnchorSpace.OUTPUT_TIME, restored.anchorSpace)

        // Legacy JSON missing new optional fields must deserialize safely with defaults
        val legacyJson = JSONObject()
            .put("type", "WHIP_PAN_LEFT")
            .put("atMs", 3_000L)
            .put("durationMs", 360)
            .put("colorHex", "#00E5A3")
        val legacy = TransitionCueItem.fromJson(legacyJson)
        assertEquals(TransitionType.WHIP_PAN_LEFT, legacy.type)
        assertEquals(TransitionMood.CLEAN, legacy.mood)
        assertEquals(TransitionBackdropStyle.DARK_BLUR, legacy.backdropStyle)
        assertTrue(legacy.pairedFx)
        assertFalse(legacy.type.isDualFrame)
    }

    @Test
    fun carouselOrbitalMath_shrinksRotatesAndExpandsSmoothly() {
        assertEquals(0f, DualFrameTransitionMath.cardShrinkWeight(0f), 0.001f)
        assertEquals(1f, DualFrameTransitionMath.cardShrinkWeight(0.5f), 0.001f)
        assertEquals(0f, DualFrameTransitionMath.cardShrinkWeight(1f), 0.001f)

        val outStart = DualFrameTransitionMath.computeCarouselPose(0f, isIncoming = false, directionSign = -1f)
        assertEquals(0f, outStart.offsetXFrac, 0.001f)
        assertEquals(1f, outStart.scale, 0.001f)
        assertEquals(0f, outStart.cornerRadiusFrac, 0.001f)

        val outMid = DualFrameTransitionMath.computeCarouselPose(0.5f, isIncoming = false, directionSign = -1f)
        val inMid = DualFrameTransitionMath.computeCarouselPose(0.5f, isIncoming = true, directionSign = -1f)
        assertTrue("Outgoing card should shrink mid-transition", outMid.scale < 0.70f)
        assertTrue("Outgoing card should swing left", outMid.offsetXFrac < -0.2f)
        assertTrue("Incoming card should swing from right", inMid.offsetXFrac > 0.2f)
        assertTrue("Both cards sit along curved vertical arc", outMid.offsetYFrac > 0.05f && inMid.offsetYFrac > 0.05f)

        val inEnd = DualFrameTransitionMath.computeCarouselPose(1f, isIncoming = true, directionSign = -1f)
        assertEquals(0f, inEnd.offsetXFrac, 0.001f)
        assertEquals(1f, inEnd.scale, 0.001f)
        assertEquals(0f, inEnd.cornerRadiusFrac, 0.001f)
        assertTrue(abs(inEnd.rotationDeg) < 0.01f)

        assertEquals(0f, DualFrameTransitionMath.irisRadiusFraction(0f), 0.001f)
        assertEquals(1.15f, DualFrameTransitionMath.irisRadiusFraction(1f), 0.001f)
    }

    @Test
    fun timelineProject_mapOutputMsToSourceMsHonorsCutsAndSpeedSegments() {
        val project = VideoTimelineProject(
            projectId = "vp_map",
            conversationId = "conv_map",
            sourceClip = VideoSourceClip(
                fileName = "src.mp4",
                filePath = "/tmp/src.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 10_000L
            ),
            cuts = listOf(CutRange(startMs = 2_000L, endMs = 4_000L, reason = "cut")),
            speedSegments = listOf(SpeedSegment(startMs = 4_000L, endMs = 8_000L, speed = 2.0f))
        )
        // Output: [0..2000] -> src [0..2000], [2000..4000] -> src [4000..8000] @2x, [4000..6000] -> src [8000..10000]
        assertEquals(1_000L, project.mapOutputMsToSourceMs(1_000L))
        assertEquals(5_000L, project.mapOutputMsToSourceMs(2_500L))
        assertEquals(9_000L, project.mapOutputMsToSourceMs(5_000L))
    }

    @Test
    fun macroScenePivotTransition_pairsDualFrameTransitionMoodSfxAndLandingCamera() {
        val epic = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "scene_pivot_transition")
                .put("at_ms", 6_000L)
                .put("start_ms", 6_000L)
                .put("end_ms", 8_200L)
                .put("transition_type", "CIRCLE_CAROUSEL_LEFT")
                .put("mood", "EPIC")
                .put("label", "بخش اول")
                .put("reason", "pivot: بزن بریم")
        )
        assertNotNull(epic)
        val e = epic!!
        assertEquals(TransitionType.CIRCLE_CAROUSEL_LEFT, e.transitions.single().type)
        assertEquals(TransitionMood.EPIC, e.transitions.single().mood)
        assertTrue(e.sfx.any { it.type == SfxType.REVERSE_WHOOSH })
        assertTrue(e.sfx.any { it.type == SfxType.SUB_DROP })
        assertEquals(CameraMoveType.MICRO_SHAKE, e.cameraMoves.single().type)
        assertEquals("بخش اول", e.callouts.single().text)

        val tech = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "scene_pivot_transition")
                .put("at_ms", 4_000L)
                .put("start_ms", 4_000L)
                .put("transition_type", "CUBE_ROTATE")
                .put("mood", "TECH")
        )!!
        assertEquals(TransitionType.CUBE_ROTATE, tech.transitions.single().type)
        assertTrue(tech.sfx.any { it.type == SfxType.GLITCH_ZAP })

        val comedy = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "scene_pivot_transition")
                .put("at_ms", 3_000L)
                .put("start_ms", 3_000L)
                .put("transition_type", "POLAROID_SWIPE")
                .put("mood", "COMEDY")
        )!!
        assertTrue(comedy.sfx.any { it.type == SfxType.RECORD_SCRATCH })
        assertEquals(CameraMoveType.PUNCH_IN_ZOOM, comedy.cameraMoves.single().type)
    }

    @Test
    fun renderer_executesAll10DualFrameTransitionsWithoutException() {
        val target = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val outSnap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        val inSnap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
        val backdrop = Bitmap.createBitmap(40, 24, Bitmap.Config.ARGB_8888)
        val pair = TransitionFramePair(outSnap, inSnap, backdrop)
        val canvas = Canvas(target)

        try {
            val dualTypes = TransitionType.entries.filter { it.isDualFrame }
            val moods = TransitionMood.entries
            dualTypes.forEachIndexed { idx, type ->
                val cue = TransitionCueItem(
                    type = type,
                    atMs = 1_000L,
                    durationMs = type.defaultDurationMs,
                    mood = moods[idx % moods.size],
                    pairedFx = true,
                    backdropStyle = TransitionBackdropStyle.entries[idx % TransitionBackdropStyle.entries.size]
                )
                for (offsetMs in listOf(-240L, 0L, 240L)) {
                    VideoDualFrameTransitionRenderer.drawDualFrameTransition(
                        canvas = canvas,
                        w = 320f,
                        h = 180f,
                        cue = cue,
                        pair = pair,
                        timelineMs = 1_000L + offsetMs,
                        resolvedAtMs = 1_000L
                    )
                }
            }
            // Verify null-pair fallback also executes safely
            VideoDualFrameTransitionRenderer.drawDualFrameTransition(
                canvas = canvas,
                w = 320f,
                h = 180f,
                cue = TransitionCueItem(type = TransitionType.CIRCLE_CAROUSEL_LEFT, atMs = 1_000L),
                pair = null,
                timelineMs = 1_000L,
                resolvedAtMs = 1_000L
            )
        } finally {
            pair.recycle()
            target.recycle()
        }
    }
}
