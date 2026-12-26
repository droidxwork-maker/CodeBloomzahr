package com.example

import androidx.compose.ui.unit.dp
import com.example.ai.models.CapabilityRegistry
import com.example.ai.models.CapabilitySupport
import com.example.ai.models.CustomApiProtocol
import com.example.ai.models.ProviderType
import com.example.ai.models.UnifiedToolCall
import com.example.ai.models.UnifiedToolSchema
import com.example.ai.providers.ImageServiceProtocolHelpers
import com.example.ai.providers.ImageServiceType
import com.example.ai.providers.SttProtocolHelpers
import com.example.ai.providers.SttSegment
import com.example.ai.providers.SttWord
import com.example.localization.ArabicStrings
import com.example.localization.ChineseStrings
import com.example.localization.EnglishStrings
import com.example.localization.FrenchStrings
import com.example.localization.HindiStrings
import com.example.localization.PersianStrings
import com.example.localization.PortugueseStrings
import com.example.localization.SpanishStrings
import com.example.planning.LOAD_TOOLS_TOOL_ID
import com.example.planning.LazyToolDiscovery
import com.example.planning.StageTaskLimitHelper
import com.example.planning.ToolCatalogEntry
import com.example.planning.resolveOrchestratorToolRouting
import com.example.research.HtmlResearchParser
import com.example.research.ResearchStatus
import com.example.security.SecurityGuards
import com.example.settings.AgentSettingsState
import com.example.settings.SettingsPreferencesRepository
import com.example.tool.engine.RiskLevel
import com.example.tool.impl.ChainOp
import com.example.tool.impl.TextStreamProcessors
import com.example.tool.impl.VIDEO_AGENT_ALLOWED_TOOL_IDS
import com.example.tool.impl.VIDEO_AGENT_ONLY_TOOL_IDS
import com.example.tool.impl.classifyTerminalCommandRisk
import com.example.tool.impl.evaluateJqQuery
import com.example.tool.impl.expandCommandSubstitutions
import com.example.tool.impl.matchesGlob
import com.example.tool.impl.parseShellChains
import com.example.tool.impl.splitRawCommandChains
import com.example.ui.components.MdBlock
import com.example.ui.components.TableAlignment
import com.example.ui.components.computeIndicatorTarget
import com.example.ui.components.computeRtlScrollTarget
import com.example.ui.components.computeTableColumnWidths
import com.example.ui.components.formatLanguageDisplayName
import com.example.ui.components.parseMarkdownBlocks
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.VazirmatnFontFamily
import com.example.ui.theme.buildAgentTypography
import com.example.videoagent.AnimatedCounterItem
import com.example.videoagent.AnimationPreset
import com.example.videoagent.AspectRatioPreset
import com.example.videoagent.AudioMixConfig
import com.example.videoagent.CameraMoveItem
import com.example.videoagent.CameraMoveType
import com.example.videoagent.CutRange
import com.example.videoagent.IconBackdropShape
import com.example.videoagent.IconOverlayItem
import com.example.videoagent.NormalizedPoint
import com.example.videoagent.OverlayKeyframe
import com.example.videoagent.PoseFrameAnalysis
import com.example.videoagent.ProgressBarConfig
import com.example.videoagent.SfxCueItem
import com.example.videoagent.SfxType
import com.example.videoagent.SpeedSegment
import com.example.videoagent.VfxEffectType
import com.example.videoagent.VfxOverlayItem
import com.example.videoagent.VideoColorHarmony
import com.example.videoagent.VideoColorThemePreset
import com.example.videoagent.VideoEditMacros
import com.example.videoagent.VideoSfxLibrary
import com.example.videoagent.VideoTimelineQualityChecks
import com.example.videoagent.evaluateCameraMoveAt
import com.example.videoagent.interpolateKeyframes
import com.example.videoagent.SubtitleSegment
import com.example.videoagent.SubtitleStylePreset
import com.example.videoagent.SubtitleTimingHelpers
import com.example.videoagent.SubtitleWordTiming
import com.example.videoagent.TextCalloutItem
import com.example.videoagent.TimelineAnchorSpace
import com.example.videoagent.TimelineSegmentSlice
import com.example.videoagent.VideoAudioSignalHelpers
import com.example.videoagent.VideoAudioStreaming
import com.example.videoagent.VideoSourceClip
import com.example.videoagent.VideoTimelineProject
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Test

/**
 * Local JVM unit tests for app settings, RTL tab geometry, Markdown layout, Grounding routing, and Terminal sandbox.
 */
class ExampleUnitTest {
    @Test
    fun terminalParser_handlesQuotesChainsPipesRedirectsAndEnv() {
        val chains = parseShellChains(
            raw = """curl -s -H "Accept: application/json" https://api.github.com/zen | grep -i "keep" > ${'$'}STORAGE/Download/zen.txt && sha256sum ${'$'}STORAGE/Download/zen.txt""",
            env = mapOf("STORAGE" to "/storage/emulated/0")
        )
        assertEquals(2, chains.size)
        assertEquals(ChainOp.NONE, chains[0].chainOp)
        assertEquals(2, chains[0].stages.size)
        assertEquals(listOf("curl", "-s", "-H", "Accept: application/json", "https://api.github.com/zen"), chains[0].stages[0].args)
        assertEquals(listOf("grep", "-i", "keep"), chains[0].stages[1].args)
        assertEquals("/storage/emulated/0/Download/zen.txt", chains[0].redirect?.path)
        assertFalse(chains[0].redirect?.append ?: true)

        assertEquals(ChainOp.AND, chains[1].chainOp)
        assertEquals(listOf("sha256sum", "/storage/emulated/0/Download/zen.txt"), chains[1].stages[0].args)
    }

    @Test
    fun terminalRiskClassifier_differentiatesReadNetworkWriteAndDestructive() {
        assertEquals(RiskLevel.READ_ONLY, classifyTerminalCommandRisk("pwd && ls -la ~/downloads | grep json"))
        assertEquals(RiskLevel.LOW_RISK, classifyTerminalCommandRisk("ping -c 3 1.1.1.1 && curl -I https://api.github.com"))
        assertEquals(RiskLevel.MEDIUM_RISK, classifyTerminalCommandRisk("curl -L -o /storage/emulated/0/Download/data.json https://example.com/data.json"))
        assertEquals(RiskLevel.MEDIUM_RISK, classifyTerminalCommandRisk("echo hello >> notes.txt"))
        assertEquals(RiskLevel.DESTRUCTIVE, classifyTerminalCommandRisk("mkdir -p tmp && rm -r tmp"))
    }

    @Test
    fun terminalJqAndSecurity_extractsNestedJsonAndBlocksExecutableArtifacts() {
        val sampleJson = """{"status":"ok","items":[{"name":"first"},{"name":"second","count":42}]}"""
        assertEquals("second", evaluateJqQuery(sampleJson, ".items[1].name").getOrThrow())
        assertEquals("42", evaluateJqQuery(sampleJson, ".items[1].count").getOrThrow())
        assertEquals("2", evaluateJqQuery(sampleJson, ".items.length").getOrThrow())

        assertTrue(SecurityGuards.isDisallowedExecutableArtifact("plugin.dex"))
        assertTrue(SecurityGuards.isDisallowedExecutableArtifact("libnative.so"))
        assertTrue(SecurityGuards.isDisallowedExecutableArtifact("module.jar"))
        assertFalse(SecurityGuards.isDisallowedExecutableArtifact("/storage/emulated/0/Download/report.pdf"))
        assertFalse(SecurityGuards.isDisallowedExecutableArtifact("dataset.json"))
    }
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun googleSearchGrounding_isEnabledByDefault() {
        val defaultSettings = com.example.settings.AgentSettingsState()
        assertTrue(defaultSettings.googleSearchGroundingEnabled)
    }

    @Test
    fun groundingRouting_keepsDeviceToolsAndGoogleSearchTogetherWhenSupported() {
        val schemas = listOf(
            UnifiedToolSchema("google_web_search", "Live search", JSONObject()),
            UnifiedToolSchema("search_files", "Search files", JSONObject()),
            UnifiedToolSchema("get_battery_status", "Battery info", JSONObject())
        )

        // With Grounding ON on Gemini: uses google_web_search + all device tools, with native flag false (no 400 collision)
        val groundingOn = resolveOrchestratorToolRouting(
            allSchemas = schemas,
            supportsToolCalling = CapabilitySupport.SUPPORTED,
            supportsGoogleSearchGrounding = true,
            googleSearchRequested = true
        )
        assertFalse(groundingOn.useNativeGoogleSearch)
        assertEquals(
            listOf("google_web_search", "search_files", "get_battery_status"),
            groundingOn.callableSchemas.map { it.toolId }
        )

        // With Grounding OFF: strips google_web_search while retaining all local device tools
        val groundingOff = resolveOrchestratorToolRouting(
            allSchemas = schemas,
            supportsToolCalling = CapabilitySupport.SUPPORTED,
            supportsGoogleSearchGrounding = true,
            googleSearchRequested = false
        )
        assertFalse(groundingOff.useNativeGoogleSearch)
        assertEquals(
            listOf("search_files", "get_battery_status"),
            groundingOff.callableSchemas.map { it.toolId }
        )

        // On non-Gemini providers without Grounding: strips google_web_search and keeps device tools
        val nonGemini = resolveOrchestratorToolRouting(
            allSchemas = schemas,
            supportsToolCalling = CapabilitySupport.SUPPORTED,
            supportsGoogleSearchGrounding = false,
            googleSearchRequested = true
        )
        assertFalse(nonGemini.useNativeGoogleSearch)
        assertEquals(
            listOf("search_files", "get_battery_status"),
            nonGemini.callableSchemas.map { it.toolId }
        )

        // When all function tools are disabled and Grounding is ON: falls back cleanly to native Google Search
        val toolsDisabledFallback = resolveOrchestratorToolRouting(
            allSchemas = emptyList(),
            supportsToolCalling = CapabilitySupport.SUPPORTED,
            supportsGoogleSearchGrounding = true,
            googleSearchRequested = true
        )
        assertTrue(toolsDisabledFallback.callableSchemas.isEmpty())
        assertTrue(toolsDisabledFallback.useNativeGoogleSearch)
    }

    @Test
    fun capabilityRegistry_routesGeminiAndOpenAiWithLocalToolsCorrectly() {
        val geminiCaps = CapabilityRegistry.resolve(ProviderType.GEMINI_KEY, "gemini-2.5-flash")
        val openAiCaps = CapabilityRegistry.resolve(ProviderType.OPENAI, "gpt-4o")
        val schemas = listOf(
            UnifiedToolSchema("google_web_search", "Live search", JSONObject()),
            UnifiedToolSchema("list_files", "List files", JSONObject())
        )

        val geminiRouting = resolveOrchestratorToolRouting(
            allSchemas = schemas,
            supportsToolCalling = geminiCaps.supportsToolCalling,
            supportsGoogleSearchGrounding = geminiCaps.supportsGoogleSearchGrounding,
            googleSearchRequested = true
        )
        assertTrue(geminiCaps.supportsGoogleSearchGrounding)
        assertFalse(geminiRouting.useNativeGoogleSearch)
        assertEquals(listOf("google_web_search", "list_files"), geminiRouting.callableSchemas.map { it.toolId })

        val openAiRouting = resolveOrchestratorToolRouting(
            allSchemas = schemas,
            supportsToolCalling = openAiCaps.supportsToolCalling,
            supportsGoogleSearchGrounding = openAiCaps.supportsGoogleSearchGrounding,
            googleSearchRequested = true
        )
        assertFalse(openAiCaps.supportsGoogleSearchGrounding)
        assertFalse(openAiRouting.useNativeGoogleSearch)
        assertEquals(listOf("list_files"), openAiRouting.callableSchemas.map { it.toolId })
    }

    @Test
    fun rtlTabIndicator_movesLeftWhenAdvancingFromTab0ToTab1() {
        // In RTL with total width 1000px and 2 tabs: Tab 0 sits on right [500..1000], Tab 1 sits on left [0..500]
        val tab0Indicator = computeIndicatorTarget(
            selectedTabIndex = 0,
            tabRect = 500f to 500f,
            labelWidthPx = 180f,
            minPillWidthPx = 28f,
            extraLabelPadPx = 14f,
            edgeMarginPx = 16f
        )!!
        val tab1Indicator = computeIndicatorTarget(
            selectedTabIndex = 1,
            tabRect = 0f to 500f,
            labelWidthPx = 200f,
            minPillWidthPx = 28f,
            extraLabelPadPx = 14f,
            edgeMarginPx = 16f
        )!!

        // Tab 0 center is at 750px, Tab 1 center is at 250px -> physical X strictly decreases (moves left)
        assertTrue(tab1Indicator.pillLeftPx < tab0Indicator.pillLeftPx)
        val tab0Center = tab0Indicator.pillLeftPx + tab0Indicator.pillWidthPx / 2f
        val tab1Center = tab1Indicator.pillLeftPx + tab1Indicator.pillWidthPx / 2f
        assertEquals(750f, tab0Center, 0.5f)
        assertEquals(250f, tab1Center, 0.5f)
    }

    @Test
    fun rtlScrollableTabCentering_scrollsLeftAsIndexIncreases() {
        // Viewport = 400px, total scrollable content = 1000px (maxScroll = 600px)
        // RTL Tab 0 on far right [750..1000] -> scroll ~ 0; Tab 3 on far left [0..250] -> scroll ~ 600
        val scrollToTab0 = computeRtlScrollTarget(
            tabLeftPx = 750f,
            tabWidthPx = 250f,
            viewportWidthPx = 400f,
            contentWidthPx = 1000f,
            maxScrollPx = 600,
            isRtl = true
        )
        val scrollToTab3 = computeRtlScrollTarget(
            tabLeftPx = 0f,
            tabWidthPx = 250f,
            viewportWidthPx = 400f,
            contentWidthPx = 1000f,
            maxScrollPx = 600,
            isRtl = true
        )
        assertEquals(0, scrollToTab0)
        assertEquals(600, scrollToTab3)
    }

    @Test
    fun markdownParser_parsesCodeLanguageTablesAlignmentsAndBlockquotes() {
        val sample = """
            # Title

            > First line
            > Second line

            ```kt
            fun greet() = "hi"
            ```

            | Engine | License | Stars | Notes | Extra |
            | :--- | :---: | ---: | :--- | :--- |
            | **Godot** | MIT | 90k | Open \| Engine | Ready |
            | Blender | GPL | 13k | Modeling | Active |

            - [x] Verified task
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        val quote = blocks.filterIsInstance<MdBlock.BlockQuote>().single()
        assertEquals("First line\nSecond line", quote.text)

        val code = blocks.filterIsInstance<MdBlock.CodeBlock>().single()
        assertEquals("KOTLIN", formatLanguageDisplayName(code.language))
        assertEquals("fun greet() = \"hi\"", code.code)
        assertTrue(code.isClosed)

        val table = blocks.filterIsInstance<MdBlock.TableBlock>().single()
        assertEquals(listOf("Engine", "License", "Stars", "Notes", "Extra"), table.headers)
        assertEquals(
            listOf(
                TableAlignment.START,
                TableAlignment.CENTER,
                TableAlignment.END,
                TableAlignment.START,
                TableAlignment.START
            ),
            table.alignments
        )
        assertEquals("Open | Engine", table.rows[0][3])

        val wideWidths = computeTableColumnWidths(table.headers, table.rows, availableWidth = 300.dp)
        val totalWideWidth = wideWidths.fold(0.dp) { acc, w -> acc + w }
        // 5 columns exceed 300.dp viewport so horizontal scrolling engages
        assertTrue(totalWideWidth > 300.dp)

        val task = blocks.filterIsInstance<MdBlock.TaskItem>().single()
        assertTrue(task.checked)
        assertEquals("Verified task", task.text)
    }

    @Test
    fun htmlResearchParser_unwrapsUrlsDecodesEntitiesAndExtractsTablesWithoutWebView() {
        val ddgHref = "https://duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Fhome.html&amp;rut=123"
        assertEquals("https://kotlinlang.org/docs/home.html", HtmlResearchParser.unwrapSearchRedirectUrl(ddgHref))

        // Base64 URL-safe of "https://example.org/guide" is aHR0cHM6Ly9leGFtcGxlLm9yZy9ndWlkZQ
        val bingHref = "https://www.bing.com/ck/a?!&&p=123&u=a1aHR0cHM6Ly9leGFtcGxlLm9yZy9ndWlkZQ&ntb=1"
        assertEquals("https://example.org/guide", HtmlResearchParser.unwrapSearchRedirectUrl(bingHref))

        val html = """
            <html>
              <head><title>Android &amp; Kotlin &#8212; Docs</title><script>var secretToken="bad";</script></head>
              <body>
                <main>
                  <h1>Overview</h1>
                  <p>Kotlin is a concise multiplatform language &mdash; widely used on Android.</p>
                  <table>
                    <tr><th>Library</th><th>Purpose</th></tr>
                    <tr><td>OkHttp</td><td>HTTPS networking</td></tr>
                  </table>
                </main>
              </body>
            </html>
        """.trimIndent()

        val page = HtmlResearchParser.parsePageHtml(html, "https://kotlinlang.org", "https://kotlinlang.org/docs")
        assertEquals(ResearchStatus.SUCCESS, page.status)
        assertEquals("Android & Kotlin — Docs", page.title)
        assertEquals(listOf("Overview"), page.headings)
        assertTrue(page.mainText.contains("Kotlin is a concise multiplatform language"))
        assertFalse(page.mainText.contains("secretToken"))
        assertTrue(page.tablesJson.contains("OkHttp"))
        assertTrue(page.tablesJson.contains("HTTPS networking"))
    }

    @Test
    fun terminalAdvancedShell_substitutionsGlobsAndRiskClassification() {
        val rawChains = splitRawCommandChains("export TAG=\$(echo v2 && echo ok) && echo '\$(not_expanded)' ; ls *.txt")
        assertEquals(3, rawChains.size)
        assertEquals(ChainOp.NONE, rawChains[0].first)
        assertEquals(ChainOp.AND, rawChains[1].first)
        assertEquals(ChainOp.ALWAYS, rawChains[2].first)

        val expanded = expandCommandSubstitutions("file-\$(date +%F) literal '\$(keep_me)'") { cmd ->
            if (cmd == "date +%F") "2026-12-12\n" else "unexpected"
        }
        assertEquals("file-2026-12-12 literal '\$(keep_me)'", expanded)

        assertTrue(matchesGlob("report-2026.json", "report-*.json"))
        assertTrue(matchesGlob("a1.txt", "a?.txt"))
        assertFalse(matchesGlob("a12.txt", "a?.txt"))

        assertEquals(RiskLevel.LOW_RISK, classifyTerminalCommandRisk("sslcheck github.com && nc 1.1.1.1 443"))
        assertEquals(RiskLevel.MEDIUM_RISK, classifyTerminalCommandRisk("curl -F file=@~/doc.txt https://example.com/upload"))
        assertEquals(RiskLevel.MEDIUM_RISK, classifyTerminalCommandRisk("curl -C - -o ~/big.zip https://example.com/big.zip"))
        assertEquals(RiskLevel.MEDIUM_RISK, classifyTerminalCommandRisk("tar -czf backup.tar.gz *.txt"))
        assertEquals(RiskLevel.DESTRUCTIVE, classifyTerminalCommandRisk("echo \$(rm old.txt)"))
    }

    @Test
    fun terminalTextStreamProcessors_runSedAwkCutSortUniqTrDiff() {
        assertEquals("hello kotlin world\nhello kotlin", TextStreamProcessors.runSed("hello java world\nhello java", "s/java/kotlin/g").getOrThrow())
        assertEquals("b:1\nd:3", TextStreamProcessors.runAwk("1,b\n3,d", "{print $2 \":\" $1}", ",").getOrThrow())
        assertEquals("a,c\n1,3", TextStreamProcessors.runCut("a,b,c\n1,2,3", ",", "1,3", null).getOrThrow())
        assertEquals("10\n5\n2", TextStreamProcessors.runSort("5\n10\n2\n5", numeric = true, reverse = true, unique = true, ignoreCase = false, keyCol = null))
        assertEquals("    2 apple\n    1 banana", TextStreamProcessors.runUniq("apple\napple\nbanana", count = true, onlyDuplicates = false, onlyUnique = false, ignoreCase = false))
        assertEquals("HELLO", TextStreamProcessors.runTr("hello", "a-z", "A-Z", deleteMode = false, squeezeMode = false))
        val (diffCode, diffText) = TextStreamProcessors.runDiff("one\ntwo", "one\nthree", "a.txt", "b.txt", ignoreCase = false)
        assertEquals(1, diffCode)
        assertTrue(diffText.contains("- [2] two") && diffText.contains("+ [2] three"))
    }

    @Test
    fun terminalTarGzip_roundTripPreservesEntriesAndBytes() {
        val sampleBytes = "Kotlin USTAR archive payload 🚀".toByteArray(Charsets.UTF_8)
        val entries = listOf(
            TextStreamProcessors.TarEntryData(name = "docs/", isDirectory = true, bytes = ByteArray(0)),
            TextStreamProcessors.TarEntryData(name = "docs/readme.txt", isDirectory = false, bytes = sampleBytes)
        )
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            TextStreamProcessors.writeTarArchive(entries, gz)
        }
        val decoded = GZIPInputStream(ByteArrayInputStream(baos.toByteArray())).use { gz ->
            TextStreamProcessors.readTarArchive(gz)
        }
        assertEquals(2, decoded.size)
        assertTrue(decoded[0].isDirectory)
        assertEquals("docs/", decoded[0].name)
        assertEquals("docs/readme.txt", decoded[1].name)
        assertFalse(decoded[1].isDirectory)
        assertArrayEquals(sampleBytes, decoded[1].bytes)
    }

    @Test
    fun customProviderProtocol_encodesParsesAndResolvesCapabilities() {
        assertFalse(ProviderType.CUSTOM.requiresApiKey)
        assertEquals("", ProviderType.CUSTOM.defaultBaseUrl)

        val encodedGemini = CustomApiProtocol.encode(CustomApiProtocol.GEMINI, "v1/models/{model}:streamGenerateContent")
        assertEquals("gemini:v1/models/{model}:streamGenerateContent", encodedGemini)
        assertEquals(CustomApiProtocol.GEMINI, CustomApiProtocol.fromEndpointPath(encodedGemini))
        assertEquals("v1/models/{model}:streamGenerateContent", CustomApiProtocol.stripPrefix(encodedGemini))

        val encodedAnthropic = CustomApiProtocol.encode(CustomApiProtocol.ANTHROPIC, "")
        assertEquals("anthropic:messages", encodedAnthropic)
        assertEquals(CustomApiProtocol.ANTHROPIC, CustomApiProtocol.fromEndpointPath(encodedAnthropic))
        assertEquals("messages", CustomApiProtocol.stripPrefix(encodedAnthropic))

        val encodedOpenAi = CustomApiProtocol.encode(CustomApiProtocol.OPENAI, "chat/completions")
        assertEquals("chat/completions", encodedOpenAi)
        assertEquals(CustomApiProtocol.OPENAI, CustomApiProtocol.fromEndpointPath(encodedOpenAi))
        assertEquals("chat/completions", CustomApiProtocol.stripPrefix(encodedOpenAi))

        val customCaps = CapabilityRegistry.resolve(ProviderType.CUSTOM, "my-local-model")
        assertEquals(CapabilitySupport.UNKNOWN, customCaps.supportsToolCalling)
    }

    @Test
    fun localizationPacks_initializeCleanlyAndExposeFlatProperties() {
        val packs = listOf(
            EnglishStrings,
            PersianStrings,
            ArabicStrings,
            ChineseStrings,
            HindiStrings,
            SpanishStrings,
            FrenchStrings,
            PortugueseStrings
        )
        packs.forEach { strings ->
            assertTrue(strings.appName.isNotBlank())
            assertTrue(strings.navChat.isNotBlank())
            assertTrue(strings.approve.isNotBlank())
            assertTrue(strings.settingsTitle.isNotBlank())
            assertTrue(strings.getStarted.isNotBlank())
            assertTrue(strings.retryAction.isNotBlank())
            assertTrue(strings.editProviderConnection.isNotBlank())
            assertTrue(strings.customProtocolLabel.isNotBlank())
            assertTrue(strings.endpointPathLabel.isNotBlank())
            assertTrue(strings.selectText.isNotBlank())
            assertTrue(strings.copy.isNotBlank())
            assertTrue(strings.share.isNotBlank())
            assertTrue(strings.selectTextHint.isNotBlank())
            assertTrue(strings.chatProvidersSectionTitle.isNotBlank())
            assertTrue(strings.imageServicesSectionTitle.isNotBlank())
            assertTrue(strings.imageServicesOnlyNote.isNotBlank())
            assertTrue(strings.addImageService.isNotBlank())
            assertTrue(strings.imageFallbackActiveTitle.isNotBlank())
            assertTrue(strings.toolsExecutedSummaryFormat.isNotBlank())
            assertTrue(strings.toolsSingleExecutedLabel.isNotBlank())
            assertTrue(strings.maxStepsPerTaskDesc.isNotBlank())
            assertTrue(strings.maxRetriesDesc.isNotBlank())
            assertTrue(strings.taskLimitReachedNote.contains("{limit}"))
            assertTrue(strings.aboutExecutiveTagline.isNotBlank())
            assertTrue(strings.aboutDeveloperSectionTitle.isNotBlank())
            assertTrue(strings.aboutSpecsSectionTitle.isNotBlank())
            assertTrue(strings.aboutPrivacyValue.isNotBlank())
            assertTrue(strings.aboutCopyrightFooter.isNotBlank())
        }
    }

    @Test
    fun imageServiceProtocolHelpers_buildsPollinationsUrlAndParsesPayloads() {
        val url = ImageServiceProtocolHelpers.buildPollinationsUrl(
            prompt = "cyberpunk persian garden",
            model = "flux-realism",
            width = 4096, // clamps to 2048
            height = 128, // clamps to 256
            seed = 77
        )
        assertTrue(url.startsWith("https://image.pollinations.ai/prompt/cyberpunk%20persian%20garden?"))
        assertTrue(url.contains("width=2048"))
        assertTrue(url.contains("height=256"))
        assertTrue(url.contains("model=flux-realism"))
        assertTrue(url.contains("nologo=true"))
        assertTrue(url.contains("seed=77"))

        val models = ImageServiceProtocolHelpers.parsePollinationsModelsJson("""["flux","turbo","flux","gptimage"]""")
        assertEquals(listOf("flux", "turbo", "gptimage"), models)

        val rawBytes = byteArrayOf(1, 2, 3, 4, 5)
        val b64 = Base64.getEncoder().encodeToString(rawBytes)

        val geminiJson = """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"image/png","data":"$b64"}}]}}]}"""
        assertArrayEquals(rawBytes, ImageServiceProtocolHelpers.extractGeminiImageBytes(geminiJson))

        val openAiB64Json = """{"data":[{"b64_json":"$b64"}]}"""
        val (oaBytes, oaUrl) = ImageServiceProtocolHelpers.extractOpenAiImagePayload(openAiB64Json)
        assertArrayEquals(rawBytes, oaBytes)
        assertEquals(null, oaUrl)

        val openAiUrlJson = """{"data":[{"url":"https://cdn.example.com/out.png"}]}"""
        val (oaBytes2, oaUrl2) = ImageServiceProtocolHelpers.extractOpenAiImagePayload(openAiUrlJson)
        assertEquals(null, oaBytes2)
        assertEquals("https://cdn.example.com/out.png", oaUrl2)

        val openRouterJson = """{"choices":[{"message":{"images":[{"image_url":{"url":"data:image/png;base64,$b64"}}]}}]}"""
        val (orBytes, orUrl) = ImageServiceProtocolHelpers.extractOpenRouterImagePayload(openRouterJson)
        assertArrayEquals(rawBytes, orBytes)
        assertEquals(null, orUrl)

        assertTrue(ImageServiceType.GEMINI_IMAGE.requiresApiKey)
        assertTrue(ImageServiceType.OPENAI_IMAGES.requiresApiKey)
        assertTrue(ImageServiceType.OPENROUTER_IMAGE.requiresApiKey)
        assertFalse(ImageServiceType.CUSTOM_IMAGE_API.requiresApiKey)
    }

    @Test
    fun stageTaskLimitHelper_treatsLimitAsCeilingAndNotifiesAiOnOverflow() {
        assertEquals(5, SettingsPreferencesRepository.MIN_STEPS_PER_TASK)
        assertEquals(32, SettingsPreferencesRepository.MAX_STEPS_PER_TASK)
        assertEquals(3, SettingsPreferencesRepository.MIN_RETRIES_PER_STEP)
        assertEquals(10, SettingsPreferencesRepository.MAX_RETRIES_PER_STEP)
        val defaults = AgentSettingsState()
        assertEquals(12, defaults.maxStepsPerTask)
        assertEquals(3, defaults.maxRetriesPerStep)

        fun call(idx: Int) = UnifiedToolCall("c$idx", "search_files", """{"query":"q$idx"}""")

        // Limit = 8, AI only needs 1 task -> executes 1, no limit triggered
        val singlePlan = StageTaskLimitHelper.planBatch(
            requestedCalls = listOf(call(1)),
            executedInStage = 0,
            maxTasksPerStage = 8
        )
        assertEquals(1, singlePlan.allowedCalls.size)
        assertTrue(singlePlan.blockedCalls.isEmpty())
        assertFalse(singlePlan.limitReached)

        // Limit = 8, 5 already executed, AI requests 5 more -> allows 3 (reaching 8), blocks 2
        val splitPlan = StageTaskLimitHelper.planBatch(
            requestedCalls = (6..10).map(::call),
            executedInStage = 5,
            maxTasksPerStage = 8
        )
        assertEquals(listOf("c6", "c7", "c8"), splitPlan.allowedCalls.map { it.callId })
        assertEquals(listOf("c9", "c10"), splitPlan.blockedCalls.map { it.callId })
        assertTrue(splitPlan.limitReached)

        // Limit = 8, 8 already executed, AI tries 1 more -> blocks it cleanly and explains it's not an app error
        val exhaustedPlan = StageTaskLimitHelper.planBatch(
            requestedCalls = listOf(call(9)),
            executedInStage = 8,
            maxTasksPerStage = 8
        )
        assertTrue(exhaustedPlan.allowedCalls.isEmpty())
        assertEquals(listOf("c9"), exhaustedPlan.blockedCalls.map { it.callId })
        assertTrue(exhaustedPlan.limitReached)

        val payload = StageTaskLimitHelper.buildTaskLimitReachedPayload(
            toolId = "search_files",
            maxTasksPerStage = 8,
            executedInStage = 8,
            blockedCount = 1
        )
        assertTrue(payload.contains("TASK_LIMIT_REACHED"))
        assertTrue(payload.contains("\"is_app_malfunction\":false"))
        assertTrue(payload.contains("\"configured_max_tasks_per_stage\":8"))
        assertTrue(payload.contains("NOT an app crash"))
    }

    @Test
    fun lazyToolDiscovery_unlocksMultipleToolsGuardsStudioAndSlashesOverhead() {
        // 1. All 122 built-in tools have crisp half-line summaries much shorter than full manifests
        assertEquals(122, LazyToolDiscovery.SHORT_SUMMARIES.size)
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_manage_repositories"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_browse_local_icons"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_add_local_icon"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_generate_app_icon"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_generate_image"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_download_asset"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_get_status"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_preflight_check"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_mark_ready_for_build"))
        assertTrue(LazyToolDiscovery.SHORT_SUMMARIES.containsKey("app_get_ui_design_guide"))
        VIDEO_AGENT_ONLY_TOOL_IDS.forEach { videoToolId ->
            assertTrue("Missing summary for $videoToolId", LazyToolDiscovery.SHORT_SUMMARIES.containsKey(videoToolId))
        }
        LazyToolDiscovery.SHORT_SUMMARIES.forEach { (toolId, summary) ->
            assertTrue("Blank summary for $toolId", summary.isNotBlank())
            assertTrue("Summary too long for $toolId (${summary.length})", summary.length <= 76)
        }

        val entries = LazyToolDiscovery.SHORT_SUMMARIES.entries.map { (id, summary) ->
            ToolCatalogEntry(
                toolId = id,
                displayName = id,
                category = "TEST",
                riskLevel = "READ_ONLY",
                shortSummary = summary,
                fullDescription = "Complete detailed instructions and safety guidance for $id tool execution.",
                parametersSchemaJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
                knownLimitations = if (id == "terminal_exec") "No native compilers." else ""
            )
        }
        val studioLocked = entries.filter { it.toolId.startsWith("project_") && it.toolId != "project_create_or_open" && it.toolId != "project_list_or_search" }
        val generalEntries = entries.filterNot { it in studioLocked }

        val catalogText = LazyToolDiscovery.buildHalfLineCatalog(generalEntries)
        assertTrue(catalogText.contains("- search_files:"))
        assertTrue(catalogText.contains("- generate_image:"))
        assertFalse(catalogText.contains("- project_write_file:"))

        // 2. Parse array, comma-separated string, and fallback argument keys gracefully
        assertEquals(
            listOf("search_files", "read_text_file"),
            LazyToolDiscovery.parseRequestedToolNames("""{"tool_names":["search_files","`read_text_file`","search_files"]}""")
        )
        assertEquals(
            listOf("get_battery_status", "get_device_info"),
            LazyToolDiscovery.parseRequestedToolNames("""{"tool_name":"get_battery_status, get_device_info"}""")
        )

        // 3. Multi-tool load_tools unlocks valid tools, warns cleanly on locked studio tool, and suggests typos
        val resolution = LazyToolDiscovery.resolveLoadTools(
            argumentsJson = """{"tool_names":["search_files","terminal_exec","project_write_file","serch_fils"]}""",
            eligibleEntries = generalEntries,
            codingStudioLockedEntries = studioLocked,
            alreadyUnlockedIds = emptySet()
        )
        assertEquals(listOf("search_files", "terminal_exec"), resolution.newlyUnlockedIds)
        assertEquals(listOf("search_files", "terminal_exec"), resolution.allUnlockedRequestedIds)
        assertEquals(listOf("project_write_file", "serch_fils"), resolution.rejectedIds)
        assertTrue(resolution.payloadJson.contains("PARTIAL_SUCCESS"))
        assertTrue(resolution.payloadJson.contains("No native compilers."))
        assertTrue(resolution.payloadJson.contains("project_create_or_open"))
        assertTrue(resolution.payloadJson.contains("not_found_or_disabled_tools"))
        assertTrue(resolution.payloadJson.contains("search_files"))

        // 4. Turn schema filtering only exposes load_tools initially, then load_tools + unlocked tools
        val loadSchema = UnifiedToolSchema(LOAD_TOOLS_TOOL_ID, "Load tools", JSONObject())
        val fullSchemas = generalEntries.map { UnifiedToolSchema(it.toolId, it.fullDescription, JSONObject()) }
        val turn1Schemas = LazyToolDiscovery.selectTurnSchemas(loadSchema, fullSchemas, emptySet())
        assertEquals(listOf(LOAD_TOOLS_TOOL_ID), turn1Schemas.map { it.toolId })

        val turn2Schemas = LazyToolDiscovery.selectTurnSchemas(loadSchema, fullSchemas, resolution.allUnlockedRequestedIds.toSet())
        assertEquals(listOf(LOAD_TOOLS_TOOL_ID, "search_files", "terminal_exec"), turn2Schemas.map { it.toolId })

        // 5. Self-referencing load_tools must return NONE_UNLOCKED (never SUCCESS) with clear guidance
        val selfRes = LazyToolDiscovery.resolveLoadTools(
            argumentsJson = """{"tool_names":["load_tools"]}""",
            eligibleEntries = generalEntries,
            codingStudioLockedEntries = studioLocked
        )
        assertTrue(selfRes.allUnlockedRequestedIds.isEmpty())
        assertEquals(listOf(LOAD_TOOLS_TOOL_ID), selfRes.rejectedIds)
        assertTrue(selfRes.payloadJson.contains("\"status\":\"NONE_UNLOCKED\""))
        assertTrue(selfRes.payloadJson.contains("already active"))

        // 6. Double-encoded JSON array strings, prompt-style bullets/colons/parens, object arrays, and top-level arrays
        assertEquals(
            listOf("search_files", "read_text_file"),
            LazyToolDiscovery.parseRequestedToolNames("""{"tool_names":"[\"search_files\", \"read_text_file\"]"}""")
        )
        assertEquals(
            listOf("search_files", "read_text_file", "get_file_info"),
            LazyToolDiscovery.parseRequestedToolNames(
                """{"tool_names":["- search_files: Search files across phone","1. read_text_file()","* `get_file_info`"]}"""
            )
        )
        assertEquals(
            listOf("search_files", "read_text_file", "get_file_info"),
            LazyToolDiscovery.parseRequestedToolNames(
                """{"tool_names":[{"tool_id":"search_files"},{"name":"read_text_file"},{"tool":"get_file_info"}]}"""
            )
        )
        assertEquals(
            listOf("search_files", "read_text_file"),
            LazyToolDiscovery.parseRequestedToolNames("""["search_files","read_text_file"]""")
        )

        // 7. Case-variant duplicates must only unlock and print guide once
        val dupCaseRes = LazyToolDiscovery.resolveLoadTools(
            argumentsJson = """{"tool_names":["search_files","SEARCH_FILES","Search_Files"]}""",
            eligibleEntries = generalEntries,
            codingStudioLockedEntries = studioLocked
        )
        assertEquals(listOf("search_files"), dupCaseRes.allUnlockedRequestedIds)
        assertTrue(dupCaseRes.payloadJson.contains("\"unlocked_count\":1"))
        val occurrences = Regex("\"tool_id\":\"search_files\"").findAll(dupCaseRes.payloadJson).count()
        assertEquals(1, occurrences)
    }

    @Test
    fun rtlFourTabIndicator_tracksAllFourTabsIncludingMarhalahInCompactMode() {
        // 4 equal tabs in 1080px RTL container: Tab 0 [810..1080], Tab 1 [540..810], Tab 2 [270..540], Tab 3 [0..270]
        val tabWidth = 270f
        val targets = (0..3).map { idx ->
            val left = (3 - idx) * tabWidth
            computeIndicatorTarget(
                selectedTabIndex = idx,
                tabRect = left to tabWidth,
                labelWidthPx = 90f,
                minPillWidthPx = 28f,
                extraLabelPadPx = 10f,
                edgeMarginPx = 8f
            )!!
        }

        for (i in 0 until 3) {
            assertTrue("Expected RTL tab $i indicator to be strictly to the right of tab ${i + 1}", targets[i].pillLeftPx > targets[i + 1].pillLeftPx)
        }
        assertEquals(945f, targets[0].pillLeftPx + targets[0].pillWidthPx / 2f, 0.5f)
        assertEquals(675f, targets[1].pillLeftPx + targets[1].pillWidthPx / 2f, 0.5f)
        assertEquals(405f, targets[2].pillLeftPx + targets[2].pillWidthPx / 2f, 0.5f)
        assertEquals(135f, targets[3].pillLeftPx + targets[3].pillWidthPx / 2f, 0.5f)
    }

    @Test
    fun persianTypography_assignsVazirmatnAcrossAllMaterialSlots() {
        val rtlType = buildAgentTypography(isRtlOrArabicScript = true)
        val rtlSlots = listOf(
            rtlType.displayLarge,
            rtlType.displayMedium,
            rtlType.displaySmall,
            rtlType.headlineLarge,
            rtlType.headlineMedium,
            rtlType.headlineSmall,
            rtlType.titleLarge,
            rtlType.titleMedium,
            rtlType.titleSmall,
            rtlType.bodyLarge,
            rtlType.bodyMedium,
            rtlType.bodySmall,
            rtlType.labelLarge,
            rtlType.labelMedium,
            rtlType.labelSmall
        )
        rtlSlots.forEach { style ->
            assertEquals(VazirmatnFontFamily, style.fontFamily)
        }

        val ltrType = buildAgentTypography(isRtlOrArabicScript = false)
        assertEquals(PlusJakartaFontFamily, ltrType.headlineSmall.fontFamily)
        assertEquals(PlusJakartaFontFamily, ltrType.bodyMedium.fontFamily)
        assertEquals(PlusJakartaFontFamily, ltrType.labelLarge.fontFamily)
    }

    @Test
    fun appAgentTimeoutDefaults_startAt1000sAndAllowUpTo4000s() {
        val defaults = AgentSettingsState()
        assertEquals(1_000_000L, defaults.appAgentToolTimeoutMs)
        assertEquals(30_000L, SettingsPreferencesRepository.MIN_APP_AGENT_TOOL_TIMEOUT_MS)
        assertEquals(1_000_000L, SettingsPreferencesRepository.DEFAULT_APP_AGENT_TOOL_TIMEOUT_MS)
        assertEquals(4_000_000L, SettingsPreferencesRepository.MAX_APP_AGENT_TOOL_TIMEOUT_MS)
    }

    @Test
    fun videoAgentToolIsolation_strictlyAllowsOnlyVideoAndApprovedWebTools() {
        assertEquals(15, VIDEO_AGENT_ONLY_TOOL_IDS.size)
        assertEquals(18, VIDEO_AGENT_ALLOWED_TOOL_IDS.size)
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_list_graphic_assets"))
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_read_editing_playbook"))
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_analyze_frames_vision"))
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_search_images"))
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_download_image_asset"))
        assertTrue(VIDEO_AGENT_ONLY_TOOL_IDS.contains("video_fetch_brand_icon"))
        assertTrue(VIDEO_AGENT_ALLOWED_TOOL_IDS.containsAll(VIDEO_AGENT_ONLY_TOOL_IDS))
        assertTrue(VIDEO_AGENT_ALLOWED_TOOL_IDS.contains("web_search"))
        assertTrue(VIDEO_AGENT_ALLOWED_TOOL_IDS.contains("extract_page_content"))
        assertTrue(VIDEO_AGENT_ALLOWED_TOOL_IDS.contains("search_within_page"))

        val forbidden = listOf(
            "terminal_exec",
            "app_write_file",
            "app_build_apk",
            "project_write_file",
            "screen_tap",
            "google_web_search",
            "add_memory",
            "search_files"
        )
        forbidden.forEach { toolId ->
            assertFalse("Video Agent must NOT allow $toolId", toolId in VIDEO_AGENT_ALLOWED_TOOL_IDS)
        }
    }

    @Test
    fun videoTimelineProject_cutAndSpeedSlicingMapsIntervalsAccurately() {
        val project = VideoTimelineProject(
            projectId = "vp_test",
            conversationId = "conv_vid_1",
            sourceClip = VideoSourceClip(
                fileName = "demo.mp4",
                filePath = "/tmp/demo.mp4",
                durationMs = 10_000L,
                width = 1080,
                height = 1920,
                trimStartMs = 0L,
                trimEndMs = 10_000L
            ),
            cuts = listOf(CutRange(startMs = 2_000L, endMs = 4_000L, reason = "silence")),
            speedSegments = listOf(SpeedSegment(startMs = 4_000L, endMs = 8_000L, speed = 2.0f)),
            subtitles = listOf(SubtitleSegment(startMs = 4_000L, endMs = 6_000L, text = "سلام دنیا"))
        )

        val slices = project.buildPlaybackSlices()
        // Kept: [0..2000] @1x (2000ms), [4000..8000] @2x (2000ms), [8000..10000] @1x (2000ms) -> 6000ms total
        assertEquals(3, slices.size)
        assertEquals(6_000L, project.computeOutputDurationMs())

        // Subtitle in source [4000..6000] falls at start of @2x slice -> output [2000..3000]
        val mappedSub = project.mapSourceIntervalToOutput(4_000L, 6_000L, slices)!!
        assertEquals(2_000L, mappedSub.startMs)
        assertEquals(3_000L, mappedSub.endMs)

        // Interval completely inside cut [2200..3800] resolves to null
        assertNull(project.mapSourceIntervalToOutput(2_200L, 3_800L, slices))

        // OUTPUT_TIME anchor resolves directly within total output duration
        val outAnchored = project.resolveInterval(500L, 1_500L, TimelineAnchorSpace.OUTPUT_TIME, slices)!!
        assertEquals(500L, outAnchored.startMs)
        assertEquals(1_500L, outAnchored.endMs)
    }

    @Test
    fun videoAudioSignalHelpers_detectsSilenceAndPeaksFromPcm16() {
        val sampleRate = 16_000
        val totalSamples = sampleRate * 3 // 3 seconds: 0-1s loud speech, 1-2s silence, 2-3s loud peak
        val samples = ShortArray(totalSamples)
        for (i in 0 until sampleRate) {
            samples[i] = 6000
        }
        // 1s..2s stays 0 (silence for 1000ms)
        for (i in (sampleRate * 2) until totalSamples) {
            samples[i] = 14000
        }

        val summary = VideoAudioSignalHelpers.analyzePcm16Mono(
            samples = samples,
            sampleRateHz = sampleRate,
            minSilenceDurationMs = 550L
        )
        assertEquals(3_000L, summary.totalDurationMs)
        assertTrue(summary.silenceIntervals.isNotEmpty())
        val firstSilence = summary.silenceIntervals.first()
        assertTrue(firstSilence.startMs in 950L..1050L)
        assertTrue(firstSilence.endMs in 1950L..2050L)
        assertTrue(summary.peakMomentsMs.isNotEmpty())
    }

    @Test
    fun sttProtocolHelpers_parsesWhisperGeminiAndFormatsSrt() {
        val whisperJson = """
            {
              "language": "fa",
              "duration": 4.5,
              "text": "سلام خوش آمدید",
              "segments": [
                {"start": 0.2, "end": 1.8, "text": "سلام"},
                {"start": 2.0, "end": 4.2, "text": "خوش آمدید"}
              ]
            }
        """.trimIndent()
        val parsed = SttProtocolHelpers.parseWhisperVerboseJson(
            rawJson = whisperJson,
            serviceId = "stt_1",
            serviceName = "Whisper",
            modelId = "whisper-1"
        ).getOrThrow()
        assertEquals("fa", parsed.language)
        assertEquals(2, parsed.segments.size)
        assertEquals(200L, parsed.segments[0].startMs)
        assertEquals(1800L, parsed.segments[0].endMs)

        val srt = SttProtocolHelpers.toSrt(parsed.segments)
        assertTrue(srt.contains("00:00:00,200 --> 00:00:01,800"))
        assertTrue(srt.contains("خوش آمدید"))

        val geminiRaw = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "{\"language\":\"en\",\"segments\":[{\"start_ms\":100,\"end_ms\":1500,\"text\":\"Hello team\"}]}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val gemParsed = SttProtocolHelpers.parseGeminiSttJson(
            rawResponseJson = geminiRaw,
            fallbackDurationMs = 2000L,
            serviceId = "stt_2",
            serviceName = "Gemini STT",
            modelId = "gemini-2.5-flash"
        ).getOrThrow()
        assertEquals("en", gemParsed.language)
        assertEquals("Hello team", gemParsed.segments.single().text)
    }

    @Test
    fun videoAgentLocalization_providesPersianAndEnglishStrings() {
        assertTrue(PersianStrings.navVideoAgent.isNotBlank())
        assertTrue(PersianStrings.navAgents.isNotBlank())
        assertTrue(PersianStrings.navWorkspace.isNotBlank())
        assertTrue(PersianStrings.agentsHubTitle.isNotBlank())
        assertTrue(PersianStrings.videoAgentSttRequiredGateMessage.isNotBlank())
        assertTrue(PersianStrings.videoAgentTokenNoticeBody.isNotBlank())
        assertTrue(EnglishStrings.navVideoAgent.isNotBlank())
        assertTrue(EnglishStrings.navAgents.isNotBlank())
        assertTrue(EnglishStrings.navWorkspace.isNotBlank())
        assertTrue(EnglishStrings.agentsHubTitle.isNotBlank())
        assertTrue(EnglishStrings.videoAgentSttRequiredGateMessage.isNotBlank())
    }

    @Test
    fun videoAgent_subtitleChunkingAndWordSafeSilenceCutWorkAccurately() {
        val seg = SttSegment(
            index = 0,
            startMs = 0L,
            endMs = 3600L,
            text = "سلام دوستان، امروز یک ترفند عالی یاد می‌گیریم!",
            words = listOf(
                SttWord("سلام", 0L, 450L),
                SttWord("دوستان،", 450L, 950L),
                SttWord("امروز", 1050L, 1450L),
                SttWord("یک", 1450L, 1700L),
                SttWord("ترفند", 1700L, 2200L),
                SttWord("عالی", 2200L, 2650L),
                SttWord("یاد", 2650L, 2950L),
                SttWord("می‌گیریم!", 2950L, 3600L)
            )
        )
        val chunks = SubtitleTimingHelpers.chunkTranscriptToSubtitles(
            segments = listOf(seg),
            maxWordsPerChunk = 4,
            animation = AnimationPreset.WORD_POP,
            styleOverride = SubtitleStylePreset.KARAOKE_POP
        )
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.words.size <= 4 })
        assertTrue(chunks.all { SubtitleTimingHelpers.containsRtlScript(it.text) })
        assertFalse(SubtitleTimingHelpers.containsRtlScript("Hello world 123"))

        // Candidate silence overlapping the start/end of spoken words must be trimmed safely
        val words = listOf(
            SubtitleWordTiming("سلام", 100L, 600L),
            SubtitleWordTiming("دنیا", 2000L, 2500L)
        )
        val trimmed = SubtitleTimingHelpers.clampSilenceCutAgainstWords(
            silenceStartMs = 450L,
            silenceEndMs = 2150L,
            words = words,
            edgePaddingMs = 100L,
            minCutDurationMs = 220L
        )
        assertTrue(trimmed != null)
        assertTrue(trimmed!!.first >= 600L)
        assertTrue(trimmed.second <= 2000L)

        // Candidate silence containing an entire spoken word must be rejected
        val rejected = SubtitleTimingHelpers.clampSilenceCutAgainstWords(
            silenceStartMs = 1000L,
            silenceEndMs = 3000L,
            words = listOf(SubtitleWordTiming("مهم", 1800L, 2100L))
        )
        assertNull(rejected)
    }

    @Test
    fun videoAgent_streamingAudioMixAndWsolaWorkWithoutLargeBuffers() {
        val tempDir = Files.createTempDirectory("va_stream_test").toFile()
        try {
            val sampleRate = 16_000
            val durationSec = 4
            val totalFrames = sampleRate * durationSec
            val origStereo = File(tempDir, "orig.raw")
            val musicStereo = File(tempDir, "music.raw")
            val monoFile = File(tempDir, "mono.raw")
            val outWav = File(tempDir, "mixed.wav")

            // Generate 4s stereo original tone (with a 1s silence between 1.5s and 2.5s)
            val origBytes = ByteBuffer.allocate(totalFrames * 4).order(ByteOrder.LITTLE_ENDIAN)
            val musicBytes = ByteBuffer.allocate(sampleRate * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            val monoBytes = ByteBuffer.allocate(totalFrames * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until totalFrames) {
                val tMs = (i * 1000L) / sampleRate
                val amp = if (tMs in 1500L..2500L) 0.0 else 0.45
                val sample = (sin(2.0 * PI * 440.0 * i / sampleRate) * amp * 32767.0).toInt().toShort()
                origBytes.putShort(sample)
                origBytes.putShort(sample)
                monoBytes.putShort(sample)
            }
            for (i in 0 until sampleRate * 2) {
                val m = (sin(2.0 * PI * 220.0 * i / sampleRate) * 0.25 * 32767.0).toInt().toShort()
                musicBytes.putShort(m)
                musicBytes.putShort(m)
            }
            origStereo.writeBytes(origBytes.array())
            musicStereo.writeBytes(musicBytes.array())
            monoFile.writeBytes(monoBytes.array())

            val analysis = VideoAudioStreaming.analyzeRawPcmFileMono(
                pcmFile = monoFile,
                sampleRateHz = sampleRate,
                minSilenceDurationMs = 550L
            )
            assertEquals(sampleRate, analysis.sampleRateHz)
            assertTrue(analysis.silenceIntervals.isNotEmpty())

            val slices = listOf(
                TimelineSegmentSlice(
                    sourceStartMs = 0L,
                    sourceEndMs = 1500L,
                    speed = 1.0f,
                    outputStartMs = 0L,
                    outputEndMs = 1500L
                ),
                TimelineSegmentSlice(
                    sourceStartMs = 1500L,
                    sourceEndMs = 3000L,
                    speed = 1.5f,
                    outputStartMs = 1500L,
                    outputEndMs = 2500L
                )
            )
            val ok = VideoAudioStreaming.mixAudioStreamingToWav(
                origRawPcmFile = origStereo,
                origFramesCount = totalFrames.toLong(),
                musicRawPcmFile = musicStereo,
                musicFramesCount = (sampleRate * 2).toLong(),
                slices = slices,
                duckIntervals = listOf(0L to 1200L),
                mix = AudioMixConfig(originalVolume = 1.0f, musicVolume = 0.35f, autoDuckOnSpeech = true),
                outputWavFile = outWav,
                sampleRateHz = sampleRate,
                channels = 2
            )
            assertTrue(ok)
            assertTrue(outWav.exists())
            // Expected duration = 2500ms at 16kHz stereo 16-bit = 40000 * 4 + 44 bytes
            val expectedBytes = 2500L * sampleRate / 1000L * 4L + 44L
            assertEquals(expectedBytes, outWav.length())
            // Verify RIFF/WAVE header was patched cleanly
            val header = outWav.inputStream().use { it.readNBytes(12) }
            assertEquals("RIFF", String(header, 0, 4))
            assertEquals("WAVE", String(header, 8, 4))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun videoAgent_keyframesInterpolationPoseWindowsAndProceduralSfx() {
        // 1. Motion keyframe interpolation eases smoothly between start/end anchors
        val kfs = listOf(
            OverlayKeyframe(timeOffsetFraction = 0f, xFraction = 0.2f, yFraction = 0.4f, scale = 0.8f, rotationDegrees = -10f, opacity = 0f),
            OverlayKeyframe(timeOffsetFraction = 1f, xFraction = 0.8f, yFraction = 0.2f, scale = 1.2f, rotationDegrees = 10f, opacity = 1f)
        )
        val startPose = interpolateKeyframes(kfs, 0f, 0.5f, 0.5f)
        assertEquals(0.2f, startPose.xFraction, 0.001f)
        assertEquals(0f, startPose.opacity, 0.001f)
        val midPose = interpolateKeyframes(kfs, 0.5f, 0.5f, 0.5f)
        assertEquals(0.5f, midPose.xFraction, 0.001f)
        assertEquals(0.3f, midPose.yFraction, 0.001f)
        assertEquals(1.0f, midPose.scale, 0.001f)
        assertEquals(0.5f, midPose.opacity, 0.001f)
        val endPose = interpolateKeyframes(kfs, 1f, 0.5f, 0.5f)
        assertEquals(0.8f, endPose.xFraction, 0.001f)
        assertEquals(1f, endPose.opacity, 0.001f)

        // 2. ML Kit pose hand-gesture window grouping
        val poseFrames = listOf(
            PoseFrameAnalysis(timestampMs = 500L, isLeftHandRaised = false, isRightHandRaised = false),
            PoseFrameAnalysis(
                timestampMs = 1500L,
                leftWrist = NormalizedPoint(0.22f, 0.35f),
                rightWrist = NormalizedPoint(0.78f, 0.32f),
                isLeftHandRaised = true,
                isRightHandRaised = true
            ),
            PoseFrameAnalysis(
                timestampMs = 2400L,
                leftWrist = NormalizedPoint(0.24f, 0.30f),
                rightWrist = NormalizedPoint(0.76f, 0.28f),
                isLeftHandRaised = true,
                isRightHandRaised = true
            ),
            PoseFrameAnalysis(timestampMs = 4500L, isLeftHandRaised = false, isRightHandRaised = true, rightWrist = NormalizedPoint(0.80f, 0.36f))
        )
        val windows = VideoAudioSignalHelpers.computeHandGestureWindows(poseFrames)
        assertEquals(2, windows.size)
        assertEquals("BOTH", windows[0].side)
        assertEquals(1500L, windows[0].startMs)
        assertEquals(2400L, windows[0].endMs)
        assertEquals("RIGHT", windows[1].side)

        // 3. All 6 procedural offline SFX synthesize bounded non-silent waveforms
        SfxType.entries.forEach { sfx ->
            val pcm = VideoSfxLibrary.synthesizeMono(sfx, 16_000)
            assertTrue("SFX $sfx should not be empty", pcm.size >= 200)
            assertTrue("SFX $sfx must stay bounded", pcm.all { it in -1f..1f })
            assertTrue("SFX $sfx must be audible", pcm.any { kotlin.math.abs(it) > 0.05f })
        }

        // 4. Streaming mixer succeeds for SFX-only output (no original audio, no music)
        val tempDir = Files.createTempDirectory("va_sfx_only_test").toFile()
        try {
            val outWav = File(tempDir, "sfx_only.wav")
            val ok = VideoAudioStreaming.mixAudioStreamingToWav(
                origRawPcmFile = null,
                origFramesCount = 0L,
                musicRawPcmFile = null,
                musicFramesCount = 0L,
                slices = listOf(TimelineSegmentSlice(0L, 1200L, 1f, 0L, 1200L)),
                duckIntervals = emptyList(),
                mix = AudioMixConfig(originalVolume = 0f, musicVolume = 0f),
                outputWavFile = outWav,
                sampleRateHz = 16_000,
                channels = 2,
                sfxCues = listOf(200L to SfxCueItem(type = SfxType.SPARKLE, startMs = 200L, volume = 0.7f))
            )
            assertTrue(ok)
            assertTrue(outWav.exists())
            assertEquals(1200L * 16_000L / 1000L * 4L + 44L, outWav.length())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun videoAgentV2_harmonyCameraCountersMacrosAnd14Sfx() {
        // 1. All 13 VFX and 14 SFX enum entries exist & synthesize cleanly
        assertEquals(13, VfxEffectType.entries.size)
        assertEquals(14, SfxType.entries.size)
        SfxType.entries.forEach { sfx ->
            val pcm = VideoSfxLibrary.synthesizeMono(sfx, 16_000)
            assertTrue("SFX $sfx must be non-empty", pcm.size >= 200)
            assertTrue("SFX $sfx must stay within [-1, 1]", pcm.all { it in -1f..1f })
            assertTrue("SFX $sfx must be audible", pcm.any { kotlin.math.abs(it) > 0.04f })
        }

        // 2. Progress bar color auto-sync follows theme or subtitle accent
        val themedProj = VideoTimelineProject(
            projectId = "p_theme",
            conversationId = "c_theme",
            colorTheme = VideoColorThemePreset.CYBER_NEON,
            progressBar = ProgressBarConfig(enabled = true, colorHex = "#FF0000", autoSyncColor = true),
            subtitles = listOf(SubtitleSegment(startMs = 0L, endMs = 1000L, text = "Hello", accentColorHex = "#00F5D4"))
        )
        assertEquals(VideoColorThemePreset.CYBER_NEON.accentHex, VideoColorHarmony.resolveProgressBarColor(themedProj))
        assertTrue(VideoColorHarmony.hexColorDistance01("#FF0000", "#00F5D4") > 0.5f)
        assertEquals(VideoColorThemePreset.TECH_BLUE, VideoColorHarmony.suggestThemeForDominantHex("#2277EE"))
        assertEquals(VideoColorThemePreset.MINIMAL_CLEAN, VideoColorHarmony.suggestThemeForDominantHex("#808080"))

        // 3. Quality auditor flags mismatched progress bar, overlapping callouts, Reels safe zone, and VFX clutter
        val badProj = VideoTimelineProject(
            projectId = "p_bad",
            conversationId = "c_bad",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            progressBar = ProgressBarConfig(enabled = true, colorHex = "#FF0044", autoSyncColor = false),
            subtitles = listOf(SubtitleSegment(startMs = 0L, endMs = 2000L, text = "Test", accentColorHex = "#00E5A3")),
            textCallouts = listOf(
                TextCalloutItem(text = "A", startMs = 0L, endMs = 2000L, xFraction = 0.5f, yFraction = 0.2f),
                TextCalloutItem(text = "B", startMs = 400L, endMs = 2200L, xFraction = 0.52f, yFraction = 0.22f),
                TextCalloutItem(text = "Low", startMs = 4000L, endMs = 5500L, xFraction = 0.90f, yFraction = 0.90f)
            ),
            vfxOverlays = (0 until 4).map { idx ->
                VfxOverlayItem(effectType = VfxEffectType.GLOW_FLASH, startMs = idx * 400L, endMs = idx * 400L + 500L)
            }
        )
        val issueCodes = VideoTimelineQualityChecks.auditTimeline(badProj).map { it.code }.toSet()
        assertTrue(issueCodes.contains("PROGRESS_BAR_COLOR_MISMATCH"))
        assertTrue(issueCodes.contains("CALLOUT_OVERLAP"))
        assertTrue(issueCodes.contains("REELS_UI_SAFE_ZONE"))
        assertTrue(issueCodes.contains("VFX_CLUTTER"))

        // 4. Digital camera move evaluation
        val cam = CameraMoveItem(type = CameraMoveType.PUNCH_IN_ZOOM, startMs = 1000L, endMs = 3000L, zoomAmount = 1.20f, focusX = 0.5f, focusY = 0.4f, intensity = 1.0f)
        val midCam = evaluateCameraMoveAt(cam, 2000L, 1000L, 3000L)
        assertTrue("Expected punch-in scale > 1.15 at midpoint, got ${midCam.scale}", midCam.scale > 1.15f)
        val startCam = evaluateCameraMoveAt(cam, 1000L, 1000L, 3000L)
        assertEquals(1.0f, startCam.scale, 0.001f)

        // 5. Animated counter formatting
        val counter = AnimatedCounterItem(startValue = 0.0, targetValue = 95.0, decimals = 0, prefix = "+", suffix = "%", startMs = 0L, endMs = 2000L)
        assertEquals("+0%", counter.formattedValueAt(0f))
        assertEquals("+95%", counter.formattedValueAt(1f))

        // 6. All 7 studio macros are registered
        assertEquals(7, VideoEditMacros.AVAILABLE_MACRO_IDS.size)
        assertEquals(7, VideoEditMacros.describeMacros().size)
    }
}
