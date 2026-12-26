package com.example.videoagent

import org.json.JSONArray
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
class VideoMotionGraphicsTests {

    @Test
    fun catalogCounts_matchExpandedStudioSpec() {
        assertEquals(14, ChartType.entries.size)
        assertEquals(4, ChartCardStyle.entries.size)
        assertEquals(16, DrawOnShapeType.entries.size)
        assertEquals(11, KineticTextMode.entries.size)
        assertEquals(6, CalloutStateStamp.entries.size)
        assertEquals(28, CalloutFrameStyle.entries.size)
        assertEquals(18, AnimationPreset.entries.size)
        assertEquals(23, VfxEffectType.entries.size)
        assertEquals(8, CameraMoveType.entries.size)
        assertEquals(11, ColorFilterPreset.entries.size)
        assertEquals(29, SfxType.entries.size)
        assertEquals(29, VideoEditMacros.AVAILABLE_MACRO_IDS.size)
    }

    @Test
    fun timelineProject_jsonRoundTripPreservesChartsShapesKineticTextsAndStamps() {
        val callout = TextCalloutItem(
            text = "ریاضی",
            subtitle = "نیاز نیست",
            startMs = 1_000L,
            endMs = 4_500L,
            xFraction = 0.24f,
            yFraction = 0.36f,
            style = CalloutFrameStyle.GLASS_CARD.name,
            animation = AnimationPreset.SLIDE_RIGHT,
            stampType = CalloutStateStamp.REJECT_X,
            stampDelayMs = 1_500L,
            stampAtMs = 2_500L,
            stampColorHex = "#FF4757",
            dimOnStamp = true
        )
        val chart = AnimatedChartItem(
            chartType = ChartType.LINE_DECLINE,
            title = "نرخ دلار",
            subtitle = "روند نزولی",
            values = listOf(100.0, 92.0, 78.0, 61.0, 44.0),
            labels = listOf("Q1", "Q2", "Q3", "Q4", "Q5"),
            unitPrefix = "$",
            highlightText = "-56%",
            startMs = 2_000L,
            endMs = 6_000L,
            xFraction = 0.72f,
            yFraction = 0.38f,
            widthFraction = 0.38f,
            heightFraction = 0.24f,
            cardStyle = ChartCardStyle.GLASS
        )
        val shape = DrawOnShapeItem(
            shapeType = DrawOnShapeType.ARROW_CURVED,
            startMs = 1_200L,
            endMs = 3_400L,
            xFraction = 0.25f,
            yFraction = 0.30f,
            targetXFraction = 0.75f,
            targetYFraction = 0.50f,
            colorHex = "#00E5A3",
            drawDurationMs = 450L,
            label = "اینجا"
        )
        val kinetic = KineticTextItem(
            text = "هیچ محدودیتی وجود ندارد",
            mode = KineticTextMode.WORD_BY_WORD_POP,
            startMs = 500L,
            endMs = 3_200L,
            highlightWords = listOf("محدودیتی"),
            backdrop = KineticBackdropMode.GLASS_PILL,
            fontScale = 1.15f
        )

        val original = VideoTimelineProject(
            projectId = "vp_motion_1",
            conversationId = "conv_motion_1",
            sourceClip = VideoSourceClip(
                fileName = "explainer.mp4",
                filePath = "/tmp/explainer.mp4",
                durationMs = 12_000L,
                width = 1920,
                height = 1080,
                trimStartMs = 0L,
                trimEndMs = 12_000L
            ),
            textCallouts = listOf(callout),
            charts = listOf(chart),
            shapes = listOf(shape),
            kineticTexts = listOf(kinetic)
        )

        val restored = VideoTimelineProject.fromJsonString(original.toJsonString())
        assertNotNull(restored)
        restored!!
        assertEquals(1, restored.textCallouts.size)
        val rc = restored.textCallouts.single()
        assertEquals("ریاضی", rc.text)
        assertEquals(CalloutStateStamp.REJECT_X, rc.stampType)
        assertEquals(1_500L, rc.stampDelayMs)
        assertEquals(2_500L, rc.stampAtMs)
        assertEquals(2_500L, rc.resolvedStampTimeMs())
        assertEquals("#FF4757", rc.stampColorHex)
        assertTrue(rc.dimOnStamp)

        assertEquals(1, restored.charts.size)
        val rch = restored.charts.single()
        assertEquals(ChartType.LINE_DECLINE, rch.chartType)
        assertEquals("نرخ دلار", rch.title)
        assertEquals(listOf(100.0, 92.0, 78.0, 61.0, 44.0), rch.values)
        assertEquals(ChartCardStyle.GLASS, rch.cardStyle)
        assertEquals(ChartArrowDirection.DOWN, rch.resolvedArrowDirection())

        assertEquals(1, restored.shapes.size)
        val rs = restored.shapes.single()
        assertEquals(DrawOnShapeType.ARROW_CURVED, rs.shapeType)
        assertEquals(0.75f, rs.targetXFraction, 0.001f)
        assertEquals(0.50f, rs.targetYFraction, 0.001f)
        assertEquals("اینجا", rs.label)

        assertEquals(1, restored.kineticTexts.size)
        val rk = restored.kineticTexts.single()
        assertEquals(KineticTextMode.WORD_BY_WORD_POP, rk.mode)
        assertEquals(listOf("محدودیتی"), rk.highlightWords)
        assertEquals(KineticBackdropMode.GLASS_PILL, rk.backdrop)
    }

    @Test
    fun animatedChart_resolvesAutoArrowDirectionsCorrectly() {
        val rising = AnimatedChartItem(
            chartType = ChartType.LINE_TREND,
            values = listOf(10.0, 20.0, 35.0),
            startMs = 0L,
            endMs = 3_000L
        )
        assertEquals(ChartArrowDirection.UP, rising.resolvedArrowDirection())

        val falling = AnimatedChartItem(
            chartType = ChartType.CANDLE_PULSE,
            values = listOf(90.0, 75.0, 50.0),
            startMs = 0L,
            endMs = 3_000L
        )
        assertEquals(ChartArrowDirection.DOWN, falling.resolvedArrowDirection())

        val flat = AnimatedChartItem(
            chartType = ChartType.LINE_TREND,
            values = listOf(50.0, 50.5, 50.2),
            startMs = 0L,
            endMs = 3_000L
        )
        assertEquals(ChartArrowDirection.NONE, flat.resolvedArrowDirection())

        val explicitDecline = AnimatedChartItem(
            chartType = ChartType.LINE_DECLINE,
            values = listOf(10.0, 12.0),
            startMs = 0L,
            endMs = 3_000L
        )
        assertEquals(ChartArrowDirection.DOWN, explicitDecline.resolvedArrowDirection())
    }

    @Test
    fun macroMythBustCards_producesSymmetricGlassCardsWithDelayedRedXAndSyncedFade() {
        val args = JSONObject()
            .put("macro", "myth_bust_cards")
            .put("start_ms", 2_000L)
            .put("end_ms", 6_000L)
            .put("stamp_delay_ms", 1_500L)
            .put("labels", JSONArray(listOf("ریاضی", "زبان")))
        val res = VideoEditMacros.applyMacro(args)
        assertNotNull(res)
        val result = res!!
        assertEquals(2, result.callouts.size)
        assertEquals(2, result.sfx.size)

        val left = result.callouts[0]
        val right = result.callouts[1]
        assertEquals("ریاضی", left.text)
        assertEquals("زبان", right.text)
        assertEquals(CalloutFrameStyle.GLASS_CARD.name, left.style)
        assertEquals(CalloutFrameStyle.GLASS_CARD.name, right.style)
        assertEquals(CalloutStateStamp.REJECT_X, left.stampType)
        assertEquals(CalloutStateStamp.REJECT_X, right.stampType)
        assertTrue(left.dimOnStamp)
        assertTrue(right.dimOnStamp)
        assertTrue(left.xFraction < 0.5f)
        assertTrue(right.xFraction > 0.5f)
        assertEquals(3_500L, left.stampAtMs)
        assertEquals(3_590L, right.stampAtMs)
        assertEquals(6_000L, left.endMs)
        assertEquals(6_000L, right.endMs)
    }

    @Test
    fun macroExtendedSuite_buildsExpectedMultiLayerOutputs() {
        val chartRes = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "market_trend_chart")
                .put("chart_type", "LINE_DECLINE")
                .put("title", "دلار")
                .put("start_ms", 1_000L)
                .put("end_ms", 5_000L)
                .put("values", JSONArray(listOf(100, 88, 72, 55)))
        )!!
        assertEquals(1, chartRes.charts.size)
        assertEquals(ChartArrowDirection.DOWN, chartRes.charts.single().resolvedArrowDirection())
        assertTrue(chartRes.sfx.any { it.type == SfxType.MARKER_WRITE })
        assertTrue(chartRes.sfx.any { it.type == SfxType.SUB_DROP })

        val kinRes = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "kinetic_statement")
                .put("text", "هوش مصنوعی آینده است")
                .put("mode", "WORD_SLIDE_UP")
                .put("start_ms", 1_000L)
                .put("end_ms", 3_500L)
        )!!
        assertEquals(1, kinRes.kineticTexts.size)
        assertEquals(KineticTextMode.WORD_SLIDE_UP, kinRes.kineticTexts.single().mode)
        assertEquals(listOf(1_000L to 3_500L), kinRes.omitSubtitleRanges)

        val soloRes = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "solo_word_slam")
                .put("text", "شروع کن همین حالا")
                .put("start_ms", 0L)
                .put("end_ms", 2_400L)
        )!!
        assertEquals(KineticTextMode.WORD_BY_WORD_SOLO, soloRes.kineticTexts.single().mode)

        val proCon = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "pro_con_split")
                .put("pro_label", "سریع")
                .put("con_label", "پرهزینه")
                .put("start_ms", 1_000L)
                .put("end_ms", 4_500L)
        )!!
        assertEquals(CalloutStateStamp.APPROVE_CHECK, proCon.callouts[0].stampType)
        assertEquals(CalloutStateStamp.REJECT_X, proCon.callouts[1].stampType)

        val epic = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "epic_drop_impact")
                .put("title", "لحظه بزرگ")
                .put("start_ms", 5_000L)
                .put("end_ms", 8_000L)
        )!!
        assertEquals(1, epic.kineticTexts.size)
        assertTrue(epic.vfx.any { it.effectType == VfxEffectType.IMPACT_SHOCKWAVE })
        assertTrue(epic.vfx.any { it.effectType == VfxEffectType.EMBERS_RISE })
        assertTrue(epic.cameraMoves.isNotEmpty())

        val arrow = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "callout_arrow_link")
                .put("start_ms", 500L)
                .put("end_ms", 2_500L)
                .put("label", "این بخش")
        )!!
        assertEquals(DrawOnShapeType.ARROW_CURVED, arrow.shapes.single().shapeType)
        assertEquals(1, arrow.callouts.size)

        val checklist = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "checklist_reveal")
                .put("start_ms", 1_000L)
                .put("end_ms", 5_000L)
                .put("items", JSONArray(listOf("قدم اول", "قدم دوم", "قدم سوم")))
        )!!
        assertEquals(3, checklist.callouts.size)
        assertTrue(checklist.callouts.all { it.stampType == CalloutStateStamp.APPROVE_CHECK })

        val focus = VideoEditMacros.applyMacro(
            JSONObject()
                .put("macro", "circle_focus_callout")
                .put("start_ms", 2_000L)
                .put("end_ms", 4_500L)
                .put("title", "نکته مهم")
        )!!
        assertEquals(DrawOnShapeType.CIRCLE_LOOP, focus.shapes.single().shapeType)
        assertTrue(focus.vfx.any { it.effectType == VfxEffectType.SPOTLIGHT_DIM })
    }

    @Test
    fun layoutSolver_keepsPairsAndChartsSafeAndAvoidsFaceAndOverlays() {
        val face = NormalizedFaceBox(left = 0.36f, top = 0.28f, right = 0.64f, bottom = 0.72f)

        val landscapePair = VideoLayoutSolver.suggestSymmetricPair(face, AspectRatioPreset.LANDSCAPE_16_9)
        assertTrue(landscapePair.left.xFraction < face.left)
        assertTrue(landscapePair.right.xFraction > face.right)

        val portraitPair = VideoLayoutSolver.suggestSymmetricPair(face, AspectRatioPreset.PORTRAIT_9_16)
        assertTrue(portraitPair.left.xFraction in 0.12f..0.88f)
        assertTrue(portraitPair.right.xFraction in 0.12f..0.88f)
        assertTrue(portraitPair.right.yFraction in 0.11f..0.84f)

        val chartLandscape = VideoLayoutSolver.suggestSideChartAnchor(face, AspectRatioPreset.LANDSCAPE_16_9, "RIGHT")
        assertTrue(chartLandscape.xFraction > face.right)

        val clampedBottomRightPortrait = VideoLayoutSolver.clampToSafeZone(0.98f, 0.95f, AspectRatioPreset.PORTRAIT_9_16)
        assertTrue(clampedBottomRightPortrait.first <= 0.82f)
        assertTrue(clampedBottomRightPortrait.second <= 0.84f)

        val existingChart = AnimatedChartItem(
            startMs = 1_000L,
            endMs = 4_000L,
            xFraction = 0.50f,
            yFraction = 0.36f,
            widthFraction = 0.40f,
            heightFraction = 0.24f
        )
        val nudgedY = VideoLayoutSolver.resolveNonOverlappingY(
            candidateX = 0.50f,
            candidateY = 0.36f,
            startMs = 1_200L,
            endMs = 3_500L,
            existingCallouts = emptyList(),
            existingCharts = listOf(existingChart),
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9
        )
        assertFalse(kotlin.math.abs(nudgedY - 0.36f) < 0.05f)
    }

    @Test
    fun qualityAudit_flagsChartOverlapAndStaticQuoteOveruse() {
        val project = VideoTimelineProject(
            projectId = "vp_audit",
            conversationId = "conv_audit",
            sourceClip = VideoSourceClip(
                fileName = "v.mp4",
                filePath = "/tmp/v.mp4",
                durationMs = 15_000L,
                width = 1920,
                height = 1080,
                trimStartMs = 0L,
                trimEndMs = 15_000L
            ),
            textCallouts = listOf(
                TextCalloutItem(text = "Q1", startMs = 0L, endMs = 3_000L, xFraction = 0.72f, yFraction = 0.36f, style = CalloutFrameStyle.QUOTE_FRAME.name),
                TextCalloutItem(text = "Q2", startMs = 4_000L, endMs = 7_000L, xFraction = 0.28f, yFraction = 0.36f, style = CalloutFrameStyle.QUOTE_FRAME.name),
                TextCalloutItem(text = "Q3", startMs = 8_000L, endMs = 11_000L, xFraction = 0.50f, yFraction = 0.24f, style = CalloutFrameStyle.QUOTE_FRAME.name)
            ),
            charts = listOf(
                AnimatedChartItem(
                    chartType = ChartType.LINE_DECLINE,
                    title = "Drop",
                    startMs = 500L,
                    endMs = 3_500L,
                    xFraction = 0.72f,
                    yFraction = 0.36f,
                    widthFraction = 0.36f,
                    heightFraction = 0.24f
                )
            )
        )

        val issues = VideoTimelineQualityChecks.auditTimeline(project)
        assertTrue(issues.any { it.code == "CHART_CALLOUT_OVERLAP" })
        assertTrue(issues.any { it.code == "STATIC_QUOTE_OVERUSE" })
    }

    @Test
    fun playbookIndex_everyEntryHasMatchingMarkdownFile() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = VideoEditingPlaybookRepository(context.assets)
        val repoIndex = repo.listPlaybooks()
        assertEquals(27, repoIndex.size)
        val dir = File("src/main/assets/video_editing_playbooks")
        assertTrue("Playbooks dir missing at ${dir.absolutePath}", dir.isDirectory)
        val indexFile = File(dir, "index.json")
        val json = JSONObject(indexFile.readText(Charsets.UTF_8))
        assertEquals("5.0", json.getString("version"))
        val arr = json.getJSONArray("playbooks")
        assertEquals(27, arr.length())
        for (i in 0 until arr.length()) {
            val id = arr.getJSONObject(i).getString("id")
            val mdFile = File(dir, "$id.md")
            assertTrue("Missing playbook file for id=$id", mdFile.isFile && mdFile.length() > 50L)
            val content = repo.readPlaybookMarkdown(id)
            assertTrue("Empty playbook read for id=$id", !content.isNullOrBlank())
        }
    }
}
