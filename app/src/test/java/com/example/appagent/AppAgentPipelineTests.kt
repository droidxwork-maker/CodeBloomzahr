package com.example.appagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.appagent.dependency.ArtifactType
import com.example.appagent.dependency.CacheLayout
import com.example.appagent.dependency.CapabilityResolver
import com.example.appagent.dependency.ConflictStrategy
import com.example.appagent.dependency.DependencyCache
import com.example.appagent.dependency.DependencyInsight
import com.example.appagent.dependency.DependencyLock
import com.example.appagent.dependency.DependencyRequest
import com.example.appagent.dependency.ExtractedAar
import com.example.appagent.dependency.GradleModuleParser
import com.example.appagent.dependency.GraphCacheKey
import com.example.appagent.dependency.GraphCacheStore
import com.example.appagent.dependency.GraphResolver
import com.example.appagent.dependency.HttpFetcher
import com.example.appagent.dependency.HttpFetcherResilient
import com.example.appagent.dependency.LibraryRGeneratorV3
import com.example.appagent.dependency.ManifestMergerV2
import com.example.appagent.dependency.MavenVersion
import com.example.appagent.dependency.ModuleCacheManager
import com.example.appagent.dependency.PomParser
import com.example.appagent.dependency.Repository
import com.example.appagent.dependency.RepositoryManager
import com.example.appagent.dependency.ResolutionGraph
import com.example.appagent.dependency.ResolvedArtifact
import com.example.appagent.dependency.ResourceQualifierMerger
import com.example.appagent.dependency.RichVersionConstraint
import com.example.appagent.dependency.Scope
import com.example.appagent.dependency.StyleThemeMerger
import com.example.appagent.dependency.VersionConflict
import com.example.appagent.dependency.VersionRangeResolver
import com.example.appagent.dependency.ViewBindingGenerator
import com.example.appagent.design.UiDesignGuideRepository
import com.example.appagent.icons.LocalIconRepository
import com.example.appagent.model.BuildCancellationToken
import com.example.appagent.model.BuildPhase
import com.example.appagent.model.JavaVersion
import com.example.appagent.model.ProblemSeverity
import com.example.appagent.toolchain.Aapt2Wrapper
import com.example.appagent.toolchain.ApkPackager
import com.example.appagent.toolchain.ApkSigner
import com.example.appagent.toolchain.ApkVerifier
import com.example.appagent.toolchain.D8CompilerV2
import com.example.appagent.toolchain.DebugKeystoreGenerator
import com.example.appagent.toolchain.DuplicateClassDetector
import com.example.appagent.toolchain.EcjCompiler
import com.example.appagent.toolchain.KeystoreInfo
import com.example.appagent.toolchain.ProguardRuleSanitizer
import com.example.appagent.toolchain.ZipalignWrapper
import com.example.data.db.AgentDatabase
import com.example.file.CodingProjectRepository
import com.example.file.FileAccessRepository
import com.example.permission.PermissionManager
import com.example.research.WebViewResearchEngine
import com.example.settings.SettingsPreferencesRepository
import com.example.tool.engine.ToolExecutionContext
import com.example.tool.impl.AgentTerminalEngine
import com.example.tool.impl.buildAppAgentTools
import com.example.tool.registry.ToolRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.eclipse.jdt.internal.compiler.parser.Parser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppAgentPipelineTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun mavenVersionAndRanges_handleQualifiersBuildMetadataAndStrictNoMatch() {
        assertTrue(MavenVersion("1.2.0-rc1") < MavenVersion("1.2.0-rc2"))
        assertTrue(MavenVersion("1.2.0-rc2") < MavenVersion("1.2.0"))
        assertTrue(MavenVersion("1.2.0-alpha1") < MavenVersion("1.2.0-beta1"))
        assertEquals(0, MavenVersion("1.2.0+build.42").compareTo(MavenVersion("1.2.0-final")))

        assertTrue(VersionRangeResolver.isRange("[1.0,2.0)"))
        assertTrue(VersionRangeResolver.isRange("1.12.+"))
        assertTrue(VersionRangeResolver.isRange("LATEST"))
        assertTrue(VersionRangeResolver.isRange("RELEASE"))

        // If no candidates match constraint, selectBest must return null rather than picking an out-of-range version
        assertNull(VersionRangeResolver.selectBest(listOf("1.0.0", "1.5.0"), "[2.0,3.0)"))
        assertEquals("1.9.2", VersionRangeResolver.selectBest(listOf("1.9.0", "1.9.2", "2.0.0"), "[1.0,2.0)"))

        val rich = RichVersionConstraint(
            require = "[1.0,2.0)",
            prefer = "1.5.0",
            rejects = listOf("1.5.0", "[1.8,)")
        )
        assertEquals("1.7.0", rich.selectVersion(listOf("1.5.0", "1.7.0", "1.8.0", "1.9.0")))
    }

    @Test
    fun gradleModuleParser_parsesRejectPreferStringVersionConstraintsCapabilitiesAndAvailableAt() {
        val json = """
        {
          "component": { "group": "com.example", "module": "lib", "version": "1.2.0" },
          "variants": [
            {
              "name": "releaseRuntimeElements-published",
              "attributes": {
                "org.gradle.usage": "java-runtime",
                "org.gradle.jvm.environment": "android",
                "org.gradle.libraryelements": "aar"
              },
              "capabilities": [
                { "group": "com.example", "name": "cap-core", "version": "1.2.0" }
              ],
              "dependencies": [
                {
                  "group": "com.dep",
                  "module": "core",
                  "version": { "requires": "[1.0,2.0)", "prefer": "1.4.0", "reject": ["1.3.0"] }
                },
                {
                  "group": "com.dep",
                  "module": "simple",
                  "version": "2.1.0"
                }
              ],
              "dependencyConstraints": [
                {
                  "group": "com.dep",
                  "module": "constrained",
                  "version": { "strictly": "3.0.0" }
                }
              ],
              "files": [
                { "name": "lib-1.2.0.aar", "url": "lib-1.2.0.aar", "size": 100 }
              ]
            },
            {
              "name": "kmpRedirectVariant",
              "attributes": { "org.gradle.usage": "java-api" },
              "available-at": { "url": "../../lib-android/1.2.0/lib-android-1.2.0.module", "group": "com.example", "module": "lib-android", "version": "1.2.0" }
            }
          ]
        }
        """.trimIndent()

        val parsed = GradleModuleParser.parse(json)!!
        assertEquals(2, parsed.variants.size)
        val best = parsed.bestVariantForSdk(targetMinSdk = 24, preferRuntime = true)!!
        assertEquals("releaseRuntimeElements-published", best.name)
        assertEquals(2, best.dependencies.size)
        assertEquals("1.4.0", best.dependencies[0].constraint.prefer)
        assertEquals(listOf("1.3.0"), best.dependencies[0].constraint.rejects)
        assertEquals("2.1.0", best.dependencies[1].constraint.require)
        assertEquals("3.0.0", best.dependencyConstraints[0].constraint.strictly)
        assertEquals("cap-core", best.capabilities[0].name)
        assertNotNull(parsed.variants[1].availableAt)
    }

    @Test
    fun pomParserAndGraphResolver_pruneStaleTransitivesOnVersionUpgrade() = runTest {
        val rootDir = tempFolder.newFolder("cache")
        val layout = CacheLayout(rootDir)
        val depCache = DependencyCache(layout)
        val repoMgr = RepositoryManager()
        val fetcher = HttpFetcherResilient(HttpFetcher())
        val modCache = ModuleCacheManager(layout, depCache, fetcher, repoMgr)

        // Seed BOM parent + BOM child
        depCache.putCachedPom(
            "com.bom", "parent-bom", "1.0.0",
            """<project><groupId>com.bom</groupId><artifactId>parent-bom</artifactId><version>1.0.0</version><packaging>pom</packaging>
               <properties><lib.ver>2.0.0</lib.ver></properties></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.bom", "child-bom", "1.0.0",
            """<project><parent><groupId>com.bom</groupId><artifactId>parent-bom</artifactId><version>1.0.0</version></parent>
               <groupId>com.bom</groupId><artifactId>child-bom</artifactId><version>1.0.0</version><packaging>pom</packaging>
               <dependencyManagement><dependencies>
                 <dependency><groupId>com.foo</groupId><artifactId>managed-lib</artifactId><version>${'$'}{lib.ver}</version></dependency>
               </dependencies></dependencyManagement></project>""".trimIndent()
        )

        // Root A depends on C:1.0.0 and B:1.0.0; C:1.0.0 depends on stale-only:1.0.0; B depends on C:2.0.0 (no stale-only!)
        depCache.putCachedPom(
            "com.test", "a", "1.0.0",
            """<project><groupId>com.test</groupId><artifactId>a</artifactId><version>1.0.0</version><packaging>aar</packaging>
               <dependencies>
                 <dependency><groupId>com.test</groupId><artifactId>c</artifactId><version>1.0.0</version></dependency>
                 <dependency><groupId>com.test</groupId><artifactId>b</artifactId><version>1.0.0</version></dependency>
               </dependencies></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.test", "b", "1.0.0",
            """<project><groupId>com.test</groupId><artifactId>b</artifactId><version>1.0.0</version><packaging>jar</packaging>
               <dependencies>
                 <dependency><groupId>com.test</groupId><artifactId>c</artifactId><version>2.0.0</version></dependency>
               </dependencies></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.test", "c", "1.0.0",
            """<project><groupId>com.test</groupId><artifactId>c</artifactId><version>1.0.0</version><packaging>jar</packaging>
               <dependencies>
                 <dependency><groupId>com.test</groupId><artifactId>stale-only</artifactId><version>1.0.0</version></dependency>
               </dependencies></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.test", "c", "2.0.0",
            """<project><groupId>com.test</groupId><artifactId>c</artifactId><version>2.0.0</version><packaging>jar</packaging>
               <dependencyManagement><dependencies>
                 <dependency><groupId>com.bom</groupId><artifactId>child-bom</artifactId><version>1.0.0</version><type>pom</type><scope>import</scope></dependency>
               </dependencies></dependencyManagement>
               <dependencies>
                 <dependency><groupId>com.foo</groupId><artifactId>managed-lib</artifactId></dependency>
               </dependencies></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.test", "stale-only", "1.0.0",
            """<project><groupId>com.test</groupId><artifactId>stale-only</artifactId><version>1.0.0</version><packaging>jar</packaging></project>""".trimIndent()
        )
        depCache.putCachedPom(
            "com.foo", "managed-lib", "2.0.0",
            """<project><groupId>com.foo</groupId><artifactId>managed-lib</artifactId><version>2.0.0</version><packaging>jar</packaging></project>""".trimIndent()
        )
        // Mark modules missing so offline resolve does not attempt network
        listOf("a:1.0.0", "b:1.0.0", "c:1.0.0", "c:2.0.0", "stale-only:1.0.0").forEach {
            val p = it.split(":")
            depCache.markModuleMissing("com.test", p[0], p[1])
        }
        depCache.markModuleMissing("com.foo", "managed-lib", "2.0.0")

        val pomParser = PomParser(modCache)
        val resolver = GraphResolver(modCache, pomParser, targetMinSdk = 24)
        val graph = resolver.resolve(listOf(DependencyRequest("com.test", "a", "1.0.0")))

        val coords = graph.resolvedArtifacts.map { it.coordinate }.toSet()
        assertTrue("Expected com.test:c:2.0.0, got $coords", "com.test:c:2.0.0" in coords)
        assertTrue("Expected BOM-parent managed-lib:2.0.0, got $coords", "com.foo:managed-lib:2.0.0" in coords)
        assertFalse("Stale transitive dep from c:1.0.0 must be pruned!", "com.test:stale-only:1.0.0" in coords)
        assertEquals(1, graph.conflicts.size)
        assertEquals("2.0.0", graph.conflicts[0].selectedVersion)
    }

    @Test
    fun capabilityResolver_removesKotlinStdlibLegacyShimsWhenModernStdlibPresent() {
        val list = listOf(
            ResolvedArtifact("org.jetbrains.kotlin", "kotlin-stdlib", "1.9.24", ArtifactType.JAR, Scope.COMPILE, "url"),
            ResolvedArtifact("org.jetbrains.kotlin", "kotlin-stdlib-jdk7", "1.8.22", ArtifactType.JAR, Scope.COMPILE, "url"),
            ResolvedArtifact("org.jetbrains.kotlin", "kotlin-stdlib-jdk8", "1.8.22", ArtifactType.JAR, Scope.COMPILE, "url")
        )
        val deduped = CapabilityResolver.deduplicateCapabilities(list)
        assertEquals(listOf("org.jetbrains.kotlin:kotlin-stdlib:1.9.24"), deduped.map { it.coordinate })
    }

    @Test
    fun libraryRGenerator_parsesStyleableNestedArraysWithoutTruncation() {
        val appRRoot = tempFolder.newFolder("app_r")
        val libRRoot = tempFolder.newFolder("lib_r")
        val appRFile = File(appRRoot, "com/example/app/R.java").apply { parentFile?.mkdirs() }
        appRFile.writeText(
            """
            package com.example.app;
            public final class R {
                public static final class attr {
                    public static final int colorPrimary = 0x7f030001;
                }
                public static final class styleable {
                    public static final int[] ActionBar = { 0x7f030001, 0x7f030002 };
                    public static final int ActionBar_title = 1;
                    public static final int[] MaterialButton = { 0x7f030003, 0x7f030004 };
                    public static final int MaterialButton_icon = 0;
                }
                public static final class id {
                    public static final int action_bar_title = 0x7f080055;
                }
            }
            """.trimIndent(),
            Charsets.UTF_8
        )

        val parsedIds = LibraryRGeneratorV3.parseRJavaIds(appRRoot, "com.example.app")
        // Verify entries AFTER the first int[] ActionBar = { ... } were still parsed!
        assertEquals("0x7f080055", parsedIds["id:action_bar_title"])
        assertEquals("{0x7f030003, 0x7f030004}", parsedIds["styleable[]:MaterialButton"])
        assertEquals("0", parsedIds["styleable:MaterialButton_icon"])
    }

    @Test
    fun styleThemeAndResourceMerger_preservesAndroidNamespaceAndAppOverrides() {
        val libRes = tempFolder.newFolder("lib_res").apply { File(this, "values").mkdirs() }
        val appRes = tempFolder.newFolder("app_res").apply { File(this, "values").mkdirs() }
        val mergedOut = tempFolder.newFolder("merged_res")

        File(libRes, "values/styles.xml").writeText(
            """
            <resources xmlns:tools="http://schemas.android.com/tools">
                <style name="Theme.MyApp" parent="Theme.Material3.DayNight.NoActionBar">
                    <item name="android:statusBarColor">@color/lib_status</item>
                    <item name="colorPrimary">@color/lib_primary</item>
                </style>
                <item type="id" name="slot" />
                <item type="dimen" name="slot">16dp</item>
                <declare-styleable name="CustomView">
                    <attr name="foo" format="string" tools:ignore="ResourceName" />
                </declare-styleable>
            </resources>
            """.trimIndent()
        )
        File(appRes, "values/themes.xml").writeText(
            """
            <resources xmlns:app="http://schemas.android.com/apk/res-auto">
                <style name="Theme.MyApp" parent="Theme.Material3.DayNight.NoActionBar">
                    <item name="colorPrimary">@color/app_primary</item>
                </style>
                <declare-styleable name="CustomView">
                    <attr name="bar" format="boolean" />
                </declare-styleable>
            </resources>
            """.trimIndent()
        )

        ResourceQualifierMerger.merge(listOf(libRes, appRes), mergedOut)
        val mergedValues = File(mergedOut, "values/values.xml").readText(Charsets.UTF_8)

        assertTrue("Must declare xmlns:android on <resources>", mergedValues.contains("xmlns:android=\"http://schemas.android.com/apk/res/android\""))
        assertTrue("Must preserve xmlns:app", mergedValues.contains("xmlns:app=\"http://schemas.android.com/apk/res-auto\""))
        assertTrue("Must preserve app override colorPrimary", mergedValues.contains("@color/app_primary"))
        assertFalse("Must override lib colorPrimary", mergedValues.contains("@color/lib_primary"))
        assertTrue("Must keep both item type=id and type=dimen with same name", mergedValues.contains("type=\"id\"") && mergedValues.contains("16dp"))
        assertTrue("Must merge declare-styleable attrs from lib and app", mergedValues.contains("name=\"foo\"") && mergedValues.contains("name=\"bar\""))
        assertFalse("Must strip tools:* attrs", mergedValues.contains("tools:ignore"))
    }

    @Test
    fun manifestMerger_mergesApplicationAttributesProvidersAndStripsTools() {
        val appManifest = tempFolder.newFile("app_manifest.xml")
        val libManifest = tempFolder.newFile("lib_manifest.xml")
        val outManifest = File(tempFolder.newFolder("merged_m"), "AndroidManifest.xml")

        appManifest.writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:tools="http://schemas.android.com/tools"
                package="com.example.notes">
                <application android:label="Notes">
                    <activity android:name=".MainActivity">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent()
        )
        libManifest.writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:tools="http://schemas.android.com/tools"
                package="androidx.core">
                <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
                <application android:appComponentFactory="androidx.core.app.CoreComponentFactory">
                    <provider
                        android:name="androidx.startup.InitializationProvider"
                        android:authorities="${'$'}{applicationId}.androidx-startup"
                        tools:node="merge">
                        <meta-data android:name="androidx.emoji2.text.EmojiCompatInitializer" android:value="androidx.startup" />
                    </provider>
                </application>
            </manifest>
            """.trimIndent()
        )

        ManifestMergerV2.merge(
            appManifest = appManifest,
            libraryManifests = listOf(libManifest),
            outputManifest = outManifest,
            packageName = "com.example.notes",
            minSdk = 24,
            targetSdk = 34,
            versionCode = 1,
            versionName = "1.0"
        )

        val mergedText = outManifest.readText(Charsets.UTF_8)
        assertTrue(mergedText.contains("androidx.core.app.CoreComponentFactory"))
        assertTrue(mergedText.contains("com.example.notes.androidx-startup"))
        assertTrue(mergedText.contains("android:exported=\"true\""))
        assertTrue(mergedText.contains("android:exported=\"false\""))
        assertTrue(mergedText.contains("POST_NOTIFICATIONS"))
        assertFalse("tools attributes should be stripped", mergedText.contains("tools:node"))
    }

    @Test
    fun duplicateClassDetectorAndProguardSanitizerAndViewBinding_workAccurately() {
        val jarsDir = tempFolder.newFolder("jars")
        val dedupOut = tempFolder.newFolder("dedup_out")
        val stubJar = File(jarsDir, "lib-stub-1.0.jar")
        val realJar = File(jarsDir, "lib-real-1.0.jar")
        val cleanJar = File(jarsDir, "clean-1.0.jar")

        fun writeJar(f: File, entries: Map<String, ByteArray>) {
            ZipOutputStream(FileOutputStream(f)).use { zos ->
                entries.forEach { (k, v) ->
                    zos.putNextEntry(ZipEntry(k))
                    zos.write(v)
                    zos.closeEntry()
                }
            }
        }
        writeJar(realJar, mapOf("com/foo/Helper.class" to byteArrayOf(1, 2, 3), "META-INF/services/Svc" to "real".toByteArray()))
        writeJar(stubJar, mapOf("com/foo/Helper.class" to byteArrayOf(9), "com/foo/OnlyStub.class" to byteArrayOf(8)))
        writeJar(cleanJar, mapOf("com/other/Other.class" to byteArrayOf(4, 5)))

        val filtered = DuplicateClassDetector.filterJars(listOf(stubJar, realJar, cleanJar), dedupOut)
        // cleanJar & realJar have no overlap before them so they don't need rewriting; stubJar has duplicate Helper.class removed
        assertTrue(filtered.any { it.canonicalPath == cleanJar.canonicalPath })
        assertTrue(filtered.any { it.canonicalPath == realJar.canonicalPath })
        val rewrittenStub = filtered.first { it.name.contains("lib-stub") }
        ZipFile(rewrittenStub).use { zf ->
            assertNull("Duplicate Helper.class should be stripped from lower-priority stub JAR", zf.getEntry("com/foo/Helper.class"))
            assertNotNull("Unique class should remain in rewritten stub JAR", zf.getEntry("com/foo/OnlyStub.class"))
        }

        val badRules = """
            -libraryjars /path/to/rt.jar
            -keep class com.example.Foo {
                public <init>();
            # Missing closing brace intentionally!
        """.trimIndent()
        val sanitized = ProguardRuleSanitizer.sanitize(badRules)
        assertFalse(sanitized.contains("-libraryjars"))
        assertTrue(sanitized.trimEnd().endsWith("}"))

        // ViewBinding generation check
        val resRoot = tempFolder.newFolder("vb_res").apply { File(this, "layout").mkdirs() }
        File(resRoot, "layout/activity_notes.xml").writeText(
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent">
                <TextView
                    android:id="@+id/note_title"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content" />
                <com.google.android.material.button.MaterialButton
                    android:id="@+id/save_btn"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content" />
            </LinearLayout>
            """.trimIndent()
        )
        val vbSrcOut = tempFolder.newFolder("vb_src")
        val count = ViewBindingGenerator.generate(listOf(resRoot), "com.example.notes", vbSrcOut)
        assertEquals(1, count)
        val generatedBinding = File(vbSrcOut, "com/example/notes/databinding/ActivityNotesBinding.java").readText(Charsets.UTF_8)
        assertTrue(generatedBinding.contains("public final android.widget.TextView noteTitle;"))
        assertTrue(generatedBinding.contains("public final com.google.android.material.button.MaterialButton saveBtn;"))
        assertTrue(generatedBinding.contains("public android.widget.LinearLayout getRoot()"))
        assertTrue(generatedBinding.contains("R.layout.activity_notes"))
    }

    @Test
    fun ecjParserBytecode_neverReferencesAndroidUnsupportedRuntimeVersion() {
        val parserBytes = Parser::class.java.classLoader!!
            .getResourceAsStream("org/eclipse/jdt/internal/compiler/parser/Parser.class")!!
            .readBytes()
        val text = parserBytes.toString(Charsets.ISO_8859_1)
        assertFalse(
            "ECJ Parser must not reference java/lang/Runtime\$Version (unsupported on Android ART)",
            text.contains("Runtime\$Version")
        )
    }

    @Test
    fun ecjD8R8AndSigning_compileJava8And17AndProduceVerifiedApk() {
        val androidJar = File("/opt/android/sdk/platforms/android-36/android.jar")
        val lambdaStubs = File("src/main/assets/toolchain/core-lambda-stubs.jar").takeIf { it.exists() }
            ?: File("app/src/main/assets/toolchain/core-lambda-stubs.jar")
        val desugarJar = File("src/main/assets/desugar/desugar_jdk_libs_nio.jar").takeIf { it.exists() }
            ?: File("app/src/main/assets/desugar/desugar_jdk_libs_nio.jar")
        val desugarJson = File("src/main/assets/desugar/desugar_jdk_libs_nio.json").takeIf { it.exists() }
            ?: File("app/src/main/assets/desugar/desugar_jdk_libs_nio.json")

        assertTrue("android.jar must exist for toolchain test", androidJar.exists())
        assertTrue("core-lambda-stubs.jar must exist", lambdaStubs.exists())
        assertTrue("desugar_jdk_libs_nio.jar must exist", desugarJar.exists())
        assertTrue("desugar_jdk_libs_nio.json must be the real config (>10KB)", desugarJson.exists() && desugarJson.length() > 10_000L)

        // 1. Java 8 compilation with lambdas
        val j8Src = tempFolder.newFolder("j8_src")
        val j8Out = tempFolder.newFolder("j8_out")
        val j8Work = tempFolder.newFolder("j8_work")
        val pkgDir8 = File(j8Src, "com/epsilon/calc").apply { mkdirs() }
        File(pkgDir8, "MainActivity.java").writeText(
            """
            package com.epsilon.calc;
            import android.app.Activity;
            import android.os.Bundle;
            import android.widget.TextView;
            public class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    Runnable r = () -> {
                        TextView tv = new TextView(this);
                        tv.setText("Calc " + (1 + 2));
                        setContentView(tv);
                    };
                    r.run();
                }
            }
            """.trimIndent(),
            Charsets.UTF_8
        )
        val ecj = EcjCompiler()
        val res8 = ecj.compile(
            sourceDirs = listOf(j8Src),
            outputClassesDir = j8Out,
            androidJar = androidJar,
            classpathJars = emptyList(),
            coreLambdaStubsJar = lambdaStubs,
            desugarJar = desugarJar,
            javaVersion = JavaVersion.JAVA_8,
            workDir = j8Work
        )
        assertTrue("Java 8 ECJ compile failed: ${res8.outputText}", res8.success)
        assertTrue(res8.compiledClassCount >= 1)

        // 2. Java 17 compilation with var, switch expressions, lambdas, and string concat
        val j17Src = tempFolder.newFolder("j17_src")
        val j17Out = tempFolder.newFolder("j17_out")
        val j17Work = tempFolder.newFolder("j17_work")
        val pkgDir17 = File(j17Src, "com/epsilon/calc").apply { mkdirs() }
        File(pkgDir17, "MainActivity.java").writeText(
            """
            package com.epsilon.calc;
            import android.app.Activity;
            import android.os.Bundle;
            import android.widget.TextView;
            public class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    var mode = 2;
                    var label = switch (mode) {
                        case 1 -> "Basic";
                        case 2 -> "Scientific " + mode;
                        default -> "Other";
                    };
                    Runnable r = () -> {
                        var tv = new TextView(this);
                        tv.setText(label);
                        setContentView(tv);
                    };
                    r.run();
                }
            }
            """.trimIndent(),
            Charsets.UTF_8
        )
        val res17 = ecj.compile(
            sourceDirs = listOf(j17Src),
            outputClassesDir = j17Out,
            androidJar = androidJar,
            classpathJars = emptyList(),
            coreLambdaStubsJar = lambdaStubs,
            desugarJar = desugarJar,
            javaVersion = JavaVersion.JAVA_17,
            workDir = j17Work
        )
        assertTrue("Java 17 ECJ compile failed: ${res17.outputText}", res17.success)
        assertTrue(res17.compiledClassCount >= 1)

        // 3. D8 dexing (Debug) with real desugar_jdk_libs_nio.json
        val d8DexDir = tempFolder.newFolder("d8_dex")
        val d8Work = tempFolder.newFolder("d8_work")
        val d8 = D8CompilerV2()
        val dexRes = d8.compileDex(
            classesDir = j17Out,
            programJars = emptyList(),
            classpathJars = emptyList(),
            androidJar = androidJar,
            desugarJar = desugarJar,
            desugarJsonFile = desugarJson,
            outputDexDir = d8DexDir,
            minSdk = 24,
            isRelease = false,
            proguardFiles = emptyList(),
            packageName = "com.epsilon.calc",
            workDir = d8Work
        )
        assertTrue("D8 dexing failed: ${dexRes.diagnosticsText}", dexRes.success)
        assertTrue(dexRes.dexFiles.isNotEmpty())

        // 4. R8 shrinking & dexing (Release)
        val r8DexDir = tempFolder.newFolder("r8_dex")
        val r8Work = tempFolder.newFolder("r8_work")
        val r8Res = d8.compileDex(
            classesDir = j17Out,
            programJars = emptyList(),
            classpathJars = emptyList(),
            androidJar = androidJar,
            desugarJar = desugarJar,
            desugarJsonFile = desugarJson,
            outputDexDir = r8DexDir,
            minSdk = 24,
            isRelease = true,
            proguardFiles = emptyList(),
            packageName = "com.epsilon.calc",
            workDir = r8Work
        )
        assertTrue("R8 dexing failed: ${r8Res.diagnosticsText}", r8Res.success)
        assertTrue(r8Res.dexFiles.isNotEmpty())

        // 5. Compile/Link resources with real AAPT2 + Package + Zipalign + Sign + Verify APK
        val aapt2Bin = File("/opt/android/sdk/build-tools/36.0.0/aapt2")
        val zipalignBin = File("/opt/android/sdk/build-tools/36.0.0/zipalign")
        assertTrue("aapt2 binary must exist", aapt2Bin.exists())
        assertTrue("zipalign binary must exist", zipalignBin.exists())

        val appManifest = tempFolder.newFile("AndroidManifest.xml").apply {
            writeText(
                """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                    package="com.epsilon.calc">
                    <application android:label="@string/app_name">
                        <activity android:name=".MainActivity" android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """.trimIndent(),
                Charsets.UTF_8
            )
        }
        val appRes = tempFolder.newFolder("apk_res").apply {
            File(this, "values").mkdirs()
            File(this, "values/strings.xml").writeText(
                """<resources><string name="app_name">Epsilon</string></resources>""",
                Charsets.UTF_8
            )
        }
        val aapt2 = Aapt2Wrapper(aapt2Bin)
        val appFlata = tempFolder.newFile("app_res.flata")
        val compileRes = aapt2.compileDir(appRes, appFlata)
        assertTrue("AAPT2 compile failed: ${compileRes.combinedOutput}", compileRes.isSuccess)

        val linkedResApk = tempFolder.newFile("linked-res.apk")
        val rJavaOut = tempFolder.newFolder("r_java_out")
        val rTxtOut = tempFolder.newFile("R.txt")
        val linkRes = aapt2.linkApp(
            manifestFile = appManifest,
            androidJar = androidJar,
            appFlata = appFlata,
            libraryFlatas = emptyList(),
            extraPackages = emptyList(),
            assetsDir = null,
            outputApk = linkedResApk,
            javaOutDir = rJavaOut,
            rTxtOut = rTxtOut,
            proguardRulesOut = null,
            minSdk = 24,
            targetSdk = 34,
            versionCode = 1,
            versionName = "1.0"
        )
        assertTrue("AAPT2 link failed: ${linkRes.combinedOutput}", linkRes.isSuccess)

        val unsignedApk = tempFolder.newFile("unsigned.apk")
        ApkPackager.packageApk(
            linkedResourceApk = linkedResApk,
            dexFiles = dexRes.dexFiles,
            jniLibsDir = null,
            extraJavaResources = emptyList(),
            outputApk = unsignedApk
        )
        val alignedApk = tempFolder.newFile("aligned.apk")
        val alignRes = ZipalignWrapper(zipalignBin).align(unsignedApk, alignedApk)
        assertTrue("Zipalign failed: ${alignRes.combinedOutput}", alignRes.isSuccess)

        val ksFile = tempFolder.newFile("test-debug.keystore")
        DebugKeystoreGenerator.generate(ksFile)
        val signedApk = tempFolder.newFile("signed.apk")
        ApkSigner.signApk(
            inputApk = alignedApk,
            outputApk = signedApk,
            keystoreInfo = KeystoreInfo(ksFile, "android", "androiddebugkey", "android"),
            minSdk = 24
        )
        val verifyRes = ApkVerifier.verify(signedApk)
        assertTrue("Signed APK verification failed: ${verifyRes.errors}", verifyRes.verified)
        assertEquals("com.epsilon.calc", verifyRes.summary?.packageName)
    }

    @Test
    fun repositoryManager_supportsFullCrudReorderToggleRemoveDefaultAndReset() {
        val mgr = RepositoryManager()
        assertEquals(3, mgr.all().size)
        assertEquals(listOf("google", "central", "jitpack"), mgr.active().map { it.id })

        // Add custom mirror & verify priority ordering + duplicate rejection
        val added = mgr.addCustom("Mirror One", "https://maven.example.com/repo/", priority = 15)
        assertNotNull(added)
        assertFalse(mgr.add(added!!.copy(id = "other_id"))) // duplicate URL rejected
        assertEquals(listOf("google", added.id, "central", "jitpack"), mgr.active().map { it.id })

        // Update custom repo
        val updated = mgr.update(added.id, name = "Mirror Prime", url = "https://mirror2.example.com/m2", priority = 5)
        assertNotNull(updated)
        assertEquals("Mirror Prime", updated!!.name)
        assertEquals("https://mirror2.example.com/m2", updated.normalizedBaseUrl())
        assertEquals(added.id, mgr.active().first().id)

        // Move down / move up
        assertTrue(mgr.moveDown(added.id))
        assertEquals("google", mgr.active().first().id)
        assertTrue(mgr.moveUp(added.id))
        assertEquals(added.id, mgr.active().first().id)

        // Disable / enable
        assertTrue(mgr.setEnabled("jitpack", false))
        assertFalse(mgr.active().any { it.id == "jitpack" })
        assertTrue(mgr.setEnabled("jitpack", true))
        assertTrue(mgr.active().any { it.id == "jitpack" })

        // Remove default repositories cleanly (including removing all)
        assertTrue(mgr.remove("jitpack"))
        assertTrue(mgr.remove("google"))
        assertTrue(mgr.remove("central"))
        assertTrue(mgr.remove(added.id))
        assertTrue("Removing all repos must leave list empty", mgr.all().isEmpty())
        assertTrue("Active repos must also be empty", mgr.active().isEmpty())

        // Reset defaults
        mgr.resetToDefaults()
        assertEquals(listOf("google", "central", "jitpack"), mgr.active().map { it.id })

        // Cache keys must change when active repository list or ConflictStrategy changes
        val keyA = GraphCacheKey(listOf("com.a:b:1.0"), 24, mgr.active().map { it.normalizedBaseUrl() }, ConflictStrategy.HIGHEST_WINS.name)
        val keyB = GraphCacheKey(listOf("com.a:b:1.0"), 24, mgr.active().reversed().map { it.normalizedBaseUrl() }, ConflictStrategy.HIGHEST_WINS.name)
        val keyC = GraphCacheKey(listOf("com.a:b:1.0"), 24, mgr.active().map { it.normalizedBaseUrl() }, ConflictStrategy.NEAREST_FIRST.name)
        assertNotEquals(keyA.toHash(), keyB.toHash())
        assertNotEquals(keyA.toHash(), keyC.toHash())
    }

    @Test
    fun dependencyInsightAndLock_computeShortestPathTreeAndVerifyMismatch() {
        val reqRoot = DependencyRequest("com.app", "feature", "1.0.0")
        val reqLeaf = DependencyRequest("com.shared", "core", "1.2.0", requestedBy = "com.app:feature:1.0.0")
        val artRoot = ResolvedArtifact(
            groupId = "com.app",
            artifactId = "feature",
            version = "1.0.0",
            type = ArtifactType.AAR,
            scope = Scope.COMPILE,
            repositoryUrl = "https://repo1.maven.org/maven2",
            sha256 = "aaa111",
            transitiveDeps = listOf(reqLeaf)
        )
        val artLeaf = ResolvedArtifact(
            groupId = "com.shared",
            artifactId = "core",
            version = "1.2.0",
            type = ArtifactType.JAR,
            scope = Scope.COMPILE,
            repositoryUrl = "https://dl.google.com/dl/android/maven2",
            sha256 = "bbb222"
        )
        val graph = ResolutionGraph(
            rootRequests = listOf(reqRoot),
            resolvedArtifacts = listOf(artRoot, artLeaf),
            conflicts = listOf(
                VersionConflict("com.shared", "core", listOf("1.0.0", "1.2.0"), "1.2.0", "HIGHEST_WINS")
            )
        )

        val insight = DependencyInsight.inspect(graph, "com.shared", "core")
        assertTrue(insight.isResolved)
        assertTrue(insight.paths.any { it.joinToString(" -> ").contains("com.app:feature:1.0.0 -> com.shared:core:1.2.0") })
        val report = insight.formatReport()
        assertTrue(report.contains("HIGHEST_WINS"))
        assertTrue(report.contains("1.0.0, 1.2.0"))

        val tree = DependencyInsight.formatTree(graph)
        assertTrue(tree.contains("com.app:feature:1.0.0 [AAR]"))
        assertTrue(tree.contains("com.shared:core:1.2.0 [JAR]"))

        val projDir = tempFolder.newFolder("lock_proj")
        DependencyLock.write(projDir, graph)
        assertEquals(DependencyLock.VerifyResult.Valid, DependencyLock.verify(projDir, graph))

        val driftedGraph = graph.copy(
            resolvedArtifacts = listOf(artRoot, artLeaf.copy(version = "1.3.0"))
        )
        val mismatch = DependencyLock.verify(projDir, driftedGraph)
        assertTrue(mismatch is DependencyLock.VerifyResult.Mismatch)
        assertTrue((mismatch as DependencyLock.VerifyResult.Mismatch).differences.any { it.contains("1.2.0") && it.contains("1.3.0") })
    }

    @Test
    fun libraryRGeneratorV3_validatesPackageAndDeduplicatesCollisions() {
        assertTrue(LibraryRGeneratorV3.isValidPackage("androidx.core"))
        assertFalse(LibraryRGeneratorV3.isValidPackage("bad..pkg"))
        assertFalse(LibraryRGeneratorV3.isValidPackage("123invalid.pkg"))

        val appRRoot = tempFolder.newFolder("app_r_dedup")
        val libRRoot = tempFolder.newFolder("lib_r_dedup")
        val aar1Dir = tempFolder.newFolder("aar1")
        val aar2Dir = tempFolder.newFolder("aar2")
        val rTxt1 = File(aar1Dir, "R.txt").apply {
            writeText("int id shared_btn 0x7f080001\nint string app_msg 0x7f100001\n", Charsets.UTF_8)
        }
        val rTxt2 = File(aar2Dir, "R.txt").apply {
            writeText("int id shared_btn 0x7f080002\n", Charsets.UTF_8)
        }
        val lib1 = ExtractedAar("com.x:one:1.0", "com.shared.pkg", aar1Dir, emptyList(), null, null, null, null, rTxt1, null)
        val lib2 = ExtractedAar("com.x:two:1.0", "com.shared.pkg", aar2Dir, emptyList(), null, null, null, null, rTxt2, null)
        val invalidLib = ExtractedAar("com.x:bad:1.0", "not..valid", aar2Dir, emptyList(), null, null, null, null, rTxt2, null)

        val generated = LibraryRGeneratorV3.generateForLibraries(
            appRJavaDir = appRRoot,
            appPackageName = "com.my.app",
            libraries = listOf(lib1, lib2, invalidLib),
            outputSrcDir = libRRoot
        )
        assertEquals(1, generated)
        val outJava = File(libRRoot, "com/shared/pkg/R.java").readText(Charsets.UTF_8)
        assertTrue(outJava.contains("public static int shared_btn = 0x7f080001;"))
        assertTrue("Colliding symbol with distinct value should be deduplicated cleanly", outJava.contains("public static int shared_btn_2 = 0x7f080002;"))
        assertFalse("Invalid package must not produce Java file", File(libRRoot, "not").exists())
    }

    @Test
    fun errorConsoleV3_parsesCategorizesAndSuggestsFixes() {
        val raw = """
            1. ERROR in /proj/src/MainActivity.java (at line 14)
               btn.setText(unknownVar);
               ^^^^^^^^^^
               cannot find symbol: unknownVar
            /proj/res/values/styles.xml:8: error: style Theme.Material3.DayNight not found
            Type androidx.core.R is defined multiple times in classes.dex and lib.jar
        """.trimIndent()
        val problems = ErrorConsoleV3.parseAll(raw)
        assertTrue(problems.size >= 3)
        assertTrue(problems.any { it.severity == ProblemSeverity.ERROR && it.line == 14 && !it.suggestion.isNullOrBlank() })
        assertTrue(problems.any { it.category == "RESOURCE" && it.message.contains("Theme.Material3") })
        val stats = ErrorConsoleV3.stats(problems)
        assertTrue(stats.errorCount >= 3)
    }

    @Test
    fun localIconRepository_browsesAddsTintsSanitizesAndCompilesWithAapt2() {
        val catalogDir = File("src/main/assets/icon_catalog").takeIf { it.exists() }
            ?: File("app/src/main/assets/icon_catalog")
        assertTrue("Bundled icon_catalog directory must exist at ${catalogDir.absolutePath}", catalogDir.exists())

        val repo = LocalIconRepository(localCatalogDir = catalogDir)
        val allIcons = repo.loadAll()
        assertTrue("Expected >= 130 local icons, found ${allIcons.size}", allIcons.size >= 130)

        val navPage = repo.browse(query = "home", category = "navigation", offset = 0, limit = 20)
        assertTrue("Expected at least one matching home navigation icon", navPage.icons.isNotEmpty())
        assertTrue(navPage.categories.isNotEmpty())

        val projDir = tempFolder.newFolder("icon_proj")
        val firstIcon = navPage.icons.first()
        val tintedResult = repo.addIconToProject(
            projectDir = projDir,
            iconIdOrName = firstIcon.id,
            targetName = "custom_home",
            tintColor = "#FF6200EE",
            overwrite = true
        )
        assertEquals("custom_home", tintedResult.drawableName)
        assertEquals("@drawable/custom_home", tintedResult.xmlReference)
        assertEquals("R.drawable.custom_home", tintedResult.javaReference)
        val tintedXml = File(tintedResult.absolutePath).readText(Charsets.UTF_8)
        assertTrue("Added icon XML must contain requested fillColor", tintedXml.contains("android:fillColor=\"#FF6200EE\""))

        // Reserved Java keyword target_name must sanitize safely into valid R.drawable.<name>
        val reservedResult = repo.addIconToProject(
            projectDir = projDir,
            iconIdOrName = firstIcon.id,
            targetName = "class",
            tintColor = null,
            overwrite = true
        )
        assertEquals("ic_class", reservedResult.drawableName)

        // Verify AAPT2 compiles and links the added vector drawables into valid R.java symbols
        val aapt2Bin = File("/opt/android/sdk/build-tools/36.0.0/aapt2")
        val androidJar = File("/opt/android/sdk/platforms/android-36/android.jar")
        assertTrue(aapt2Bin.exists() && androidJar.exists())

        val resDir = File(projDir, "app/src/main/res")
        File(resDir, "values").mkdirs()
        File(resDir, "values/strings.xml").writeText("<resources><string name=\"app_name\">IconTest</string></resources>")
        val manifest = File(projDir, "AndroidManifest.xml").apply {
            writeText(
                """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.icon.test">
                    <application android:label="@string/app_name" android:icon="@drawable/custom_home" />
                </manifest>
                """.trimIndent()
            )
        }
        val aapt2 = Aapt2Wrapper(aapt2Bin)
        val flata = tempFolder.newFile("icon_res.flata")
        val compileRes = aapt2.compileDir(resDir, flata)
        assertTrue("AAPT2 compile of local vector drawables failed: ${compileRes.combinedOutput}", compileRes.isSuccess)

        val rJavaOut = tempFolder.newFolder("icon_r_java")
        val linkRes = aapt2.linkApp(
            manifestFile = manifest,
            androidJar = androidJar,
            appFlata = flata,
            libraryFlatas = emptyList(),
            extraPackages = emptyList(),
            assetsDir = null,
            outputApk = tempFolder.newFile("icon_linked.apk"),
            javaOutDir = rJavaOut,
            rTxtOut = tempFolder.newFile("icon_R.txt"),
            proguardRulesOut = null,
            minSdk = 24,
            targetSdk = 36,
            versionCode = 1,
            versionName = "1.0"
        )
        assertTrue("AAPT2 link of local vector drawables failed: ${linkRes.combinedOutput}", linkRes.isSuccess)
        val rJavaText = File(rJavaOut, "com/icon/test/R.java").readText(Charsets.UTF_8)
        assertTrue("R.java must expose custom_home", rJavaText.contains("custom_home"))
        assertTrue("R.java must expose ic_class", rJavaText.contains("ic_class"))
    }

    @Test
    fun appAgentProjectManager_persistsCustomAndEmptyReposAndSyncsSession() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)

        val uniqueName = "SyncRepoTest_${System.currentTimeMillis()}"
        val (created, isNew) = manager.createOrOpenProject(
            projectName = uniqueName,
            packageName = "com.example.syncrepo",
            appName = "SyncRepo",
            defaultTargetSdk = 36,
            sessionKey = "session_1"
        )
        assertTrue(isNew)
        assertEquals(36, created.config.targetSdk)

        // Ensure another session syncs to this active project on first message
        manager.syncDefaultProjectToSession("session_2")
        assertEquals(uniqueName, manager.getActiveConfig(sessionKey = "session_2").projectName)
        assertEquals(uniqueName, codingRepo.getActiveProject("session_2"))

        // Add custom repo, then remove all repos and verify empty list survives disk reload (does NOT revert to DEFAULTS)
        val addRes = manager.manageRepositories(
            sessionKey = "session_2",
            action = "add",
            name = "Company Maven",
            url = "https://maven.company.local/releases",
            priority = 5
        )
        assertTrue(addRes.changed)
        assertEquals(4, addRes.summary.config.repositories.size)

        listOf("google", "central", "jitpack", addRes.affectedRepo!!.id).forEach { id ->
            manager.manageRepositories(sessionKey = "session_2", action = "remove", repoId = id)
        }
        val reloaded = manager.getActiveConfig(sessionKey = "session_2", explicitProjectName = uniqueName)
        assertTrue("Explicitly emptied repositories list must survive disk reload", reloaded.config.repositories.isEmpty())

        // Reset back to defaults
        val resetRes = manager.manageRepositories(sessionKey = "session_2", action = "reset_defaults")
        assertEquals(3, resetRes.summary.config.repositories.size)

        // Add bundled local icon into project's res/drawable/ via AppAgentProjectManager
        val page = manager.browseLocalIcons(query = "search", limit = 5)
        assertTrue(page.icons.isNotEmpty())
        val (_, addedIcons) = manager.addLocalIconsToProject(
            sessionKey = "session_2",
            iconRequests = listOf(Triple(page.icons.first().id, "app_search", "#FF123456")),
            overwrite = true
        )
        assertEquals(1, addedIcons.size)
        val expectedDrawableFile = File(created.rootDir, "app/src/main/res/drawable/app_search.xml")
        assertTrue("Added icon XML must exist inside project res/drawable", expectedDrawableFile.exists())
        assertTrue(expectedDrawableFile.readText(Charsets.UTF_8).contains("#FF123456"))

        created.rootDir.deleteRecursively()
    }

    @Test
    fun uiDesignGuideRepository_loadsCatalogFiltersTopicsAndReturnsSnippets() {
        val guideDir = File("src/main/assets/design_guide").takeIf { it.exists() }
            ?: File("app/src/main/assets/design_guide")
        assertTrue("Bundled design_guide directory must exist", guideDir.exists())

        val repo = UiDesignGuideRepository(localGuideDir = guideDir)
        val all = repo.loadAll()
        assertEquals("Expected comprehensive 15-topic English UI catalog", 15, all.size)

        // Verify enriched animation, canvas chart, states, forms, and adaptive layout topics exist in English
        val ids = all.map { it.id }.toSet()
        assertTrue("motion_and_microinteractions" in ids)
        assertTrue("custom_canvas_charts_and_gauges" in ids)
        assertTrue("states_skeletons_and_empty_views" in ids)
        assertTrue("forms_pickers_sliders_and_toggles" in ids)
        assertTrue("adaptive_grids_tablets_and_scrolling" in ids)
        assertTrue("iconography_badges_and_visual_assets" in ids)

        val animGuide = repo.getGuide(query = "animations pulse shake flip")
        assertTrue("Animation query should prioritize motion_and_microinteractions", animGuide.topics.first().id == "motion_and_microinteractions")
        assertTrue("Animation guide should contain multiple animation snippets", animGuide.topics.first().snippets.size >= 3)

        val chartGuide = repo.getGuide(query = "charts sparkline gauge")
        assertTrue("Chart query should return custom_canvas_charts_and_gauges", chartGuide.topics.any { it.id == "custom_canvas_charts_and_gauges" })

        val calcGuide = repo.getGuide(appType = "calculator", query = "keypad dark ripple")
        assertTrue("Calculator UI query should return matched topics", calcGuide.topics.isNotEmpty())
        assertTrue(
            "Calculator guide should include principles and snippets",
            calcGuide.topics.any { it.principles.isNotEmpty() && it.snippets.isNotEmpty() }
        )

        val exactTopic = repo.getGuide(topicId = "buttons_ripples_and_inputs", includeSnippets = false)
        assertEquals(1, exactTopic.topics.size)
        assertEquals("buttons_ripples_and_inputs", exactTopic.topics.first().id)
        assertTrue("includeSnippets=false should omit snippets", exactTopic.topics.first().snippets.isEmpty())
    }

    @Test
    fun buildCancellationToken_firesAbortHooksAndThrowsCancellation() {
        val token = BuildCancellationToken()
        var aborted = false
        val reg = token.registerAbortHook { aborted = true }
        assertFalse(token.isCancelled)
        token.throwIfCancelled()

        token.cancel(byUser = true)
        assertTrue(token.isCancelled)
        assertTrue(token.isCancelledByUser)
        assertTrue(aborted)
        reg.close()

        var threw = false
        try {
            token.throwIfCancelled()
        } catch (_: CancellationException) {
            threw = true
        }
        assertTrue("Cancelled token must throw CancellationException", threw)
    }

    @Test
    fun appAgentProjectManager_tracksReadinessStatusSnapshotAndUserCancel() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)

        val projName = "StatusReadyTest_${System.currentTimeMillis()}"
        val sessionId = "status_session_${System.currentTimeMillis()}"
        val (created, _) = manager.createOrOpenProject(
            projectName = projName,
            packageName = "com.example.statusready",
            appName = "StatusReady",
            sessionKey = sessionId
        )
        assertFalse("New unbuilt project must not be readyForBuild initially", created.isReadyForBuild)

        // Confirm app_get_status & app_mark_ready_for_build & app_get_ui_design_guide tools
        val tools = buildAppAgentTools(manager).associateBy { it.manifest.toolId }
        val ctx = ToolExecutionContext(
            appContext = context,
            taskId = "task_1",
            stepId = "step_1",
            conversationId = sessionId,
            executionId = "exec_1",
            isAppAgentSession = true
        )

        val statusBefore = tools.getValue("app_get_status").execute(JSONObject(), ctx)
        assertTrue(statusBefore.success)
        assertTrue(statusBefore.structuredJson.getBoolean("has_active_project"))
        assertFalse(statusBefore.structuredJson.getJSONObject("active_project").getBoolean("ready_for_build"))
        assertTrue(statusBefore.structuredJson.getJSONObject("project_files").getJSONArray("java_files").length() >= 1)

        val readyOut = tools.getValue("app_mark_ready_for_build").execute(
            JSONObject().put("ready", true).put("summary", "All screens and logic wired"),
            ctx
        )
        assertTrue(readyOut.success)
        assertTrue(readyOut.structuredJson.getBoolean("ready_for_build"))

        val reloadedAfterReady = manager.getActiveConfig(sessionKey = sessionId)
        assertTrue("Active summary must reflect AI readiness confirmation", reloadedAfterReady.isReadyForBuild)
        assertEquals("All screens and logic wired", reloadedAfterReady.config.readyForBuildNote)

        val guideOut = tools.getValue("app_get_ui_design_guide").execute(
            JSONObject().put("app_type", "scientific calculator").put("limit", 3),
            ctx
        )
        assertTrue(guideOut.success)
        assertTrue(guideOut.structuredJson.getJSONArray("topics").length() >= 1)

        // Simulate user cancellation during a stale/active build and inspect quick context + snapshot
        val cancelField = AppAgentProjectManager::class.java.getDeclaredField("currentBuildProjectDir")
        cancelField.isAccessible = true
        cancelField.set(manager, created.rootDir)
        val buildStateField = AppAgentProjectManager::class.java.getDeclaredField("_buildState")
        buildStateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val mutableState = buildStateField.get(manager) as kotlinx.coroutines.flow.MutableStateFlow<BuildForegroundState>
        mutableState.value = BuildForegroundState(isBuilding = true, projectName = projName, currentPhase = BuildPhase.DEX_R8)

        manager.cancelBuild(byUser = true)
        assertFalse("cancelBuild must clear stuck isBuilding flag", manager.buildState.value.isBuilding)
        assertEquals(BuildPhase.CANCELLED, manager.buildState.value.currentPhase)

        val statusAfterCancel = tools.getValue("app_get_status").execute(JSONObject(), ctx)
        assertTrue(statusAfterCancel.success)
        assertTrue(statusAfterCancel.structuredJson.getJSONObject("last_build").getBoolean("cancelled_by_user"))

        val quickCtx = manager.getQuickPromptStatusContext(sessionKey = sessionId)
        assertTrue("Quick context should tell AI about active project and user cancel", quickCtx.contains(projName) && quickCtx.contains("CANCELLED"))

        created.rootDir.deleteRecursively()
    }

    @Test
    fun applyGeneratedIconAssets_writesAdaptiveAndLegacyMipmapsAndLinksCleanlyWithAapt2() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)

        val projName = "GenIconAapt2Test_${System.currentTimeMillis()}"
        val sessionId = "icon_gen_session_${System.currentTimeMillis()}"
        val (created, _) = manager.createOrOpenProject(
            projectName = projName,
            packageName = "com.example.genicon",
            appName = "GenIconApp",
            sessionKey = sessionId
        )

        // Draw a 256x256 synthetic bitmap with a warm amber center emblem on a deep navy background
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(18, 28, 48))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(245, 158, 11) }
        canvas.drawCircle(128f, 128f, 72f, paint)

        val launcherResult = manager.applyGeneratedIconAssets(
            sessionKey = sessionId,
            bitmap = bmp,
            targetMode = "launcher"
        )
        assertEquals("launcher", launcherResult.targetMode)
        assertEquals("@mipmap/ic_launcher", launcherResult.xmlReference)
        assertEquals("R.mipmap.ic_launcher", launcherResult.javaReference)
        assertTrue("Sampled background hex must match #RRGGBB", Regex("^#[0-9A-F]{6}$").matches(launcherResult.backgroundHex))
        assertTrue(File(created.rootDir, "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/drawable-nodpi/ic_launcher_generated_fg.png").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/drawable/ic_launcher_generated_bg.xml").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml").exists())

        val drawableResult = manager.applyGeneratedIconAssets(
            sessionKey = sessionId,
            bitmap = bmp,
            targetMode = "drawable",
            drawableName = "Hero Artwork!"
        )
        assertEquals("drawable", drawableResult.targetMode)
        assertEquals("@drawable/hero_artwork", drawableResult.xmlReference)
        assertEquals("R.drawable.hero_artwork", drawableResult.javaReference)
        assertTrue(File(created.rootDir, "app/src/main/res/drawable-nodpi/hero_artwork.png").exists())

        // Compile & link with real AAPT2 to verify zero resource duplicate collisions
        val aapt2Bin = File("/opt/android/sdk/build-tools/36.0.0/aapt2")
        val androidJar = File("/opt/android/sdk/platforms/android-36/android.jar")
        assertTrue(aapt2Bin.exists() && androidJar.exists())

        val resDir = File(created.rootDir, "app/src/main/res")
        val manifest = File(created.rootDir, "app/src/main/AndroidManifest.xml")
        val aapt2 = Aapt2Wrapper(aapt2Bin)
        val flata = tempFolder.newFile("gen_icon_res.flata")
        val compileRes = aapt2.compileDir(resDir, flata)
        assertTrue("AAPT2 compile of generated launcher + drawable failed: ${compileRes.combinedOutput}", compileRes.isSuccess)

        val rJavaOut = tempFolder.newFolder("gen_icon_r_java")
        val linkRes = aapt2.linkApp(
            manifestFile = manifest,
            androidJar = androidJar,
            appFlata = flata,
            libraryFlatas = emptyList(),
            extraPackages = emptyList(),
            assetsDir = null,
            outputApk = tempFolder.newFile("gen_icon_linked.apk"),
            javaOutDir = rJavaOut,
            rTxtOut = tempFolder.newFile("gen_icon_R.txt"),
            proguardRulesOut = null,
            minSdk = 24,
            targetSdk = 34,
            versionCode = 1,
            versionName = "1.0"
        )
        assertTrue("AAPT2 link of generated launcher + drawable failed: ${linkRes.combinedOutput}", linkRes.isSuccess)
        val rJavaText = File(rJavaOut, "com/example/genicon/R.java").readText(Charsets.UTF_8)
        assertTrue("R.java must contain ic_launcher_generated_fg", rJavaText.contains("ic_launcher_generated_fg"))
        assertTrue("R.java must contain hero_artwork", rJavaText.contains("hero_artwork"))

        created.rootDir.deleteRecursively()
    }

    @Test
    fun appGenerateAppIconTool_respectsSettingsToggleAndRegistryIsolation() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val settingsRepo = SettingsPreferencesRepository(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)
        val registry = ToolRegistry(
            appContext = context,
            fileRepo = fileRepo,
            webEngine = WebViewResearchEngine(context, db.governanceDao(), allowOffscreenWebView = false),
            permissionManager = PermissionManager(context, db.governanceDao()),
            settingsRepo = settingsRepo,
            memoryDao = db.memoryDao(),
            conversationDao = db.conversationDao(),
            governanceDao = db.governanceDao(),
            audioService = com.example.ai.providers.AudioGenerationService(context),
            appAgentProjectManager = manager
        )

        // Present when App Agent mode + icon gen enabled
        val appEnabledTools = registry.getCallableTools(
            disabledToolIds = emptySet(),
            isAppAgentMode = true,
            appAgentIconGenEnabled = true
        )
        assertTrue(appEnabledTools.any { it.manifest.toolId == "app_generate_app_icon" })
        assertTrue(appEnabledTools.any { it.manifest.toolId == "app_generate_image" })
        assertTrue(appEnabledTools.any { it.manifest.toolId == "app_download_asset" })
        // Excluded when disabled in App Agent Studio settings (app_download_asset remains available)
        val appDisabledTools = registry.getCallableTools(
            disabledToolIds = emptySet(),
            isAppAgentMode = true,
            appAgentIconGenEnabled = false
        )
        assertFalse(appDisabledTools.any { it.manifest.toolId == "app_generate_app_icon" })
        assertFalse(appDisabledTools.any { it.manifest.toolId == "app_generate_image" })
        assertTrue(appDisabledTools.any { it.manifest.toolId == "app_download_asset" })
        // Excluded outside App Agent mode
        val outsideTools = registry.getCallableTools(
            disabledToolIds = emptySet(),
            isAppAgentMode = false,
            appAgentIconGenEnabled = true
        )
        assertFalse(outsideTools.any { it.manifest.toolId == "app_generate_app_icon" })
        assertFalse(outsideTools.any { it.manifest.toolId == "app_generate_image" })
        assertFalse(outsideTools.any { it.manifest.toolId == "app_download_asset" })

        // Executing both image tools while setting is disabled returns clean error
        settingsRepo.setAppAgentIconGenConfig(false, "pollinations_free", "flux", "flat minimal")
        val tools = buildAppAgentTools(manager, settingsRepo = settingsRepo).associateBy { it.manifest.toolId }
        val disabledIconOut = tools.getValue("app_generate_app_icon").execute(
            JSONObject().put("prompt", "Blue minimalist weather sun icon"),
            ToolExecutionContext(
                appContext = context,
                taskId = "t1",
                stepId = "s1",
                conversationId = "s_disabled",
                executionId = "e1",
                isAppAgentSession = true
            )
        )
        assertFalse(disabledIconOut.success)
        assertTrue(disabledIconOut.summaryForModel.contains("disabled", ignoreCase = true))

        val disabledImgOut = tools.getValue("app_generate_image").execute(
            JSONObject().put("prompt", "Cozy café interior hero banner"),
            ToolExecutionContext(
                appContext = context,
                taskId = "t2",
                stepId = "s2",
                conversationId = "s_disabled",
                executionId = "e2",
                isAppAgentSession = true
            )
        )
        assertFalse(disabledImgOut.success)
        assertTrue(disabledImgOut.summaryForModel.contains("disabled", ignoreCase = true))

        // Restore default enabled state
        settingsRepo.setAppAgentIconGenConfig(true, "", "", "")
    }

    @Test
    fun appPreflightChecker_catchesErrorsAndGatesReadinessAndBuildFastFail() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)

        val projName = "PreflightTest_${System.currentTimeMillis()}"
        val sessionId = "preflight_session_${System.currentTimeMillis()}"
        val pkg = "com.example.preflighttest"
        val (created, _) = manager.createOrOpenProject(
            projectName = projName,
            packageName = pkg,
            appName = "PreflightApp",
            sessionKey = sessionId
        )

        val tools = buildAppAgentTools(manager).associateBy { it.manifest.toolId }
        val ctx = ToolExecutionContext(
            appContext = context,
            taskId = "pf_task",
            stepId = "pf_step",
            conversationId = sessionId,
            executionId = "pf_exec",
            isAppAgentSession = true
        )

        // 1. Clean template project must pass preflight with 0 errors
        val cleanOut = tools.getValue("app_preflight_check").execute(JSONObject(), ctx)
        assertTrue("Clean template should pass preflight: ${cleanOut.summaryForModel}", cleanOut.success)
        assertEquals(0, cleanOut.structuredJson.getInt("error_count"))

        // 2. Introduce every core error category:
        //    a) Missing @drawable, @string, @color in XML layout
        val layoutFile = File(created.rootDir, "app/src/main/res/layout/activity_main.xml")
        layoutFile.writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/missing_bg_color"
    android:orientation="vertical">
    <TextView
        android:id="@+id/titleText"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/missing_title_str" />
    <ImageView
        android:layout_width="24dp"
        android:layout_height="24dp"
        android:src="@drawable/ic_missing_icon" />
</LinearLayout>""",
            Charsets.UTF_8
        )

        //    b) Malformed XML file in res/drawable/
        val drawableDir = File(created.rootDir, "app/src/main/res/drawable").apply { mkdirs() }
        File(drawableDir, "broken_shape.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#FFFFFF"
</shape>""",
            Charsets.UTF_8
        )

        //    c) Duplicate resource name in same drawable bucket
        File(drawableDir, "dup_badge.xml").writeText(
            """<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#000000" /></shape>""",
            Charsets.UTF_8
        )
        File(drawableDir, "dup_badge.png").writeBytes(byteArrayOf(1, 2, 3))

        //    d) Subpackage Java Activity that is unregistered in Manifest, mismatches package, and lacks root R import
        val subPkgDir = File(created.rootDir, "app/src/main/java/${pkg.replace('.', '/')}/ui").apply { mkdirs() }
        File(subPkgDir, "DetailActivity.java").writeText(
            """package com.wrong.otherpkg;

import android.app.Activity;
import android.os.Bundle;

public class DetailActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
    }
}""",
            Charsets.UTF_8
        )

        val brokenReport = AppAgentPreflightChecker.analyze(created.rootDir, created.config)
        assertFalse("Broken project must fail preflight", brokenReport.passed)
        val cats = brokenReport.issues.map { it.category }.toSet()
        assertTrue("Expected RESOURCE_REF", PreflightCategory.RESOURCE_REF in cats)
        assertTrue("Expected XML_SYNTAX", PreflightCategory.XML_SYNTAX in cats)
        assertTrue("Expected RESOURCE_DUPLICATE", PreflightCategory.RESOURCE_DUPLICATE in cats)
        assertTrue("Expected JAVA_PACKAGE", PreflightCategory.JAVA_PACKAGE in cats)
        assertTrue("Expected R_IMPORT", PreflightCategory.R_IMPORT in cats)
        assertTrue("Expected ACTIVITY_REGISTRATION", PreflightCategory.ACTIVITY_REGISTRATION in cats)

        // 3. app_mark_ready_for_build(ready=true) must BLOCK unlocking Build APK when preflight fails
        val blockedReady = tools.getValue("app_mark_ready_for_build").execute(JSONObject().put("ready", true), ctx)
        assertFalse("app_mark_ready_for_build must fail when preflight has errors", blockedReady.success)
        assertFalse(blockedReady.structuredJson.getBoolean("ready_for_build"))
        assertFalse(manager.getActiveConfig(sessionKey = sessionId).isReadyForBuild)

        // 4. app_build_apk must fail fast without running heavy toolchain when preflight fails
        val fastFailBuild = tools.getValue("app_build_apk").execute(JSONObject(), ctx)
        assertFalse(fastFailBuild.success)
        assertTrue(fastFailBuild.structuredJson.optBoolean("preflight_failed", false))
        assertEquals("PREFLIGHT_CHECK", fastFailBuild.structuredJson.optString("failed_phase"))

        // 5. Fix all issues cleanly and confirm preflight + mark_ready_for_build succeed
        File(created.rootDir, "app/src/main/res/drawable/broken_shape.xml").delete()
        File(created.rootDir, "app/src/main/res/drawable/dup_badge.png").delete()
        File(created.rootDir, "app/src/main/res/values/colors.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="primary">#6366F1</color>
    <color name="missing_bg_color">#0B1120</color>
</resources>""",
            Charsets.UTF_8
        )
        File(created.rootDir, "app/src/main/res/values/strings.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">PreflightApp</string>
    <string name="missing_title_str">Hello</string>
</resources>""",
            Charsets.UTF_8
        )
        File(created.rootDir, "app/src/main/res/drawable/ic_missing_icon.xml").writeText(
            """<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#FFFFFF" /></shape>""",
            Charsets.UTF_8
        )
        File(subPkgDir, "DetailActivity.java").writeText(
            """package $pkg.ui;

import android.app.Activity;
import android.os.Bundle;
import $pkg.R;

public class DetailActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
    }
}""",
            Charsets.UTF_8
        )
        val manifestFile = File(created.rootDir, "app/src/main/AndroidManifest.xml")
        manifestFile.writeText(
            manifestFile.readText(Charsets.UTF_8).replace(
                "</application>",
                "        <activity android:name=\".ui.DetailActivity\" android:exported=\"false\" />\n    </application>"
            ),
            Charsets.UTF_8
        )

        val fixedReady = tools.getValue("app_mark_ready_for_build").execute(
            JSONObject().put("ready", true).put("summary", "Fixed all preflight issues"),
            ctx
        )
        assertTrue("Fixed project must pass preflight & unlock readiness: ${fixedReady.summaryForModel}", fixedReady.success)
        assertTrue(fixedReady.structuredJson.getBoolean("ready_for_build"))
        assertTrue(manager.getActiveConfig(sessionKey = sessionId).isReadyForBuild)

        created.rootDir.deleteRecursively()
    }

    @Test
    fun inAppImageAndDownloadAsset_persistSafelyAvoidCollisionsAndBlockSsrf() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val manager = AppAgentProjectManager(context, codingRepo, terminal)

        val projName = "MediaAssetsTest_${System.currentTimeMillis()}"
        val sessionId = "media_session_${System.currentTimeMillis()}"
        val (created, _) = manager.createOrOpenProject(
            projectName = projName,
            packageName = "com.example.mediatest",
            appName = "MediaTest",
            sessionKey = sessionId
        )

        // 1. applyGeneratedInAppImage -> drawable-nodpi with collision cleanup & overwrite=false guard
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(24, 96, 180))
        }
        val legacyXml = File(created.rootDir, "app/src/main/res/drawable/hero_banner.xml").apply {
            parentFile?.mkdirs()
            writeText("<shape/>", Charsets.UTF_8)
        }
        val imgRes = manager.applyGeneratedInAppImage(
            sessionKey = sessionId,
            bitmap = bmp,
            targetLocation = "drawable",
            drawableName = "Hero Banner.png",
            format = "jpeg",
            maxSidePx = 512,
            overwrite = true
        )
        assertEquals("hero_banner", imgRes.resourceName)
        assertEquals("@drawable/hero_banner", imgRes.xmlReference)
        assertEquals("R.drawable.hero_banner", imgRes.javaReference)
        assertEquals("jpeg", imgRes.format)
        assertEquals(512, imgRes.width)
        assertEquals(288, imgRes.height)
        assertTrue(imgRes.overwritten)
        assertFalse("Old colliding XML in res/drawable must be deleted", legacyXml.exists())
        assertTrue(File(created.rootDir, imgRes.relativePath).exists())

        val noOverwriteImgErr = runCatching {
            manager.applyGeneratedInAppImage(
                sessionKey = sessionId,
                bitmap = bmp,
                targetLocation = "drawable",
                drawableName = "hero_banner",
                overwrite = false
            )
        }.exceptionOrNull()
        assertNotNull(noOverwriteImgErr)

        // 2. applyGeneratedInAppImage -> assets & path traversal protection
        val assetImg = manager.applyGeneratedInAppImage(
            sessionKey = sessionId,
            bitmap = bmp,
            targetLocation = "assets",
            assetPath = "cards/welcome_bg.png",
            format = "png"
        )
        assertEquals("assets://cards/welcome_bg.png", assetImg.javaReference)
        assertTrue(File(created.rootDir, "app/src/main/assets/cards/welcome_bg.png").exists())
        val traversalImgErr = runCatching {
            manager.applyGeneratedInAppImage(
                sessionKey = sessionId,
                bitmap = bmp,
                targetLocation = "assets",
                assetPath = "../escape.png"
            )
        }.exceptionOrNull()
        assertNotNull(traversalImgErr)

        // 3. saveDownloadedAssetFile -> raw, font, assets, collision cleanup, executable blocking
        val fakeMp3 = byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 10)
        val rawRes = manager.saveDownloadedAssetFile(
            sessionKey = sessionId,
            bytes = fakeMp3,
            targetLocation = "raw",
            resourceName = "Rain Sound 01.mp3",
            fileExtension = "mp3"
        )
        assertEquals("rain_sound_01", rawRes.resourceName)
        assertEquals("@raw/rain_sound_01", rawRes.xmlReference)
        assertEquals("R.raw.rain_sound_01", rawRes.javaReference)
        assertTrue(File(created.rootDir, rawRes.relativePath).exists())

        // Same resource name with different extension should replace old extension when overwrite=true
        val rawUpdated = manager.saveDownloadedAssetFile(
            sessionKey = sessionId,
            bytes = byteArrayOf('O'.code.toByte(), 'g'.code.toByte(), 'g'.code.toByte(), 'S'.code.toByte(), 0),
            targetLocation = "raw",
            resourceName = "rain_sound_01",
            fileExtension = "ogg",
            overwrite = true
        )
        assertTrue(rawUpdated.overwritten)
        assertFalse(File(created.rootDir, "app/src/main/res/raw/rain_sound_01.mp3").exists())
        assertTrue(File(created.rootDir, "app/src/main/res/raw/rain_sound_01.ogg").exists())

        // Executable artifact extensions must always be rejected
        val exeErr = runCatching {
            manager.saveDownloadedAssetFile(
                sessionKey = sessionId,
                bytes = byteArrayOf(1, 2, 3, 4),
                targetLocation = "assets",
                assetPath = "plugins/payload.dex",
                fileExtension = "dex"
            )
        }.exceptionOrNull()
        assertNotNull(exeErr)

        // 4. app_get_status must surface raw_files & asset_files
        val tools = buildAppAgentTools(manager).associateBy { it.manifest.toolId }
        val ctx = ToolExecutionContext(
            appContext = context,
            taskId = "ma_task",
            stepId = "ma_step",
            conversationId = sessionId,
            executionId = "ma_exec",
            isAppAgentSession = true
        )
        val statusOut = tools.getValue("app_get_status").execute(JSONObject(), ctx)
        assertTrue(statusOut.success)
        val filesJson = statusOut.structuredJson.getJSONObject("project_files")
        val rawArr = filesJson.getJSONArray("raw_files")
        val rawList = (0 until rawArr.length()).map { rawArr.getString(it) }
        val assetArr = filesJson.getJSONArray("asset_files")
        val assetList = (0 until assetArr.length()).map { assetArr.getString(it) }
        assertTrue("Expected rain_sound_01.ogg in $rawList", rawList.any { it.endsWith("rain_sound_01.ogg") })
        assertTrue("Expected cards/welcome_bg.png in $assetList", assetList.any { it.endsWith("cards/welcome_bg.png") })

        // 5. app_download_asset must block non-HTTPS, localhost, private IPs, and bad locations
        val dlTool = tools.getValue("app_download_asset")
        assertFalse(dlTool.execute(JSONObject().put("url", ""), ctx).success)
        val httpOut = dlTool.execute(JSONObject().put("url", "http://example.com/sound.mp3"), ctx)
        assertFalse(httpOut.success)
        assertTrue(httpOut.summaryForModel.contains("HTTPS", ignoreCase = true))

        val loopbackOut = dlTool.execute(JSONObject().put("url", "https://127.0.0.1/secret.json"), ctx)
        assertFalse(loopbackOut.success)
        val privateIpOut = dlTool.execute(JSONObject().put("url", "https://192.168.1.10/audio.mp3"), ctx)
        assertFalse(privateIpOut.success)
        val localhostOut = dlTool.execute(JSONObject().put("url", "https://localhost/file.mp3"), ctx)
        assertFalse(localhostOut.success)
        val badLocOut = dlTool.execute(
            JSONObject().put("url", "https://example.com/a.mp3").put("target_location", "mipmap"),
            ctx
        )
        assertFalse(badLocOut.success)

        // 6. app_generate_image rejects blank prompt cleanly
        val emptyImgOut = tools.getValue("app_generate_image").execute(JSONObject().put("prompt", "   "), ctx)
        assertFalse(emptyImgOut.success)

        created.rootDir.deleteRecursively()
    }

    @Test
    fun settingsRepository_persistsAppAgentTimeoutUpTo4000sAndClampsRange() = runTest {
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = SettingsPreferencesRepository(context)

        val initial = repo.settingsFlow.first()
        assertEquals(1_000_000L, initial.appAgentToolTimeoutMs)

        repo.setAppAgentLimits(
            maxSteps = 150,
            maxRetries = 3,
            maxBuildFixAttempts = 5,
            toolTimeoutMs = 4_000_000L
        )
        assertEquals(4_000_000L, repo.settingsFlow.first().appAgentToolTimeoutMs)

        // Above max clamps to 4000s
        repo.setAppAgentLimits(
            maxSteps = 150,
            maxRetries = 3,
            maxBuildFixAttempts = 5,
            toolTimeoutMs = 9_500_000L
        )
        assertEquals(4_000_000L, repo.settingsFlow.first().appAgentToolTimeoutMs)

        // Below min clamps to 30s
        repo.setAppAgentLimits(
            maxSteps = 150,
            maxRetries = 3,
            maxBuildFixAttempts = 5,
            toolTimeoutMs = 5_000L
        )
        assertEquals(30_000L, repo.settingsFlow.first().appAgentToolTimeoutMs)

        // App build tool manifest defaults to 1000s as well
        val db = AgentDatabase.getInstance(context)
        val fileRepo = FileAccessRepository(context, db.governanceDao())
        val codingRepo = CodingProjectRepository(fileRepo)
        val terminal = AgentTerminalEngine(fileRepo, context)
        val dummyManager = AppAgentProjectManager(context, codingRepo, terminal)
        val buildTool = buildAppAgentTools(dummyManager).first { it.manifest.toolId == "app_build_apk" }
        assertEquals(1_000_000L, buildTool.manifest.timeoutMs)
    }
}
