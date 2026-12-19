package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.providers.VisionProtocolHelpers
import com.example.ai.providers.VisionServiceType
import com.example.videoagent.AnimatedCounterItem
import com.example.videoagent.AnimationPreset
import com.example.videoagent.CameraMoveItem
import com.example.videoagent.CameraMoveType
import com.example.videoagent.IconBackdropShape
import com.example.videoagent.IconOverlayItem
import com.example.videoagent.OverlayKeyframe
import com.example.videoagent.ProgressBarConfig
import com.example.videoagent.SfxCueItem
import com.example.videoagent.SfxType
import com.example.videoagent.SubtitleSegment
import com.example.videoagent.SubtitleStylePreset
import com.example.videoagent.SubtitleWordTiming
import com.example.videoagent.TextCalloutItem
import com.example.videoagent.TransitionCueItem
import com.example.videoagent.TransitionType
import com.example.videoagent.VfxEffectType
import com.example.videoagent.VfxOverlayItem
import com.example.videoagent.VideoColorThemePreset
import com.example.videoagent.VideoEditingPlaybookRepository
import com.example.videoagent.VideoSourceClip
import com.example.videoagent.VideoTimelineProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("My Personal Agent", appName)
  }

  @Test
  fun videoAgent_timelineJsonRoundTripPreservesNewStylesIconsAndProgressBar() {
    val original = VideoTimelineProject(
        projectId = "proj_test_1",
        conversationId = "conv_1",
        sourceClip = VideoSourceClip(
            fileName = "clip.mp4",
            filePath = "/tmp/clip.mp4",
            durationMs = 10_000L,
            width = 720,
            height = 1280
        ),
        subtitleStyle = SubtitleStylePreset.KARAOKE_POP,
        subtitles = listOf(
            SubtitleSegment(
                id = "sub_1",
                startMs = 0L,
                endMs = 2000L,
                text = "سلام دنیا",
                words = listOf(
                    SubtitleWordTiming("سلام", 0L, 900L),
                    SubtitleWordTiming("دنیا", 900L, 2000L)
                ),
                animation = AnimationPreset.WORD_POP,
                accentColorHex = "#00E5A3",
                highlightColorHex = "#FFD43B",
                styleOverride = SubtitleStylePreset.MARKER_HIGHLIGHT,
                speakerLabel = "میزبان"
            )
        ),
        textCallouts = listOf(
            TextCalloutItem(
                id = "txt_1",
                text = "نکته مهم",
                startMs = 500L,
                endMs = 3000L,
                style = "LOWER_THIRD",
                subtitle = "زیرعنوان توضیحی",
                iconId = "ic_sparkles",
                iconColorHex = "#FFFFFF",
                badgeNumber = "01",
                scale = 1.15f,
                pointerDirection = "UP"
            )
        ),
        iconOverlays = listOf(
            IconOverlayItem(
                id = "ico_1",
                iconId = "ic_bolt",
                startMs = 1000L,
                endMs = 4000L,
                backdropShape = IconBackdropShape.HEXAGON,
                animation = AnimationPreset.BOUNCE
            )
        ),
        progressBar = ProgressBarConfig(
            enabled = true,
            position = "TOP",
            colorHex = "#FF5C8A",
            heightFraction = 0.008f
        )
    )

    val decoded = VideoTimelineProject.fromJsonString(original.toJsonString())!!
    assertEquals(SubtitleStylePreset.KARAOKE_POP, decoded.subtitleStyle)
    assertEquals(1, decoded.subtitles.size)
    assertEquals(AnimationPreset.WORD_POP, decoded.subtitles[0].animation)
    assertEquals(2, decoded.subtitles[0].words.size)
    assertEquals(SubtitleStylePreset.MARKER_HIGHLIGHT, decoded.subtitles[0].styleOverride)
    assertEquals("میزبان", decoded.subtitles[0].speakerLabel)
    assertEquals("LOWER_THIRD", decoded.textCallouts[0].style)
    assertEquals("ic_sparkles", decoded.textCallouts[0].iconId)
    assertEquals("زیرعنوان توضیحی", decoded.textCallouts[0].subtitle)
    assertEquals("01", decoded.textCallouts[0].badgeNumber)
    assertEquals(1, decoded.iconOverlays.size)
    assertEquals("ic_bolt", decoded.iconOverlays[0].iconId)
    assertEquals(IconBackdropShape.HEXAGON, decoded.iconOverlays[0].backdropShape)
    assertTrue(decoded.progressBar.enabled)
    assertEquals("TOP", decoded.progressBar.position)
    assertEquals("#FF5C8A", decoded.progressBar.colorHex)
  }

  @Test
  fun videoAgent_keyframesVfxSfxPlaybooksAndVisionProtocolRoundTrip() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Keyframes, VFX & SFX JSON round-trip
    val project = VideoTimelineProject(
        projectId = "proj_v2",
        conversationId = "conv_v2",
        sourceClip = VideoSourceClip(
            fileName = "clip.mp4",
            filePath = "/tmp/clip.mp4",
            durationMs = 12_000L,
            width = 1080,
            height = 1920
        ),
        iconOverlays = listOf(
            IconOverlayItem(
                id = "ico_kf",
                iconId = "ic_bolt",
                startMs = 1000L,
                endMs = 3000L,
                keyframes = listOf(
                    OverlayKeyframe(0f, 0.25f, 0.45f, 0.8f, -5f, 0.2f),
                    OverlayKeyframe(1f, 0.28f, 0.30f, 1.1f, 5f, 1.0f)
                )
            )
        ),
        vfxOverlays = listOf(
            VfxOverlayItem(
                id = "vfx_1",
                effectType = VfxEffectType.SPARKLE_BURST,
                startMs = 500L,
                endMs = 1400L,
                xFraction = 0.5f,
                yFraction = 0.16f,
                radiusFraction = 0.26f,
                colorHex = "#FFD43B",
                intensity = 0.9f
            )
        ),
        sfxCues = listOf(
            SfxCueItem(id = "sfx_1", type = SfxType.SPARKLE, startMs = 500L, volume = 0.6f)
        )
    )
    val decoded = VideoTimelineProject.fromJsonString(project.toJsonString())!!
    assertEquals(2, decoded.iconOverlays.single().keyframes.size)
    assertEquals(0.28f, decoded.iconOverlays.single().keyframes[1].xFraction, 0.001f)
    assertEquals(VfxEffectType.SPARKLE_BURST, decoded.vfxOverlays.single().effectType)
    assertEquals(SfxType.SPARKLE, decoded.sfxCues.single().type)

    // 2. All 5 bundled English editing playbooks load cleanly from Android assets
    val playbookRepo = VideoEditingPlaybookRepository(context.assets)
    val playbooks = playbookRepo.listPlaybooks()
    assertTrue("Expected 5 playbooks, got ${playbooks.size}", playbooks.size >= 5)
    playbooks.forEach { pb ->
        val md = playbookRepo.readPlaybookMarkdown(pb.id)
        assertTrue("Playbook ${pb.id} content must be non-empty", !md.isNullOrBlank())
    }

    // 3. Vision protocol helpers resolve URLs & strip markdown JSON fences cleanly
    val url = VisionProtocolHelpers.resolveEndpointUrl(
        type = VisionServiceType.GEMINI_VISION,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        endpointPath = "models/{model}:generateContent",
        modelId = "gemini-2.5-flash"
    )
    assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent", url)

    val parsed = VisionProtocolHelpers.extractJsonObject(
        """```json
        {"scene_summary":"Speaker raises both hands","worthy_to_edit":true}
        ```"""
    )!!
    assertTrue(parsed.getBoolean("worthy_to_edit"))
    assertEquals("Speaker raises both hands", parsed.getString("scene_summary"))
  }

  @Test
  fun videoAgentV2_themeCameraTransitionsCountersAnd11Playbooks() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val project = VideoTimelineProject(
        projectId = "proj_v2_studio",
        conversationId = "conv_v2_studio",
        sourceClip = VideoSourceClip(
            fileName = "demo.mp4",
            filePath = "/tmp/demo.mp4",
            durationMs = 20_000L,
            width = 1080,
            height = 1920
        ),
        colorTheme = VideoColorThemePreset.VIOLET_PULSE,
        progressBar = ProgressBarConfig(enabled = true, position = "TOP", colorHex = "#A855F7", autoSyncColor = true),
        vfxOverlays = listOf(
            VfxOverlayItem(effectType = VfxEffectType.SPEED_LINES, startMs = 500L, endMs = 1500L),
            VfxOverlayItem(effectType = VfxEffectType.CINEMA_LETTERBOX, startMs = 0L, endMs = 20000L, intensity = 0.7f)
        ),
        sfxCues = listOf(
            SfxCueItem(type = SfxType.RISER, startMs = 200L),
            SfxCueItem(type = SfxType.CASH_CHIME, startMs = 4500L)
        ),
        cameraMoves = listOf(
            CameraMoveItem(type = CameraMoveType.KEN_BURNS_DRIFT, startMs = 0L, endMs = 5000L, zoomAmount = 1.12f)
        ),
        transitions = listOf(
            TransitionCueItem(type = TransitionType.WHIP_PAN_LEFT, atMs = 5000L, durationMs = 360, colorHex = "#A855F7")
        ),
        counters = listOf(
            AnimatedCounterItem(startValue = 0.0, targetValue = 499.0, prefix = "$", label = "Price", startMs = 4000L, endMs = 6500L)
        )
    )
    val decoded = VideoTimelineProject.fromJsonString(project.toJsonString())!!
    assertEquals(VideoColorThemePreset.VIOLET_PULSE, decoded.colorTheme)
    assertTrue(decoded.progressBar.autoSyncColor)
    assertEquals(2, decoded.vfxOverlays.size)
    assertEquals(VfxEffectType.SPEED_LINES, decoded.vfxOverlays[0].effectType)
    assertEquals(VfxEffectType.CINEMA_LETTERBOX, decoded.vfxOverlays[1].effectType)
    assertEquals(SfxType.RISER, decoded.sfxCues[0].type)
    assertEquals(SfxType.CASH_CHIME, decoded.sfxCues[1].type)
    assertEquals(CameraMoveType.KEN_BURNS_DRIFT, decoded.cameraMoves.single().type)
    assertEquals(TransitionType.WHIP_PAN_LEFT, decoded.transitions.single().type)
    assertEquals("$", decoded.counters.single().prefix)
    assertEquals(499.0, decoded.counters.single().targetValue, 0.01)

    // Verify all 21 English playbooks load from real Android assets
    val playbookRepo = VideoEditingPlaybookRepository(context.assets)
    val playbooks = playbookRepo.listPlaybooks()
    assertEquals("Expected 21 bundled playbooks", 21, playbooks.size)
    assertTrue(playbooks.any { it.id == "visual_harmony_and_pacing" })
    playbooks.forEach { pb ->
        val md = playbookRepo.readPlaybookMarkdown(pb.id)
        assertTrue("Playbook ${pb.id} markdown should not be blank", !md.isNullOrBlank())
    }

    // Verify studio macros expand cleanly using real Android org.json.JSONObject
    val hook = com.example.videoagent.VideoEditMacros.applyMacro(
        org.json.JSONObject().put("macro", "hook_slam").put("start_ms", 0).put("end_ms", 2000).put("title", "Big Reveal")
    )!!
    assertEquals(1, hook.callouts.size)
    assertEquals(1, hook.cameraMoves.size)
    assertEquals(1, hook.vfx.size)
    assertEquals(1, hook.sfx.size)
    assertEquals(1, hook.omitSubtitleRanges.size)

    val vs = com.example.videoagent.VideoEditMacros.applyMacro(
        org.json.JSONObject().put("macro", "vs_battle_card").put("start_ms", 1000).put("end_ms", 3500).put("left_label", "GPT").put("right_label", "Claude")
    )!!
    assertEquals(3, vs.callouts.size)
    assertEquals(2, vs.sfx.size)

    val rating = com.example.videoagent.VideoEditMacros.applyMacro(
        org.json.JSONObject().put("macro", "star_rating_meter").put("start_ms", 4000).put("end_ms", 6500).put("score", 9.5)
    )!!
    assertEquals(1, rating.counters.size)
    assertEquals(SfxType.SUCCESS_CHORD, rating.sfx.single().type)

    val chapter = com.example.videoagent.VideoEditMacros.applyMacro(
        org.json.JSONObject().put("macro", "chapter_title_card").put("start_ms", 7000).put("end_ms", 9000).put("title", "Part 2").put("chapter_number", "02")
    )!!
    assertEquals(1, chapter.transitions.size)
    assertEquals("02", chapter.callouts.single().badgeNumber)
  }
}
