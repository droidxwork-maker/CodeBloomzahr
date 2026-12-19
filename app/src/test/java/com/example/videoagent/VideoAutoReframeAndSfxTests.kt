package com.example.videoagent

import com.example.localization.AppLanguage
import com.example.localization.EnglishStrings
import com.example.localization.LocalizationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoAutoReframeAndSfxTests {

    @Test
    fun autoReframe_isCropRequiredAndDisplayDimensionsHonorRotation() {
        assertTrue(VideoAutoReframeSolver.isCropRequired(1920, 1080, 1080, 1920))
        assertTrue(VideoAutoReframeSolver.isCropRequired(1080, 1920, 1920, 1080))
        assertFalse(VideoAutoReframeSolver.isCropRequired(1080, 1920, 720, 1280))
        assertFalse(VideoAutoReframeSolver.isCropRequired(0, 1080, 1080, 1920))

        val normal = VideoSourceClip(
            fileName = "h.mp4",
            filePath = "/tmp/h.mp4",
            durationMs = 5_000L,
            width = 1920,
            height = 1080,
            rotationDegrees = 0
        )
        assertEquals(1920 to 1080, VideoAutoReframeSolver.resolveDisplayDimensions(normal))
        assertEquals(1080 to 1920, VideoAutoReframeSolver.resolveDisplayDimensions(normal.copy(rotationDegrees = 90)))
        assertEquals(1080 to 1920, VideoAutoReframeSolver.resolveDisplayDimensions(normal.copy(rotationDegrees = 270)))
        assertEquals(1920 to 1080, VideoAutoReframeSolver.resolveDisplayDimensions(normal.copy(rotationDegrees = 180)))
    }

    @Test
    fun autoReframe_picksDominantFaceSuppressesJitterAndSnapsOnCut() {
        val cfg = AutoReframeConfig(
            enabled = true,
            smoothAlpha = 0.28f,
            deadZoneFraction = 0.035f,
            headroomYBias = 0.03f,
            fallbackCenterX = 0.5f,
            fallbackCenterY = 0.46f
        )

        val scenes = listOf(
            KeyframeSceneAnalysis(
                timestampMs = 0L,
                faces = listOf(
                    NormalizedFaceBox(0.10f, 0.20f, 0.20f, 0.40f), // small background face
                    NormalizedFaceBox(0.60f, 0.20f, 0.85f, 0.60f)  // dominant speaker (cx=0.725, cy=0.40 -> 0.37)
                ),
                recommendedSubtitleYFraction = 0.8f,
                safeZones = emptyList(),
                isSceneChange = false
            ),
            KeyframeSceneAnalysis(
                timestampMs = 1_000L,
                faces = listOf(
                    // Tiny micro-jitter inside dead zone -> should hold steady
                    NormalizedFaceBox(0.61f, 0.20f, 0.86f, 0.60f)
                ),
                recommendedSubtitleYFraction = 0.8f,
                safeZones = emptyList(),
                isSceneChange = false
            ),
            KeyframeSceneAnalysis(
                timestampMs = 2_000L,
                // Missing face without cut -> eases toward fallback center instead of jumping
                faces = emptyList(),
                recommendedSubtitleYFraction = 0.8f,
                safeZones = emptyList(),
                isSceneChange = false
            ),
            KeyframeSceneAnalysis(
                timestampMs = 3_000L,
                // Hard scene cut to left speaker -> MUST snap immediately without smear
                faces = listOf(
                    NormalizedFaceBox(0.10f, 0.22f, 0.30f, 0.56f) // cx=0.20, cy=0.39 -> 0.36
                ),
                recommendedSubtitleYFraction = 0.8f,
                safeZones = emptyList(),
                isSceneChange = true
            )
        )

        val kfs = VideoAutoReframeSolver.buildKeyframesFromScenes(scenes, cfg)
        assertEquals(4, kfs.size)
        assertEquals(0.725f, kfs[0].centerXFraction, 0.005f)
        assertEquals(0.37f, kfs[0].centerYFraction, 0.005f)
        // Inside dead zone: X stays locked
        assertEquals(kfs[0].centerXFraction, kfs[1].centerXFraction, 0.0001f)
        // Missing face eases toward 0.5
        assertTrue(kfs[2].centerXFraction < kfs[1].centerXFraction)
        assertTrue(kfs[2].centerXFraction > 0.5f)
        // Scene cut snaps cleanly to left speaker
        assertTrue(kfs[3].isSceneCut)
        assertEquals(0.20f, kfs[3].centerXFraction, 0.005f)

        // Hold shot A right before cut timestamp, then snap cleanly at cut timestamp
        val beforeCut = VideoAutoReframeSolver.evaluateCenterAt(kfs, cfg, 2_999L)
        val atCut = VideoAutoReframeSolver.evaluateCenterAt(kfs, cfg, 3_000L)
        assertEquals(kfs[2].centerXFraction, beforeCut.first, 0.0001f)
        assertEquals(kfs[3].centerXFraction, atCut.first, 0.0001f)

        // Disabled config always centers
        val disabledCenter = VideoAutoReframeSolver.evaluateCenterAt(kfs, cfg.copy(enabled = false), 3_000L)
        assertEquals(0.5f, disabledCenter.first, 0.0001f)
        assertEquals(0.5f, disabledCenter.second, 0.0001f)
    }

    @Test
    fun autoReframe_cropTransformPreventsBlackBarsBothDirections() {
        // 16:9 -> 9:16 extreme right speaker (cx=0.98)
        val vTransform = VideoAutoReframeSolver.computeCropTransform(
            srcWidth = 1920,
            srcHeight = 1080,
            outWidth = 1080,
            outHeight = 1920,
            centerXFraction = 0.98f,
            centerYFraction = 0.1f
        )
        val vScale = 1920f / 1080f
        val vScaledW = 1920f * vScale
        assertTrue(vTransform.canvasDx <= 0f)
        assertTrue(vTransform.canvasDx >= 1080f - vScaledW - 0.01f)
        assertEquals(0f, vTransform.canvasDy, 0.01f)
        assertEquals(0f, vTransform.prePresentationNdcTy, 0.0001f)
        // Verify source window covered by NDC shift stays inside [0, 1]
        val halfWinX = ((1080f / 1920f) / (1920f / 1080f)) * 0.5f
        val mappedCenterX = (1f - vTransform.prePresentationNdcTx) * 0.5f
        assertTrue(mappedCenterX - halfWinX >= -0.001f)
        assertTrue(mappedCenterX + halfWinX <= 1.001f)

        // 9:16 -> 16:9 extreme bottom speaker (cy=0.98)
        val hTransform = VideoAutoReframeSolver.computeCropTransform(
            srcWidth = 1080,
            srcHeight = 1920,
            outWidth = 1920,
            outHeight = 1080,
            centerXFraction = 0.9f,
            centerYFraction = 0.98f
        )
        val hScale = 1920f / 1080f
        val hScaledH = 1920f * hScale
        assertEquals(0f, hTransform.canvasDx, 0.01f)
        assertTrue(hTransform.canvasDy <= 0f)
        assertTrue(hTransform.canvasDy >= 1080f - hScaledH - 0.01f)
        assertEquals(0f, hTransform.prePresentationNdcTx, 0.0001f)
        val halfWinY = ((1080f / 1920f) / (1920f / 1080f)) * 0.5f
        val mappedCenterY = (hTransform.prePresentationNdcTy + 1f) * 0.5f
        assertTrue(mappedCenterY - halfWinY >= -0.001f)
        assertTrue(mappedCenterY + halfWinY <= 1.001f)
    }

    @Test
    fun timelineProject_autoReframeJsonRoundTripAndLegacyDefaults() {
        val project = VideoTimelineProject(
            projectId = "reframe_test",
            conversationId = "conv_reframe",
            autoReframe = AutoReframeConfig(
                enabled = true,
                smoothAlpha = 0.32f,
                deadZoneFraction = 0.04f,
                headroomYBias = 0.025f
            ),
            reframeKeyframes = listOf(
                ReframeKeyframe(0L, 0.25f, 0.42f, 0.95f, false),
                ReframeKeyframe(2_500L, 0.78f, 0.45f, 1.0f, true)
            )
        )
        val restored = VideoTimelineProject.fromJsonString(project.toJsonString())!!
        assertTrue(restored.autoReframe.enabled)
        assertEquals(0.32f, restored.autoReframe.smoothAlpha, 0.001f)
        assertEquals(0.04f, restored.autoReframe.deadZoneFraction, 0.001f)
        assertEquals(2, restored.reframeKeyframes.size)
        assertEquals(0.78f, restored.reframeKeyframes[1].centerXFraction, 0.001f)
        assertTrue(restored.reframeKeyframes[1].isSceneCut)

        // Legacy JSON missing autoReframe / reframeKeyframes must deserialize cleanly
        val legacy = VideoTimelineProject.fromJsonString(
            JSONObject()
                .put("projectId", "old_proj")
                .put("conversationId", "conv_old")
                .toString()
        )!!
        assertFalse(legacy.autoReframe.enabled)
        assertTrue(legacy.reframeKeyframes.isEmpty())
    }

    @Test
    fun sfxLibrary_all24CuesSynthesizeValidFiniteClippedWaveformsAndAliases() {
        assertEquals(24, SfxType.entries.size)

        assertEquals(SfxType.WRONG_BUZZER, SfxType.fromString("myth"))
        assertEquals(SfxType.WRONG_BUZZER, SfxType.fromString("buzzer"))
        assertEquals(SfxType.MARKER_WRITE, SfxType.fromString("marker"))
        assertEquals(SfxType.MARKER_WRITE, SfxType.fromString("chalk"))
        assertEquals(SfxType.REVERSE_WHOOSH, SfxType.fromString("rev_whoosh"))
        assertEquals(SfxType.SUB_DROP, SfxType.fromString("sub"))
        assertEquals(SfxType.SUB_DROP, SfxType.fromString("drop"))
        assertEquals(SfxType.TAPE_STOP, SfxType.fromString("vinyl_stop"))
        assertEquals(SfxType.RECORD_SCRATCH, SfxType.fromString("scratch"))
        assertEquals(SfxType.HEARTBEAT, SfxType.fromString("suspense"))
        assertEquals(SfxType.GLASS_SHATTER, SfxType.fromString("shatter"))
        assertEquals(SfxType.SWIPE_SOFT, SfxType.fromString("swipe"))
        assertEquals(SfxType.LEVEL_UP_FANFARE, SfxType.fromString("level_up"))
        assertEquals(SfxType.LEVEL_UP_FANFARE, SfxType.fromString("fanfare"))

        for (type in SfxType.entries) {
            val samples = VideoSfxLibrary.synthesizeMono(type, 44_100)
            assertTrue("${type.name} should not be empty", samples.size >= 200)
            var peak = 0f
            for (s in samples) {
                assertTrue("${type.name} sample must be finite", s.isFinite())
                val a = abs(s)
                assertTrue("${type.name} sample exceeds soft clip bounds: $a", a <= 1.0f)
                if (a > peak) peak = a
            }
            assertTrue("${type.name} should not be silent (peak=$peak)", peak > 0.05f)
        }
    }

    @Test
    fun localization_all8LanguagesAreTranslatedAcrossAll9GroupsAndPreservePlaceholders() {
        val nonEnglish = listOf(
            AppLanguage.PERSIAN,
            AppLanguage.ARABIC,
            AppLanguage.CHINESE_SIMPLIFIED,
            AppLanguage.HINDI,
            AppLanguage.SPANISH,
            AppLanguage.FRENCH,
            AppLanguage.PORTUGUESE
        )

        for (lang in nonEnglish) {
            val s = LocalizationRegistry.getStrings(lang)
            val tag = lang.name

            // Verify genuine translations in EVERY single one of the 9 grouped sub-data-classes
            assertNotEquals("$tag core.newChat", EnglishStrings.core.newChat, s.core.newChat)
            assertNotEquals("$tag core.welcomeSubtitle", EnglishStrings.core.welcomeSubtitle, s.core.welcomeSubtitle)
            assertNotEquals("$tag toolsApproval.approvalTitle", EnglishStrings.toolsApproval.approvalTitle, s.toolsApproval.approvalTitle)
            assertNotEquals("$tag toolsApproval.memoryTitle", EnglishStrings.toolsApproval.memoryTitle, s.toolsApproval.memoryTitle)
            assertNotEquals("$tag settings.settingsTitle", EnglishStrings.settings.settingsTitle, s.settings.settingsTitle)
            assertNotEquals("$tag settings.save", EnglishStrings.settings.save, s.settings.save)
            assertNotEquals("$tag onboardingAbout.onboardingTitle", EnglishStrings.onboardingAbout.onboardingTitle, s.onboardingAbout.onboardingTitle)
            assertNotEquals("$tag onboardingAbout.getStarted", EnglishStrings.onboardingAbout.getStarted, s.onboardingAbout.getStarted)
            assertNotEquals("$tag runtime.retryAction", EnglishStrings.runtime.retryAction, s.runtime.retryAction)
            assertNotEquals("$tag runtime.errorTitleNetwork", EnglishStrings.runtime.errorTitleNetwork, s.runtime.errorTitleNetwork)
            assertNotEquals("$tag resilienceProvider.settingsSearchHint", EnglishStrings.resilienceProvider.settingsSearchHint, s.resilienceProvider.settingsSearchHint)
            assertNotEquals("$tag resilienceProvider.apiKeyRequiredToSend", EnglishStrings.resilienceProvider.apiKeyRequiredToSend, s.resilienceProvider.apiKeyRequiredToSend)
            assertNotEquals("$tag agentScreen.agentScreenTitle", EnglishStrings.agentScreen.agentScreenTitle, s.agentScreen.agentScreenTitle)
            assertNotEquals("$tag agentScreen.agentStartButton", EnglishStrings.agentScreen.agentStartButton, s.agentScreen.agentStartButton)
            assertNotEquals("$tag appBuilder.appBuilderBuildAction", EnglishStrings.appBuilder.appBuilderBuildAction, s.appBuilder.appBuilderBuildAction)
            assertNotEquals("$tag appBuilder.settingsAppAgentSubtitle", EnglishStrings.appBuilder.settingsAppAgentSubtitle, s.appBuilder.settingsAppAgentSubtitle)

            // Specifically guard Arabic's previously missing Video Agent strings & all others
            assertNotEquals("$tag videoAgent.videoAgentPickVideo", EnglishStrings.videoAgent.videoAgentPickVideo, s.videoAgent.videoAgentPickVideo)
            assertNotEquals("$tag videoAgent.videoAgentRenderMp4", EnglishStrings.videoAgent.videoAgentRenderMp4, s.videoAgent.videoAgentRenderMp4)
            assertNotEquals("$tag videoAgent.videoAgentAutoDucking", EnglishStrings.videoAgent.videoAgentAutoDucking, s.videoAgent.videoAgentAutoDucking)
            assertNotEquals("$tag videoAgent.agentsHubTitle", EnglishStrings.videoAgent.agentsHubTitle, s.videoAgent.agentsHubTitle)
            assertNotEquals("$tag videoAgent.agentsHubBackToHub", EnglishStrings.videoAgent.agentsHubBackToHub, s.videoAgent.agentsHubBackToHub)
            assertNotEquals("$tag videoAgent.videoAgentStatDuration", EnglishStrings.videoAgent.videoAgentStatDuration, s.videoAgent.videoAgentStatDuration)

            // Placeholders must remain intact across every language
            assertTrue("$tag toolsExecutedSummaryFormat {count}", s.resilienceProvider.toolsExecutedSummaryFormat.contains("{count}"))
            assertTrue("$tag toolsFailedCountSuffix {count}", s.resilienceProvider.toolsFailedCountSuffix.contains("{count}"))
            assertTrue("$tag taskLimitReachedNote {limit}", s.resilienceProvider.taskLimitReachedNote.contains("{limit}"))
            assertTrue("$tag agentActiveChatsCountFormat {count}", s.agentScreen.agentActiveChatsCountFormat.contains("{count}"))
            assertTrue("$tag appBuilderIconAddedFormat {xml}", s.appBuilder.appBuilderIconAddedFormat.contains("{xml}"))
            assertTrue("$tag appBuilderIconAddedFormat {java}", s.appBuilder.appBuilderIconAddedFormat.contains("{java}"))
        }
    }
}
