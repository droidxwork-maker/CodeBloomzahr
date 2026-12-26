package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoAgentProUpgradesTests {

    @Test
    fun entityMemory_mergesDeduplicatesGatesConfidenceAndRoundTrips() {
        val window1 = JSONObject()
            .put(
                "recognized_people", JSONArray()
                    .put(
                        JSONObject()
                            .put("name", "Sam Altman")
                            .put("role_or_title", "CEO of OpenAI")
                            .put("is_famous", true)
                            .put("confidence", 0.91)
                            .put("face_box", JSONObject().put("left", 0.3).put("top", 0.1).put("right", 0.7).put("bottom", 0.5))
                    )
                    .put(
                        JSONObject()
                            .put("name", "Blurry Guest")
                            .put("role_or_title", "Speaker")
                            .put("is_famous", false)
                            .put("confidence", 0.48)
                    )
                    .put(JSONObject().put("name", "Unknown").put("confidence", 0.99))
            )
            .put(
                "visible_entities", JSONArray()
                    .put(JSONObject().put("name", "iPhone").put("category", "product").put("confidence", 0.85))
            )
            .put(
                "emotion_energy", JSONObject()
                    .put("emotion", "excited")
                    .put("energy_level", 0.82)
                    .put("note", "strong opening hook")
            )
            .put(
                "visible_text", JSONArray()
                    .put(JSONObject().put("text", "Subscribe").put("role", "cta"))
            )
            .put(
                "lighting_and_contrast", JSONObject()
                    .put("mood", "dark_studio")
                    .put("suggested_text_tone", "LIGHT")
                    .put("needs_scrim", false)
            )

        val mem1 = VideoEntityMemory().mergeFromVisionJson(window1, 1000L, 4500L)
        assertEquals(2, mem1.recognizedPeople.size) // "Unknown" filtered out
        assertEquals(1, mem1.confidentPeople().size) // Only Sam Altman >= 0.75
        assertEquals("Sam Altman", mem1.confidentPeople().first().name)
        assertEquals(1, mem1.visibleEntities.size)
        assertEquals(1, mem1.emotionCues.size)
        assertEquals(1, mem1.visibleTexts.size)
        assertEquals("LIGHT", mem1.lightingProfile?.suggestedTextTone)

        // Merge second window seeing same person with slightly lower confidence -> keeps max confidence & expands span
        val window2 = JSONObject()
            .put(
                "recognized_people", JSONArray()
                    .put(JSONObject().put("name", "sam altman").put("confidence", 0.82))
            )
        val mem2 = mem1.mergeFromVisionJson(window2, 6000L, 9500L)
        assertEquals(2, mem2.recognizedPeople.size)
        val sam = mem2.recognizedPeople.first { it.normalizedKey() == "sam altman" }
        assertEquals(0.91f, sam.confidence, 0.001f)
        assertEquals(1000L, sam.firstSeenMs)
        assertEquals(9500L, sam.lastSeenMs)

        // peopleNeedingIntro excludes already-introduced person
        val existingCallouts = listOf(
            TextCalloutItem(
                text = "Sam Altman",
                subtitle = "CEO",
                startMs = 1000L,
                endMs = 4000L,
                style = CalloutFrameStyle.PERSON_INTRO.name
            )
        )
        assertTrue(mem2.peopleNeedingIntro(existingCallouts).isEmpty())

        // Prompt continuity context contains recognized name
        assertTrue(mem2.formatForPromptContext().contains("Sam Altman"))

        // Round-trip through VideoTimelineProject JSON
        val project = VideoTimelineProject(
            projectId = "p_ent",
            conversationId = "c_ent",
            entityMemory = mem2,
            knownFaceBoxes = listOf(TimedFaceBox(0L, 4000L, NormalizedFaceBox(0.3f, 0.1f, 0.7f, 0.5f)))
        )
        val restored = VideoTimelineProject.fromJsonString(project.toJsonString())
        assertNotNull(restored)
        assertEquals(2, restored!!.entityMemory.recognizedPeople.size)
        assertEquals(1, restored.knownFaceBoxes.size)
        assertEquals("dark_studio", restored.entityMemory.lightingProfile?.mood)
    }

    @Test
    fun visionPrompt_includesEntityRulesAndContinuityContext() {
        val prompt = VideoVisionGridHelpers.buildStructuredVisionPrompt(
            userFocusQuestion = "Who is speaking?",
            transcriptContext = "Welcome to the keynote.",
            timestampsMs = listOf(1000L, 2500L),
            mode = "VIDEO_WINDOW",
            knownEntitiesContext = "Previously identified people: Ada Lovelace (Pioneer) [conf=0.90]"
        )
        assertTrue(prompt.contains("recognized_people"))
        assertTrue(prompt.contains("0.75"))
        assertTrue(prompt.contains("visible_entities"))
        assertTrue(prompt.contains("lighting_and_contrast"))
        assertTrue(prompt.contains("Ada Lovelace"))
    }

    @Test
    fun proMacros_allSixExpandCleanly() {
        val specs = listOf(
            JSONObject().put("macro", "person_intro_card").put("start_ms", 1000L).put("end_ms", 4200L).put("name", "Ali").put("role", "Host"),
            JSONObject().put("macro", "source_citation_pill").put("start_ms", 2000L).put("end_ms", 5000L).put("source", "Nature 2025"),
            JSONObject().put("macro", "before_after_split").put("start_ms", 3000L).put("end_ms", 6500L).put("before_label", "Old").put("after_label", "New"),
            JSONObject().put("macro", "news_ticker_bar").put("start_ms", 4000L).put("end_ms", 7500L).put("headline", "Breaking update"),
            JSONObject().put("macro", "podcast_waveform_quote").put("start_ms", 5000L).put("end_ms", 8500L).put("quote", "Focus beats luck"),
            JSONObject().put("macro", "chapter_step_indicator").put("start_ms", 6000L).put("end_ms", 9000L).put("step_number", "2").put("total_steps", "5").put("title", "Lighting")
        )
        specs.forEach { obj ->
            val res = VideoEditMacros.applyMacro(obj)
            assertNotNull("Expected macro ${obj.getString("macro")} to expand", res)
            assertTrue("Expected at least one callout for ${obj.getString("macro")}", res!!.callouts.isNotEmpty())
        }
        val personRes = VideoEditMacros.applyMacro(specs[0])!!
        assertEquals(CalloutFrameStyle.PERSON_INTRO, personRes.callouts.first().frameStyle)
        val tickerRes = VideoEditMacros.applyMacro(specs[3])!!
        assertEquals(CalloutFrameStyle.NEWS_TICKER, tickerRes.callouts.first().frameStyle)
        assertTrue(tickerRes.omitSubtitleRanges.isNotEmpty())
        val waveRes = VideoEditMacros.applyMacro(specs[4])!!
        assertEquals(CalloutFrameStyle.WAVEFORM_QUOTE, waveRes.callouts.first().frameStyle)
    }

    @Test
    fun newEnumsSfxSynthesisAndOverlayFields_roundTripProperly() {
        // Every SFX synthesizes non-empty bounded PCM without exceptions
        for (type in SfxType.entries) {
            val samples = VideoSfxLibrary.synthesizeMono(type, 16_000)
            assertTrue("Empty synth for $type", samples.isNotEmpty())
            assertTrue("Out-of-range sample in $type", samples.all { it.isFinite() && it in -1.2f..1.2f })
        }

        // Alias resolution checks
        assertEquals(ChartType.FUNNEL_CHART, ChartType.fromString("pipeline"))
        assertEquals(ChartType.PIE_BREAKDOWN, ChartType.fromString("pie_chart"))
        assertEquals(ChartType.HORIZONTAL_TIMELINE, ChartType.fromString("roadmap"))
        assertEquals(ChartType.SCORECARD_TABLE, ChartType.fromString("specs"))
        assertEquals(CameraMoveType.SNAP_CRASH_ZOOM, CameraMoveType.fromString("crash_zoom"))
        assertEquals(CameraMoveType.HANDHELD_DRIFT, CameraMoveType.fromString("handheld"))
        assertEquals(CameraMoveType.DUTCH_TILT, CameraMoveType.fromString("tilt"))
        assertEquals(ColorFilterPreset.TEAL_ORANGE_CINEMA, ColorFilterPreset.fromString("teal_orange"))
        assertEquals(VfxEffectType.FILM_SCRATCH_DUST, VfxEffectType.fromString("old_film"))

        // Camera move evaluators stay finite and bounded
        val camPose = evaluateCameraMoveAt(
            CameraMoveItem(type = CameraMoveType.SNAP_CRASH_ZOOM, startMs = 0L, endMs = 1000L, zoomAmount = 1.25f),
            timelineMs = 120L,
            resolvedStartMs = 0L,
            resolvedEndMs = 1000L
        )
        assertTrue(camPose.scale > 1.1f)

        // New ImageOverlayItem & ProgressBarConfig JSON round-trip
        val img = ImageOverlayItem(
            imagePath = "/tmp/avatar.png",
            startMs = 0L,
            endMs = 2000L,
            borderHex = "#FFD43B",
            borderWidthFraction = 0.012f,
            circleCrop = true,
            kenBurnsEnabled = true,
            shadowEnabled = false
        )
        val parsedImg = ImageOverlayItem.fromJson(img.toJson())
        assertEquals("#FFD43B", parsedImg.borderHex)
        assertTrue(parsedImg.circleCrop)
        assertTrue(parsedImg.kenBurnsEnabled)
        assertFalse(parsedImg.shadowEnabled)

        val pb = ProgressBarConfig(enabled = true, segmentedChapters = 5, showStepLabel = true)
        val parsedPb = ProgressBarConfig.fromJson(pb.toJson())
        assertEquals(5, parsedPb.segmentedChapters)
        assertTrue(parsedPb.showStepLabel)
    }

    @Test
    fun audioSignalHelpers_estimatesBpmAndEnergySegments() {
        // Generate synthetic rhythmic 120 BPM RMS pulses (every 500ms = 10 windows of 50ms)
        val windows = (0 until 120).map { idx ->
            val ts = idx * 50L
            val rms = if (idx % 10 == 0) 0.45f else 0.08f
            ts to rms
        }
        val avg = windows.map { it.second }.average().toFloat()
        val (bpm, beats, segments) = VideoAudioSignalHelpers.computeEnergyProfileAndBpm(
            windowRmsList = windows,
            windowMs = 50L,
            avgRms = avg,
            totalDurationMs = 6000L
        )
        assertTrue("Expected non-empty beat list", beats.size >= 5)
        assertTrue("Expected BPM near 120, got $bpm", bpm in 110..130)
        assertTrue("Expected energy segments", segments.isNotEmpty())
    }

    @Test
    fun qualityChecks_flagReadTimeRepetitionFaceOverlapDuplicateIntroAndContrast() {
        val face = TimedFaceBox(0L, 6000L, NormalizedFaceBox(0.35f, 0.25f, 0.65f, 0.60f))
        val project = VideoTimelineProject(
            projectId = "p_qa",
            conversationId = "c_qa",
            textCallouts = listOf(
                // Too short for 7 words (needs >= 3145ms) AND overlaps face
                TextCalloutItem(
                    text = "این یک متن نسبتا طولانی برای تست است",
                    startMs = 500L,
                    endMs = 1500L,
                    xFraction = 0.50f,
                    yFraction = 0.40f
                ),
                // Duplicate PERSON_INTRO cards
                TextCalloutItem(text = "Elon Musk", startMs = 1000L, endMs = 4500L, xFraction = 0.2f, yFraction = 0.78f, style = CalloutFrameStyle.PERSON_INTRO.name),
                TextCalloutItem(text = "elon musk", startMs = 5500L, endMs = 9000L, xFraction = 0.2f, yFraction = 0.78f, style = CalloutFrameStyle.PERSON_INTRO.name)
            ),
            transitions = listOf(
                TransitionCueItem(type = TransitionType.WHIP_PAN_LEFT, atMs = 2000L),
                TransitionCueItem(type = TransitionType.WHIP_PAN_LEFT, atMs = 8000L),
                TransitionCueItem(type = TransitionType.WHIP_PAN_LEFT, atMs = 14000L)
            ),
            colorTheme = VideoColorThemePreset.MINIMAL_CLEAN, // pale accent #F8FAFC
            entityMemory = VideoEntityMemory(
                lightingProfile = LightingContrastProfile(mood = "bright_day", suggestedTextTone = "DARK", needsScrim = true)
            ),
            knownFaceBoxes = listOf(face)
        )

        val codes = VideoTimelineQualityChecks.auditTimeline(project).map { it.code }.toSet()
        assertTrue("Expected READ_TIME_TOO_SHORT in $codes", "READ_TIME_TOO_SHORT" in codes)
        assertTrue("Expected FACE_OVERLAP in $codes", "FACE_OVERLAP" in codes)
        assertTrue("Expected DUPLICATE_PERSON_INTRO in $codes", "DUPLICATE_PERSON_INTRO" in codes)
        assertTrue("Expected REPETITIVE_EFFECT_OR_MACRO in $codes", "REPETITIVE_EFFECT_OR_MACRO" in codes)
        assertTrue("Expected LOW_LIGHTING_CONTRAST in $codes", "LOW_LIGHTING_CONTRAST" in codes)

        assertNull(VideoColorHarmony.estimateLumaContrastWarnings("#111827", LightingContrastProfile("bright", "DARK", false)))
    }

    @Test
    fun playbookIndexAndRecommender_loadsAll25EntriesAndAvoidsConflicts() {
        val indexFile = File("src/main/assets/video_editing_playbooks/index.json")
        assertTrue("index.json should exist at ${indexFile.absolutePath}", indexFile.exists())
        val entries = VideoEditingPlaybookRepository.parseIndexJson(indexFile.readText(Charsets.UTF_8))
        assertEquals(27, entries.size)
        entries.forEach { entry ->
            val mdFile = File("src/main/assets/video_editing_playbooks/${entry.id}.md")
            assertTrue("Missing markdown for playbook ${entry.id}", mdFile.exists())
        }

        val recs = VideoEditingPlaybookRepository.scorePlaybooks(
            entries = entries,
            queryOrTranscript = "مصاحبه با یک فرد مشهور و بررسی تاریخچه در پادکست دو نفره",
            detectedPeopleCount = 2,
            hasChartsOrNumbers = false,
            hasCodeOrScreen = false,
            maxResults = 4
        )
        val ids = recs.map { it.entry.id }
        assertTrue("Should recommend celebrity_biography_interview, got $ids", "celebrity_biography_interview" in ids)
        assertTrue("Should recommend multi_speaker_podcast, got $ids", "multi_speaker_podcast" in ids)
        assertFalse("Should avoid conflicting comedy_punchline, got $ids", "comedy_punchline" in ids)
    }
}
