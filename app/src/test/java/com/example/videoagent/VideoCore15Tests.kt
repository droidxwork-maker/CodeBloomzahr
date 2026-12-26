package com.example.videoagent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoCore15Tests {

    @Test
    fun versionAndJsonRoundTrip_preserveAllCore15Fields() {
        assertEquals("1.5 core", VIDEO_AGENT_VERSION)

        val clip = VideoSourceClip(
            fileName = "hybrid_tutorial.mp4",
            filePath = "/tmp/hybrid_tutorial.mp4",
            durationMs = 20_000L,
            width = 1080,
            height = 1920,
            trimStartMs = 0L,
            trimEndMs = 20_000L
        )
        val project = VideoTimelineProject(
            projectId = "vp_core15",
            conversationId = "conv_core15",
            sourceClip = clip,
            contentKind = VideoContentKind.HYBRID,
            sceneModeSegments = listOf(
                SceneModeSegment(0L, 8_000L, VideoContentKind.TALKING_HEAD, 0.92f, "Speaker intro"),
                SceneModeSegment(8_000L, 20_000L, VideoContentKind.SCREEN_RECORD_2D, 0.88f, "App settings walkthrough")
            ),
            freezeFrames = listOf(
                FreezeFrameSegment(
                    id = "frz_tap1",
                    atMs = 10_500L,
                    durationMs = 1_800L,
                    audioMode = FreezeAudioMode.KEEP_VOICE_RUNNING,
                    zoomToRect = NormalizedFaceBox(0.2f, 0.4f, 0.8f, 0.55f),
                    spotlightRect = NormalizedFaceBox(0.2f, 0.4f, 0.8f, 0.55f),
                    spotlightDimAlpha = 0.60f,
                    label = "تنظیمات",
                    tapMs = 10_800L
                )
            ),
            spotlights = listOf(
                SpotlightOverlayItem(
                    id = "spt_1",
                    startMs = 10_500L,
                    endMs = 12_300L,
                    targetRect = NormalizedFaceBox(0.2f, 0.4f, 0.8f, 0.55f),
                    dimAlpha = 0.52f,
                    pulseBorder = true,
                    borderHex = "#FFD43B",
                    anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                )
            ),
            kineticTexts = listOf(
                KineticTextItem(
                    text = "گودزیلا",
                    mode = KineticTextMode.LIQUID_GLASS_HERO,
                    startMs = 1_200L,
                    endMs = 3_800L,
                    depthLayer = OverlayDepthLayer.BEHIND_SUBJECT,
                    fontScale = 1.25f
                ),
                KineticTextItem(
                    text = "بهترین در تاریخ",
                    mode = KineticTextMode.TORN_PAPER_CUTOUT,
                    startMs = 4_000L,
                    endMs = 6_400L,
                    rotationDegrees = -4.2f,
                    paperColorHex = "#F6F1E5",
                    tapeEnabled = true,
                    stopMotionBoil = true
                )
            ),
            textCallouts = listOf(
                TextCalloutItem(
                    text = "نکته مهم",
                    startMs = 2_000L,
                    endMs = 4_500L,
                    style = CalloutFrameStyle.TORN_PAPER_NOTE.name,
                    depthLayer = OverlayDepthLayer.FOREGROUND,
                    rotationDegrees = 3.5f,
                    stopMotionBoil = true
                )
            ),
            imageOverlays = listOf(
                ImageOverlayItem(
                    imagePath = "/tmp/badge.png",
                    startMs = 1_000L,
                    endMs = 3_000L,
                    depthLayer = OverlayDepthLayer.BEHIND_SUBJECT
                )
            ),
            shapes = listOf(
                DrawOnShapeItem(
                    shapeType = DrawOnShapeType.POINTER_CLICK_ARROW,
                    startMs = 10_700L,
                    endMs = 12_100L,
                    xFraction = 0.25f,
                    yFraction = 0.30f,
                    targetXFraction = 0.50f,
                    targetYFraction = 0.48f,
                    depthLayer = OverlayDepthLayer.FOREGROUND,
                    anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                )
            )
        )

        assertTrue(project.hasAnyBehindSubjectOverlay())
        val restored = VideoTimelineProject.fromJsonString(project.toJsonString())
        assertNotNull(restored)
        restored!!
        assertEquals(VIDEO_AGENT_VERSION, restored.agentVersion)
        assertEquals(VideoContentKind.HYBRID, restored.contentKind)
        assertEquals(2, restored.sceneModeSegments.size)
        assertEquals(VideoContentKind.SCREEN_RECORD_2D, restored.sceneModeSegments[1].mode)
        assertEquals(1, restored.freezeFrames.size)
        assertEquals(FreezeAudioMode.KEEP_VOICE_RUNNING, restored.freezeFrames[0].audioMode)
        assertEquals(10_800L, restored.freezeFrames[0].tapMs)
        assertEquals(1, restored.spotlights.size)
        assertEquals(OverlayDepthLayer.BEHIND_SUBJECT, restored.kineticTexts[0].depthLayer)
        assertEquals(-4.2f, restored.kineticTexts[1].rotationDegrees, 0.01f)
        assertTrue(restored.kineticTexts[1].tapeEnabled)
        assertTrue(restored.kineticTexts[1].stopMotionBoil)
        assertEquals(3.5f, restored.textCallouts[0].rotationDegrees, 0.01f)
        assertTrue(restored.textCallouts[0].stopMotionBoil)
        assertEquals(OverlayDepthLayer.BEHIND_SUBJECT, restored.imageOverlays[0].depthLayer)
    }

    @Test
    fun buildPlaybackSlices_splitsAroundFreezeFrameAndAccountsForCuts() {
        val project = VideoTimelineProject(
            projectId = "vp_freeze_slices",
            conversationId = "conv_freeze_slices",
            sourceClip = VideoSourceClip(
                fileName = "tut.mp4",
                filePath = "/tmp/tut.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 10_000L
            ),
            cuts = listOf(CutRange(startMs = 1_000L, endMs = 2_000L, reason = "silence")),
            freezeFrames = listOf(
                FreezeFrameSegment(id = "f1", atMs = 5_000L, durationMs = 1_500L)
            )
        )

        val slices = project.buildPlaybackSlices()
        val freezeSlice = slices.firstOrNull { it.isFreezeFrame && it.freezeFrame?.id == "f1" }
        assertNotNull(freezeSlice)
        freezeSlice!!
        assertEquals(5_000L, freezeSlice.sourceStartMs)
        assertEquals(5_000L, freezeSlice.sourceEndMs)
        // 0..1000 (1000ms) + 2000..5000 (3000ms) = 4000ms before freeze slice
        assertEquals(4_000L, freezeSlice.outputStartMs)
        assertEquals(5_500L, freezeSlice.outputEndMs)
        // Total = 10000 - 1000 cut + 1500 freeze = 10500ms
        assertEquals(10_500L, project.computeOutputDurationMs())

        val win = project.findFreezeOutputWindow("f1")
        assertNotNull(win)
        assertEquals(4_000L, win!!.startMs)
        assertEquals(5_500L, win.endMs)
    }

    @Test
    fun core15Macros_generateDepthGlassPaperAndTutorialFreezeOutputs() {
        val glass = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "behind_subject_glass_title")
                .put("title", "گودزیلا")
                .put("start_ms", 1_000L)
                .put("end_ms", 3_500L)
        )!!
        assertEquals(OverlayDepthLayer.BEHIND_SUBJECT, glass.kineticTexts.single().depthLayer)
        assertEquals(KineticTextMode.LIQUID_GLASS_HERO, glass.kineticTexts.single().mode)

        val paper = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "paper_stack_dual")
                .put("first_text", "بهترین")
                .put("second_text", "در تاریخ")
                .put("start_ms", 3_500L)
                .put("end_ms", 6_500L)
        )!!
        assertEquals(2, paper.kineticTexts.size)
        assertTrue(paper.kineticTexts.all { it.mode == KineticTextMode.TORN_PAPER_CUTOUT && it.stopMotionBoil })
        assertTrue(paper.kineticTexts[0].rotationDegrees < 0f)
        assertTrue(paper.kineticTexts[1].rotationDegrees > 0f)

        val tut = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "tutorial_freeze_spotlight")
                .put("at_ms", 4_200L)
                .put("tap_ms", 4_500L)
                .put("duration_ms", 1_600L)
                .put("audio_mode", "KEEP_VOICE_RUNNING")
                .put("label", "Settings")
        )!!
        assertEquals(1, tut.freezeFrames.size)
        assertEquals(FreezeAudioMode.KEEP_VOICE_RUNNING, tut.freezeFrames.single().audioMode)
        assertTrue(tut.shapes.any { it.shapeType == DrawOnShapeType.RECTANGLE_BOX })
        assertTrue(tut.shapes.any { it.shapeType == DrawOnShapeType.POINTER_CLICK_ARROW })
        assertTrue(tut.shapes.any { it.shapeType == DrawOnShapeType.TAP_RIPPLE })

        val note = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "editorial_callout_paper")
                .put("title", "نکته")
                .put("start_ms", 1_000L)
                .put("end_ms", 3_000L)
        )!!
        assertEquals(CalloutFrameStyle.TORN_PAPER_NOTE.name, note.callouts.single().style)
        assertTrue(note.callouts.single().stopMotionBoil)
    }

    @Test
    fun visionPrompt_uiTutorialModeIncludesGroundingAndFreezeInstructions() {
        val prompt = VideoVisionGridHelpers.buildStructuredVisionPrompt(
            userFocusQuestion = "Highlight Settings button before user taps it",
            transcriptContext = "وارد تنظیمات بشید",
            timestampsMs = listOf(1_000L, 2_000L, 3_000L),
            mode = "UI_TUTORIAL"
        )
        assertTrue(prompt.contains("ui_targets"))
        assertTrue(prompt.contains("pre_tap_ms"))
        assertTrue(prompt.contains("PAUSE_AUDIO"))
        assertTrue(prompt.contains("KEEP_VOICE_RUNNING"))
    }

    @Test
    fun qualityAudit_flagsAllFourCore15Warnings() {
        val project = VideoTimelineProject(
            projectId = "vp_q15",
            conversationId = "conv_q15",
            sourceClip = VideoSourceClip(
                fileName = "mix.mp4",
                filePath = "/tmp/mix.mp4",
                durationMs = 30_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 30_000L
            ),
            freezeFrames = listOf(
                FreezeFrameSegment(id = "f_empty", atMs = 5_000L, durationMs = 1_500L, tapMs = 5_020L)
            ),
            knownFaceBoxes = listOf(
                TimedFaceBox(0L, 10_000L, NormalizedFaceBox(0.30f, 0.25f, 0.70f, 0.65f))
            ),
            kineticTexts = listOf(
                KineticTextItem(
                    text = "Title",
                    mode = KineticTextMode.LIQUID_GLASS_HERO,
                    startMs = 1_000L,
                    endMs = 3_500L,
                    yFraction = 0.45f,
                    fontScale = 0.85f,
                    depthLayer = OverlayDepthLayer.BEHIND_SUBJECT
                ),
                KineticTextItem(text = "1", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 2_000L, endMs = 4_000L),
                KineticTextItem(text = "2", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 5_000L, endMs = 7_000L),
                KineticTextItem(text = "3", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 8_000L, endMs = 10_000L),
                KineticTextItem(text = "4", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 11_000L, endMs = 13_000L),
                KineticTextItem(text = "5", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 14_000L, endMs = 16_000L)
            )
        )

        val issues = VideoTimelineQualityChecks.auditTimeline(project).map { it.code }.toSet()
        assertTrue("Expected FREEZE_WITHOUT_CALLOUT in $issues", "FREEZE_WITHOUT_CALLOUT" in issues)
        assertTrue("Expected CALLOUT_TOO_CLOSE_TO_TAP in $issues", "CALLOUT_TOO_CLOSE_TO_TAP" in issues)
        assertTrue("Expected BEHIND_TEXT_LOW_READABILITY in $issues", "BEHIND_TEXT_LOW_READABILITY" in issues)
        assertTrue("Expected PAPER_STYLE_OVERUSE in $issues", "PAPER_STYLE_OVERUSE" in issues)
    }

    @Test
    fun planOrigAudioSlices_keepVoiceRunningNeverDuplicatesOrOverlapsAcrossComplexEdits() {
        val sampleRate = 1000 // 1 frame == 1 ms for exact assertions
        val origFrames = 10_000L

        // Case 1: Normal -> KEEP_VOICE_RUNNING freeze -> Normal (contiguous source)
        val projectSingle = VideoTimelineProject(
            projectId = "vp_audio_single",
            conversationId = "conv_audio_single",
            sourceClip = VideoSourceClip(
                fileName = "a.mp4",
                filePath = "/tmp/a.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 10_000L
            ),
            freezeFrames = listOf(
                FreezeFrameSegment(
                    id = "f1",
                    atMs = 4_000L,
                    durationMs = 1_500L,
                    audioMode = FreezeAudioMode.KEEP_VOICE_RUNNING
                )
            )
        )
        val slicesSingle = projectSingle.buildPlaybackSlices()
        val plansSingle = VideoAudioStreaming.planOrigAudioSlices(slicesSingle, sampleRate, origFrames)
        assertEquals(3, plansSingle.size)
        // Slice 0: [0..4000]
        assertTrue(plansSingle[0].readsOrig)
        assertEquals(0L, plansSingle[0].readStartFrame)
        assertEquals(4_000L, plansSingle[0].readEndFrame)
        // Freeze slice 1: continues seamlessly [4000..5500]
        assertTrue(plansSingle[1].readsOrig)
        assertEquals(4_000L, plansSingle[1].readStartFrame)
        assertEquals(5_500L, plansSingle[1].readEndFrame)
        // Slice 2: skips already-played 4000..5500 and plays [5500..10000]
        assertTrue(plansSingle[2].readsOrig)
        assertEquals(5_500L, plansSingle[2].readStartFrame)
        assertEquals(10_000L, plansSingle[2].readEndFrame)

        // Case 2: Double KEEP_VOICE_RUNNING freeze + cut + speed segment
        val projectDouble = projectSingle.copy(
            cuts = listOf(CutRange(startMs = 1_000L, endMs = 2_000L, reason = "um")),
            speedSegments = listOf(SpeedSegment(startMs = 7_500L, endMs = 9_500L, speed = 1.5f)),
            freezeFrames = listOf(
                FreezeFrameSegment(
                    id = "f1",
                    atMs = 4_000L,
                    durationMs = 1_500L,
                    audioMode = FreezeAudioMode.KEEP_VOICE_RUNNING
                ),
                FreezeFrameSegment(
                    id = "f2",
                    atMs = 5_000L,
                    durationMs = 1_200L,
                    audioMode = FreezeAudioMode.KEEP_VOICE_RUNNING
                )
            )
        )
        val slicesDouble = projectDouble.buildPlaybackSlices()
        val plansDouble = VideoAudioStreaming.planOrigAudioSlices(slicesDouble, sampleRate, origFrames)
        var maxEnd = 0L
        for (plan in plansDouble) {
            if (!plan.readsOrig) continue
            assertTrue("Audio readStartFrame ${plan.readStartFrame} went backwards below $maxEnd", plan.readStartFrame >= maxEnd)
            assertTrue("Audio readEndFrame ${plan.readEndFrame} exceeded origFrames $origFrames", plan.readEndFrame <= origFrames)
            assertTrue(plan.readEndFrame > plan.readStartFrame)
            maxEnd = plan.readEndFrame
        }

        // Case 3: PAUSE_AUDIO freeze mutes original audio cleanly and resumes at freeze.atMs
        val projectPause = projectSingle.copy(
            freezeFrames = listOf(
                FreezeFrameSegment(
                    id = "fp",
                    atMs = 4_000L,
                    durationMs = 1_500L,
                    audioMode = FreezeAudioMode.PAUSE_AUDIO
                )
            )
        )
        val slicesPause = projectPause.buildPlaybackSlices()
        val plansPause = VideoAudioStreaming.planOrigAudioSlices(slicesPause, sampleRate, origFrames)
        assertTrue(plansPause[0].readsOrig)
        assertEquals(0L, plansPause[0].readStartFrame)
        assertEquals(4_000L, plansPause[0].readEndFrame)
        assertTrue(!plansPause[1].readsOrig)
        assertTrue(plansPause[2].readsOrig)
        assertEquals(4_000L, plansPause[2].readStartFrame)
        assertEquals(10_000L, plansPause[2].readEndFrame)

        // Case 4: KEEP_VOICE_RUNNING near EOF clamps cleanly to origFramesCount
        val projectEof = projectSingle.copy(
            freezeFrames = listOf(
                FreezeFrameSegment(
                    id = "f_eof",
                    atMs = 9_500L,
                    durationMs = 1_500L,
                    audioMode = FreezeAudioMode.KEEP_VOICE_RUNNING
                )
            )
        )
        val slicesEof = projectEof.buildPlaybackSlices()
        val plansEof = VideoAudioStreaming.planOrigAudioSlices(slicesEof, sampleRate, origFrames)
        val eofFreezePlan = plansEof.zip(slicesEof).first { it.second.isFreezeFrame }.first
        assertEquals(9_500L, eofFreezePlan.readStartFrame)
        assertEquals(10_000L, eofFreezePlan.readEndFrame)
    }

    @Test
    fun mapOutputMsToSourceMs_holdsFreezeTimestampConstantly() {
        val project = VideoTimelineProject(
            projectId = "vp_map_freeze",
            conversationId = "conv_map_freeze",
            sourceClip = VideoSourceClip(
                fileName = "tut.mp4",
                filePath = "/tmp/tut.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 10_000L
            ),
            cuts = listOf(CutRange(startMs = 1_000L, endMs = 2_000L)),
            freezeFrames = listOf(FreezeFrameSegment(id = "f1", atMs = 5_000L, durationMs = 2_000L))
        )
        // Output freeze window is [4000..6000], all timestamps inside must map strictly to source 5000ms
        assertEquals(5_000L, project.mapOutputMsToSourceMs(4_000L))
        assertEquals(5_000L, project.mapOutputMsToSourceMs(4_950L))
        assertEquals(5_000L, project.mapOutputMsToSourceMs(5_999L))
        // Immediately after freeze window resumes at 5000ms+
        assertEquals(5_100L, project.mapOutputMsToSourceMs(6_100L))
    }

    @Test
    fun buildPlaybackSlices_includesFreezeAtTrimEndAndFiltersTooShortFreeze() {
        val project = VideoTimelineProject(
            projectId = "vp_frz_bounds",
            conversationId = "conv_frz_bounds",
            sourceClip = VideoSourceClip(
                fileName = "b.mp4",
                filePath = "/tmp/b.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 8_000L
            ),
            freezeFrames = listOf(
                FreezeFrameSegment(id = "short_frz", atMs = 3_000L, durationMs = 300L),
                FreezeFrameSegment(id = "end_frz", atMs = 8_000L, durationMs = 1_200L)
            )
        )
        val freezeSlices = project.buildPlaybackSlices().filter { it.isFreezeFrame }
        assertEquals(1, freezeSlices.size)
        assertEquals("end_frz", freezeSlices[0].freezeFrame?.id)
        assertEquals(8_000L, freezeSlices[0].outputStartMs)
        assertEquals(9_200L, freezeSlices[0].outputEndMs)
        assertEquals(9_200L, project.computeOutputDurationMs())
        assertEquals(listOf(ResolvedInterval(8_000L, 9_200L)), project.pauseFreezeOutputWindows(project.buildPlaybackSlices()))
    }

    @Test
    fun evaluateFreezeZoomPose_clampsPanWithinBoundsAndStartsEndsNeutral() {
        val cornerRect = NormalizedFaceBox(0.0f, 0.0f, 0.12f, 0.12f)
        val startPose = evaluateFreezeZoomPose(cornerRect, localMs = 0L, durationMs = 2_000L)
        assertEquals(1.0f, startPose.scale, 0.001f)
        assertEquals(0.0f, startPose.offsetXFraction, 0.001f)
        assertEquals(0.0f, startPose.offsetYFraction, 0.001f)

        val endPose = evaluateFreezeZoomPose(cornerRect, localMs = 2_000L, durationMs = 2_000L)
        assertEquals(1.0f, endPose.scale, 0.001f)
        assertEquals(0.0f, endPose.offsetXFraction, 0.001f)
        assertEquals(0.0f, endPose.offsetYFraction, 0.001f)

        for (step in 0..20) {
            val tMs = step * 100L
            val pose = evaluateFreezeZoomPose(cornerRect, localMs = tMs, durationMs = 2_000L, maxZoomAdd = 0.16f)
            assertTrue("Scale out of range: ${pose.scale}", pose.scale in 1.0f..1.1601f)
            val maxPan = 0.5f * (pose.scale - 1f) + 0.0001f
            assertTrue("offsetXFraction ${pose.offsetXFraction} exceeds maxPan $maxPan", kotlin.math.abs(pose.offsetXFraction) <= maxPan)
            assertTrue("offsetYFraction ${pose.offsetYFraction} exceeds maxPan $maxPan", kotlin.math.abs(pose.offsetYFraction) <= maxPan)
        }

        val midPose = evaluateFreezeZoomPose(cornerRect, localMs = 1_000L, durationMs = 2_000L, maxZoomAdd = 0.16f)
        assertTrue("Expected zoom at midpoint, got ${midPose.scale}", midPose.scale > 1.15f)
    }

    @Test
    fun qualityAudit_resolvesSourceAndOutputTimeSpacesAndUsesEditedDuration() {
        val project = VideoTimelineProject(
            projectId = "vp_qa_space",
            conversationId = "conv_qa_space",
            sourceClip = VideoSourceClip(
                fileName = "qa.mp4",
                filePath = "/tmp/qa.mp4",
                durationMs = 60_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 45_000L
            ),
            // Cut 0..5s so output duration is 40s (<= 45s) while raw source duration is 60s (> 45s),
            // and SOURCE_TIME 8s..10s maps to OUTPUT_TIME 3s..5s.
            cuts = listOf(CutRange(startMs = 0L, endMs = 5_000L)),
            knownFaceBoxes = listOf(
                TimedFaceBox(8_000L, 10_000L, NormalizedFaceBox(0.25f, 0.25f, 0.75f, 0.75f))
            ),
            textCallouts = listOf(
                TextCalloutItem(
                    text = "Non-overlapping in output",
                    startMs = 8_000L,
                    endMs = 10_000L,
                    yFraction = 0.50f,
                    anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                )
            ),
            // 5 paper items in 40s edited output (<= 45s) => should flag PAPER_STYLE_OVERUSE even though raw source is 60s
            kineticTexts = listOf(
                KineticTextItem(text = "1", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 0L, endMs = 2_000L),
                KineticTextItem(text = "2", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 3_000L, endMs = 5_000L),
                KineticTextItem(text = "3", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 6_000L, endMs = 8_000L),
                KineticTextItem(text = "4", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 11_000L, endMs = 13_000L),
                KineticTextItem(text = "5", mode = KineticTextMode.TORN_PAPER_CUTOUT, startMs = 14_000L, endMs = 16_000L)
            )
        )
        val noOverlapIssues = VideoTimelineQualityChecks.auditTimeline(project).map { it.code }.toSet()
        assertTrue("Unexpected FACE_OVERLAP when intervals don't overlap in output time: $noOverlapIssues", "FACE_OVERLAP" !in noOverlapIssues)
        assertTrue("Expected PAPER_STYLE_OVERUSE based on 40s edited output duration: $noOverlapIssues", "PAPER_STYLE_OVERUSE" in noOverlapIssues)

        // Now place callout at OUTPUT_TIME 3s..5s (which equals SOURCE_TIME 8s..10s face box)
        val overlappingProject = project.copy(
            textCallouts = listOf(
                TextCalloutItem(
                    text = "Overlaps face in output",
                    startMs = 3_000L,
                    endMs = 5_000L,
                    yFraction = 0.50f,
                    anchorSpace = TimelineAnchorSpace.OUTPUT_TIME
                )
            )
        )
        val overlapIssues = VideoTimelineQualityChecks.auditTimeline(overlappingProject).map { it.code }.toSet()
        assertTrue("Expected FACE_OVERLAP when output windows coincide: $overlapIssues", "FACE_OVERLAP" in overlapIssues)
    }

    @Test
    fun rotatePopAnimation_appliesRotationOnEntryAndSettlesToZero() {
        val renderer = VideoGraphicsRenderer()
        val entry = renderer.computeAnimationTransform(
            ms = 60L,
            startMs = 0L,
            endMs = 2_000L,
            anim = AnimationPreset.ROTATE_POP
        )
        val settled = renderer.computeAnimationTransform(
            ms = 1_000L,
            startMs = 0L,
            endMs = 2_000L,
            anim = AnimationPreset.ROTATE_POP
        )
        assertTrue("Expected non-zero rotation during ROTATE_POP entry, got ${entry.rotationDegrees}", kotlin.math.abs(entry.rotationDegrees) > 0.5f)
        assertEquals(0.0f, settled.rotationDegrees, 0.01f)
    }

    @Test
    fun workspaceSummary_exposesCore15CountsAndMetadata() {
        val summary = VideoWorkspaceSummary(
            conversationId = "conv_1",
            hasSourceVideo = true,
            sourceFileName = "demo.mp4",
            outputDurationMs = 12_000L,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            cutsCount = 1,
            subtitlesCount = 4,
            textCalloutsCount = 2,
            iconOverlaysCount = 0,
            shapesCount = 3,
            cameraMovesCount = 1,
            chartsCount = 0,
            kineticTextsCount = 2,
            imageOverlaysCount = 0,
            sfxCuesCount = 2,
            vfxOverlaysCount = 1,
            agentVersion = VIDEO_AGENT_VERSION,
            contentKind = VideoContentKind.HYBRID,
            sceneModeSegmentsCount = 2,
            freezeFramesCount = 1,
            spotlightsCount = 1
        )
        assertEquals("1.5 core", summary.agentVersion)
        assertEquals(VideoContentKind.HYBRID, summary.contentKind)
        assertEquals(2, summary.sceneModeSegmentsCount)
        assertEquals(1, summary.freezeFramesCount)
        assertEquals(1, summary.spotlightsCount)
    }
}
