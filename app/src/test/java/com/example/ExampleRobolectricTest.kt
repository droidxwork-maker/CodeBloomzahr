package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.providers.VisionProtocolHelpers
import com.example.ai.providers.VisionServiceType
import com.example.videoagent.AnimationPreset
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
import com.example.videoagent.VfxEffectType
import com.example.videoagent.VfxOverlayItem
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
}
