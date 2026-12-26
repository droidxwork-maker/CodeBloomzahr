package com.example.videoagent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoStudioScaleTests {

    @Test
    fun playbookLibraryAndMatrix_expandToMillionsOfValidCombinations() {
        val indexFile = File("src/main/assets/video_editing_playbooks/index.json")
        val matrixFile = File("src/main/assets/video_editing_playbooks/moments_and_profiles.json")
        assertTrue("index.json must exist", indexFile.exists())
        assertTrue("moments_and_profiles.json must exist", matrixFile.exists())

        val entries = VideoEditingPlaybookRepository.parseIndexJson(indexFile.readText(Charsets.UTF_8))
        val matrix = VideoEditingPlaybookRepository.parseMatrixJson(matrixFile.readText(Charsets.UTF_8))

        assertEquals("Expected 62 playbooks", 62, entries.size)
        assertEquals("Playbook IDs must be unique", 62, entries.map { it.id }.toSet().size)
        entries.forEach { entry ->
            val md = File("src/main/assets/video_editing_playbooks/${entry.id}.md")
            assertTrue("Missing markdown file for ${entry.id}", md.exists() && md.length() > 80L)
        }

        assertEquals("Expected 24 micro-moments", 24, matrix.moments.size)
        assertEquals("Expected 10 platform profiles", 10, matrix.platforms.size)
        assertEquals("Expected 8 cultural profiles", 8, matrix.cultures.size)

        val themeCount = VideoColorThemePreset.entries.count { it != VideoColorThemePreset.NONE }
        assertEquals("Expected 18 active color themes", 18, themeCount)

        val blueprint = VideoEditingPlaybookRepository.composeScenarioBlueprint(
            entries = entries,
            matrix = matrix,
            queryOrTranscript = "بررسي تخصصي قرارداد حقوقي در يوتيوب و مقایسه با دادگاه با صدای آرام",
            aspectRatioHint = "RATIO_16_9",
            detectedPeopleCount = 1,
            hasChartsOrNumbers = false,
            hasCodeOrScreen = false
        )
        assertTrue(
            "Combinatorial space must exceed 70,000, was ${blueprint.estimatedScenarioCombinations}",
            blueprint.estimatedScenarioCombinations > 70_000L
        )
        assertNotNull("Blueprint should resolve a platform", blueprint.platformProfile)
        assertNotNull("Blueprint should resolve a culture", blueprint.cultureProfile)
        assertTrue("Blueprint should include at least 1 micro-moment", blueprint.matchedMoments.isNotEmpty())
        val json = blueprint.toJson()
        assertTrue(json.has("estimated_scenario_combinations"))
        assertTrue(json.getLong("estimated_scenario_combinations") > 1_000_000L)
    }

    @Test
    fun normalizationAndWordBoundaryMatching_avoidsFalsePositives() {
        val norm = VideoEditingPlaybookRepository.normalizeForMatching("يُوتيوب و كَاربرد‌هوش")
        assertEquals("یوتیوب و کاربرد هوش", norm)

        val tokens = norm.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        assertTrue(VideoEditingPlaybookRepository.triggerMatches(norm, tokens, "یوتیوب"))
        assertTrue(VideoEditingPlaybookRepository.triggerMatches(norm, tokens, "هوش"))

        val trainNorm = VideoEditingPlaybookRepository.normalizeForMatching("The morning train stops early")
        val trainTokens = trainNorm.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        assertFalse("Short trigger 'ai' must NOT match 'train'", VideoEditingPlaybookRepository.triggerMatches(trainNorm, trainTokens, "ai"))
        assertFalse("Short trigger 'top' must NOT match 'stops'", VideoEditingPlaybookRepository.triggerMatches(trainNorm, trainTokens, "top"))
    }

    @Test
    fun all44ProceduralSfx_synthesizeFiniteBoundedPcm() {
        assertEquals(44, SfxType.entries.size)
        for (sfx in SfxType.entries) {
            val pcm = VideoSfxLibrary.synthesizeMono(sfx, 22_050)
            assertTrue("SFX ${sfx.name} produced empty PCM", pcm.isNotEmpty())
            var peak = 0f
            for (sample in pcm) {
                assertTrue("SFX ${sfx.name} produced non-finite sample", sample.isFinite())
                val absVal = kotlin.math.abs(sample)
                if (absVal > peak) peak = absVal
            }
            assertTrue("SFX ${sfx.name} produced silent PCM", peak > 0.01f)
            assertTrue("SFX ${sfx.name} clipped hard ($peak)", peak <= 1.05f)
        }
    }

    @Test
    fun allExpandedEnums_resolveAliasesAndExactCounts() {
        assertEquals(15, SubtitleStylePreset.entries.size)
        assertEquals(42, CalloutFrameStyle.entries.size)
        assertEquals(30, VfxEffectType.entries.size)
        assertEquals(25, TransitionType.entries.size)
        assertEquals(19, ChartType.entries.size)
        assertEquals(22, DrawOnShapeType.entries.size)
        assertEquals(15, KineticTextMode.entries.size)

        assertEquals(SubtitleStylePreset.BILINGUAL_STACK, SubtitleStylePreset.fromString("bilingual_stack"))
        assertEquals(SubtitleStylePreset.KARAOKE_SWEEP, SubtitleStylePreset.fromString("karaoke_sweep"))
        assertEquals(SubtitleStylePreset.BROADCAST_LOWER, SubtitleStylePreset.fromString("broadcast_lower"))

        assertEquals(CalloutFrameStyle.SOCIAL_COMMENT, CalloutFrameStyle.fromString("SOCIAL_COMMENT"))
        assertEquals(CalloutFrameStyle.COUPON_TICKET, CalloutFrameStyle.fromString("COUPON_TICKET"))
        assertEquals(CalloutFrameStyle.STAMP_VERDICT, CalloutFrameStyle.fromString("STAMP_VERDICT"))
        assertEquals(CalloutFrameStyle.REDACTED_BAR, CalloutFrameStyle.fromString("REDACTED_BAR"))

        assertEquals(ChartType.RADAR_SPIDER, ChartType.fromString("radar"))
        assertEquals(ChartType.STOPWATCH_RING, ChartType.fromString("stopwatch"))
        assertEquals(DrawOnShapeType.MAGNIFIER_LOUPE, DrawOnShapeType.fromString("loupe"))
        assertEquals(KineticTextMode.DUAL_LANG_STACK, KineticTextMode.fromString("bilingual"))
        assertEquals(TransitionType.TORN_PAPER_RIP, TransitionType.fromString("TORN_PAPER_RIP"))
        assertEquals(VfxEffectType.VHS_CRT_NOISE, VfxEffectType.fromString("VHS_CRT_NOISE"))
        assertEquals(VideoColorThemePreset.MEDICAL_CLEAN, VideoColorThemePreset.fromString("MEDICAL_CLEAN"))
        assertEquals(VideoColorThemePreset.TRUE_CRIME_NOIR, VideoColorThemePreset.fromString("TRUE_CRIME_NOIR"))
    }

    @Test
    fun all47Macros_areUniqueAndStudio16ExpandCleanly() {
        assertEquals(47, VideoEditMacros.AVAILABLE_MACRO_IDS.size)
        assertEquals(
            "Macro IDs must all be unique",
            47,
            VideoEditMacros.AVAILABLE_MACRO_IDS.toSet().size
        )
        assertEquals(47, VideoEditMacros.describeMacros().size)

        val payloads = listOf(
            JSONObject().put("macro", "social_comment_pop").put("text", "Great tip!").put("author", "@ali"),
            JSONObject().put("macro", "notification_drop").put("title", "New Alert").put("subtitle", "Check now"),
            JSONObject().put("macro", "chat_thread_reveal").put("incoming", "Hi?").put("outgoing", "Yes!"),
            JSONObject().put("macro", "search_bar_type").put("query", "best camera"),
            JSONObject().put("macro", "price_slash_offer").put("title", "$49").put("subtitle", "$99"),
            JSONObject().put("macro", "coupon_ticket_drop").put("code", "SAVE30"),
            JSONObject().put("macro", "star_review_badge").put("quote", "5/5 product"),
            JSONObject().put("macro", "poll_quiz_card").put("question", "A or B?"),
            JSONObject().put("macro", "polaroid_memory_drop").put("caption", "Summer 2024"),
            JSONObject().put("macro", "newspaper_headline_cutout").put("headline", "Breaking News"),
            JSONObject().put("macro", "stamp_verdict").put("verdict", "VERIFIED"),
            JSONObject().put("macro", "redacted_secret_reveal").put("title", "CLASSIFIED"),
            JSONObject().put("macro", "location_pin_drop").put("place", "Tehran"),
            JSONObject().put("macro", "stopwatch_challenge").put("title", "Sprint").put("seconds", 15),
            JSONObject().put("macro", "radar_skill_chart").put("title", "Specs"),
            JSONObject().put("macro", "dual_lang_quote").put("text", "Focus | تمرکز")
        )
        assertEquals(16, payloads.size)
        payloads.forEach { obj ->
            val id = obj.getString("macro")
            val res = VideoEditMacros.applyMacro(obj)
            assertNotNull("Macro $id returned null", res)
            assertEquals(id, res!!.macroId)
            val totalItems = res.callouts.size + res.charts.size + res.kineticTexts.size + res.vfx.size + res.sfx.size
            assertTrue("Macro $id produced zero timeline items", totalItems >= 2)
        }
    }

    @Test
    fun offlineVectorIconCatalog_has180UniqueIconsWithXmlFiles() {
        val catalogFile = File("src/main/assets/icon_catalog/catalog.json")
        assertTrue("icon_catalog/catalog.json must exist", catalogFile.exists())
        val root = JSONObject(catalogFile.readText(Charsets.UTF_8))
        val icons = root.getJSONArray("icons")
        assertEquals(180, root.getInt("count"))
        assertEquals(180, icons.length())

        val seenIds = mutableSetOf<String>()
        for (i in 0 until icons.length()) {
            val item = icons.getJSONObject(i)
            val id = item.getString("id")
            val fileName = item.getString("fileName")
            assertTrue("Duplicate icon id: $id", seenIds.add(id))
            val xmlFile = File("src/main/assets/icon_catalog/icons/$fileName")
            assertTrue("Missing vector XML for icon $id at $fileName", xmlFile.exists() && xmlFile.length() > 50L)
        }
    }

    @Test
    fun qualityEngineV2_flagsMoodConflictHighDensityAndBilingualSeparator() {
        val project = VideoTimelineProject(
            projectId = "proj_q2",
            conversationId = "conv_q2",
            colorTheme = VideoColorThemePreset.MEDICAL_CLEAN,
            sourceClip = VideoSourceClip(
                id = "c1",
                fileName = "sample.mp4",
                filePath = "/tmp/sample.mp4",
                durationMs = 12_000L,
                width = 1080,
                height = 1920
            ),
            textCallouts = listOf(
                TextCalloutItem(text = "Point 1", startMs = 0L, endMs = 2000L),
                TextCalloutItem(text = "Point 2", startMs = 2500L, endMs = 4500L),
                TextCalloutItem(text = "Point 3", startMs = 5000L, endMs = 7000L),
                TextCalloutItem(text = "Point 4", startMs = 7500L, endMs = 9500L)
            ),
            kineticTexts = listOf(
                KineticTextItem(
                    text = "No pipe separator here",
                    mode = KineticTextMode.DUAL_LANG_STACK,
                    startMs = 9600L,
                    endMs = 11_800L
                )
            ),
            sfxCues = listOf(
                SfxCueItem(type = SfxType.RECORD_SCRATCH, startMs = 1000L)
            )
        )

        val codes = VideoTimelineQualityChecks.auditTimeline(project).map { it.code }.toSet()
        assertTrue("Expected MOOD_STYLE_CONFLICT in $codes", "MOOD_STYLE_CONFLICT" in codes)
        assertTrue("Expected OVERLAY_DENSITY_HIGH in $codes", "OVERLAY_DENSITY_HIGH" in codes)
        assertTrue("Expected BILINGUAL_FORMAT_HINT in $codes", "BILINGUAL_FORMAT_HINT" in codes)
    }
}
