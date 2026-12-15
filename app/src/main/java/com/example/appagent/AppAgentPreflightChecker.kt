package com.example.appagent

import com.example.appagent.model.AppProjectConfig
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader

enum class PreflightSeverity {
    ERROR,
    WARNING
}

enum class PreflightCategory {
    XML_SYNTAX,
    RESOURCE_REF,
    RESOURCE_DUPLICATE,
    MANIFEST,
    ACTIVITY_REGISTRATION,
    JAVA_PACKAGE,
    R_IMPORT,
    SYNTAX_SANITY
}

data class PreflightIssue(
    val severity: PreflightSeverity,
    val category: PreflightCategory,
    val title: String,
    val message: String,
    val filePath: String,
    val line: Int? = null,
    val fixHint: String? = null
)

data class PreflightStats(
    val xmlFilesScanned: Int,
    val javaFilesScanned: Int,
    val resourceDefsCount: Int,
    val activityClassesCount: Int,
    val declaredActivitiesCount: Int,
    val durationMs: Long
)

data class PreflightReport(
    val passed: Boolean,
    val errorCount: Int,
    val warningCount: Int,
    val issues: List<PreflightIssue>,
    val stats: PreflightStats
)

/**
 * Lightweight, deterministic static sanity checker that runs in milliseconds before
 * launching the heavy AAPT2 / ECJ / D8 / R8 APK build pipeline.
 *
 * Checks:
 *  1. Well-formed XML syntax across AndroidManifest.xml and all res/**/*.xml files.
 *  2. Resource definitions & cross-references (@drawable, @string, @color, @mipmap, @layout, @style, etc.,
 *     plus R.<type>.<name> references in Java), duplicate filenames in the same resource bucket, and invalid names.
 *  3. AndroidManifest.xml package alignment, exported flags on <intent-filter> components,
 *     and 1-to-1 Activity registration checks (every concrete Activity class in Java <-> Manifest).
 *  4. Java package declaration vs directory path vs project packageName, subpackage R imports,
 *     and accidental Kotlin syntax inside .java files.
 */
object AppAgentPreflightChecker {

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    private data class ResRefOccurrence(
        val type: String,
        val name: String,
        val rawRef: String,
        val filePath: String,
        val line: Int?
    )

    private data class JavaFileSummary(
        val relPath: String,
        val file: File,
        val declaredPackage: String?,
        val expectedDirPackage: String,
        val cleanedCode: String,
        val rawText: String,
        val classes: List<ParsedJavaClass>
    )

    private data class ParsedJavaClass(
        val simpleName: String,
        val fqcn: String,
        val superClassName: String?,
        val isAbstract: Boolean,
        val line: Int
    )

    private data class ManifestActivityDecl(
        val rawName: String,
        val resolvedFqcn: String,
        val line: Int,
        val hasIntentFilter: Boolean,
        val hasExportedAttr: Boolean,
        val isLauncher: Boolean
    )

    private val FILE_RES_DIR_TYPES = mapOf(
        "drawable" to "drawable",
        "mipmap" to "mipmap",
        "layout" to "layout",
        "menu" to "menu",
        "anim" to "anim",
        "animator" to "animator",
        "xml" to "xml",
        "raw" to "raw",
        "font" to "font",
        "color" to "color"
    )

    private val SUPPORTED_REF_TYPES = setOf(
        "drawable", "string", "color", "mipmap", "layout",
        "style", "dimen", "menu", "anim", "animator",
        "xml", "raw", "array", "bool", "integer", "font", "plurals"
    )

    private val KNOWN_EXTERNAL_RES_PREFIXES = listOf(
        "abc_", "m3_", "mtrl_", "material_", "design_", "avd_", "ic_mtrl_",
        "ic_clock_", "ic_keyboard_", "ic_arrow_", "m3_tabs_", "status_bar_",
        "appcompat_", "cardview_", "recyclerview_"
    )

    private val KNOWN_ANDROIDX_ACTIVITY_SUPERCLASSES = setOf(
        "Activity",
        "AppCompatActivity",
        "FragmentActivity",
        "ComponentActivity",
        "ListActivity",
        "PreferenceActivity",
        "ExpandableListActivity",
        "TabActivity",
        "NativeActivity"
    )

    private val XML_RES_REF_REGEX = Regex(
        """@(?:\+|)(drawable|string|color|mipmap|layout|style|dimen|menu|anim|animator|xml|raw|array|bool|integer|font|plurals|id)/([a-zA-Z0-9_.]+)"""
    )
    private val JAVA_PACKAGE_REGEX = Regex("""^\s*package\s+([a-zA-Z_][a-zA-Z0-9_.]*)\s*;""", RegexOption.MULTILINE)
    private val JAVA_IMPORT_REGEX = Regex("""^\s*import\s+([a-zA-Z_][a-zA-Z0-9_.*]*)\s*;""", RegexOption.MULTILINE)
    private val JAVA_CLASS_REGEX = Regex(
        """(?:^|[;\s{}])(public\s+|protected\s+|private\s+|final\s+|static\s+|abstract\s+)*class\s+([A-Za-z_][A-Za-z0-9_]*)(?:\s*<[^>]+>)?(?:\s+extends\s+([A-Za-z_][A-Za-z0-9_.]*))?"""
    )
    private val JAVA_R_REF_REGEX = Regex(
        """(?<![.\w])R\.(drawable|string|color|mipmap|layout|style|dimen|menu|anim|animator|xml|raw|array|bool|integer|font|plurals|id)\.([A-Za-z_][A-Za-z0-9_]*)"""
    )
    private val KOTLIN_FUN_REGEX = Regex("""^\s*(?:private|public|protected|internal|override|suspend)?\s*fun\s+[A-Za-z_][A-Za-z0-9_]*\s*\(""", RegexOption.MULTILINE)
    private val KOTLIN_PROP_REGEX = Regex("""^\s*(?:private|public|protected|internal|override)?\s*(?:val|var)\s+[A-Za-z_][A-Za-z0-9_]*\s*[:=]""", RegexOption.MULTILINE)
    private val KOTLIN_CLASS_COLON_REGEX = Regex("""^\s*(?:open\s+|data\s+)?class\s+[A-Za-z_][A-Za-z0-9_]*(?:\([^)]*\))?\s*:\s*[A-Za-z_][A-Za-z0-9_.]*\(""", RegexOption.MULTILINE)

    fun analyze(
        projectDir: File,
        config: AppProjectConfig,
        mavenCacheDir: File? = null
    ): PreflightReport {
        val startMs = System.currentTimeMillis()
        val issues = mutableListOf<PreflightIssue>()

        val appMainDir = File(projectDir, "app/src/main")
        val manifestFile = File(appMainDir, "AndroidManifest.xml")
        val resDir = File(appMainDir, "res")
        val javaDir = File(appMainDir, "java")

        val definedRes = mutableMapOf<String, MutableSet<String>>()
        fun addResDef(type: String, name: String) {
            if (name.isBlank()) return
            definedRes.getOrPut(type) { mutableSetOf() }.add(name)
        }

        // Load already-extracted AAR symbols if project has Maven dependencies and they are cached on disk
        val hasDeps = config.dependencies.isNotEmpty()
        val hasMaterialDep = config.dependencies.any {
            it.groupId == "com.google.android.material" && it.artifactId == "material"
        }
        val hasAppCompatDep = hasMaterialDep || config.dependencies.any {
            it.groupId == "androidx.appcompat" && it.artifactId == "appcompat"
        }
        val externalRes = loadCachedAarSymbols(config, mavenCacheDir)

        val xmlRefs = mutableListOf<ResRefOccurrence>()
        var xmlFilesScanned = 0

        // 1. Inspect AndroidManifest.xml
        var manifestPkg = ""
        val declaredActivities = mutableListOf<ManifestActivityDecl>()
        if (!manifestFile.exists() || !manifestFile.isFile) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.MANIFEST,
                    title = "Missing AndroidManifest.xml",
                    message = "app/src/main/AndroidManifest.xml does not exist.",
                    filePath = "app/src/main/AndroidManifest.xml",
                    fixHint = "Create app/src/main/AndroidManifest.xml with package=\"${config.packageName}\" and register your Activity."
                )
            )
        } else {
            xmlFilesScanned++
            val parsedManifest = parseManifestFile(
                manifestFile = manifestFile,
                projectRoot = projectDir,
                config = config,
                issues = issues,
                xmlRefs = xmlRefs
            )
            manifestPkg = parsedManifest.packageName
            declaredActivities.addAll(parsedManifest.activities)
        }

        // 2. Scan all res/ folders & XML files
        if (resDir.exists() && resDir.isDirectory) {
            val subDirs = resDir.listFiles { f -> f.isDirectory }?.sortedBy { it.name }.orEmpty()
            for (subDir in subDirs) {
                val bucketBase = subDir.name.substringBefore('-').lowercase()
                val relDir = subDir.relativeTo(projectDir).path.replace('\\', '/')
                val files = subDir.listFiles { f -> f.isFile }?.sortedBy { it.name }.orEmpty()

                if (bucketBase == "values") {
                    for (f in files) {
                        val relPath = f.relativeTo(projectDir).path.replace('\\', '/')
                        if (!f.extension.equals("xml", true)) {
                            issues.add(
                                PreflightIssue(
                                    severity = PreflightSeverity.WARNING,
                                    category = PreflightCategory.XML_SYNTAX,
                                    title = "Non-XML file in values directory",
                                    message = "File '$relPath' inside values directory is not an .xml file.",
                                    filePath = relPath,
                                    fixHint = "Only keep .xml resource files inside res/values*."
                                )
                            )
                            continue
                        }
                        xmlFilesScanned++
                        parseValuesXml(
                            file = f,
                            relPath = relPath,
                            issues = issues,
                            addResDef = ::addResDef,
                            xmlRefs = xmlRefs
                        )
                    }
                } else {
                    val resType = FILE_RES_DIR_TYPES[bucketBase]
                    val seenInDir = mutableMapOf<String, String>()
                    for (f in files) {
                        val relPath = f.relativeTo(projectDir).path.replace('\\', '/')
                        val rawName = f.name
                        val resBaseName = if (rawName.endsWith(".9.png", ignoreCase = true)) {
                            rawName.substring(0, rawName.length - 6)
                        } else {
                            f.nameWithoutExtension
                        }
                        if (resType != null) {
                            if (!isValidAndroidResourceFileName(resBaseName)) {
                                issues.add(
                                    PreflightIssue(
                                        severity = PreflightSeverity.ERROR,
                                        category = PreflightCategory.RESOURCE_DUPLICATE,
                                        title = "Invalid Android resource filename",
                                        message = "Resource '$relPath' uses invalid name '$resBaseName'. Android resource filenames must contain only lowercase [a-z0-9_] and start with a letter.",
                                        filePath = relPath,
                                        fixHint = "Rename '$rawName' to lowercase letters, digits, and underscores (e.g. '${resBaseName.lowercase().replace(Regex("[^a-z0-9_]+"), "_")}')."
                                    )
                                )
                            } else {
                                val prev = seenInDir.put(resBaseName, relPath)
                                if (prev != null) {
                                    issues.add(
                                        PreflightIssue(
                                            severity = PreflightSeverity.ERROR,
                                            category = PreflightCategory.RESOURCE_DUPLICATE,
                                            title = "Duplicate resource name in $relDir",
                                            message = "Both '$prev' and '$relPath' define @$resType/$resBaseName in the same resource directory, which causes AAPT2 duplicate resource compilation errors.",
                                            filePath = relPath,
                                            fixHint = "Delete or rename one of the conflicting files so @$resType/$resBaseName is defined only once per qualifier folder."
                                        )
                                    )
                                }
                                addResDef(resType, resBaseName)
                            }
                        }

                        if (f.extension.equals("xml", true)) {
                            xmlFilesScanned++
                            parseGeneralResourceXml(
                                file = f,
                                relPath = relPath,
                                issues = issues,
                                addResDef = ::addResDef,
                                xmlRefs = xmlRefs
                            )
                        }
                    }
                }
            }
        }

        // 3. Validate all XML resource references now that all definitions (and forward @+id) are collected
        for (ref in xmlRefs) {
            validateResourceReference(
                ref = ref,
                definedRes = definedRes,
                externalRes = externalRes,
                hasDeps = hasDeps,
                hasMaterialDep = hasMaterialDep,
                hasAppCompatDep = hasAppCompatDep,
                issues = issues
            )
        }

        // 4. Scan all Java files (package alignment, R imports, R.* refs, Activity classes, syntax sanity)
        val parsedJavaFiles = mutableListOf<JavaFileSummary>()
        if (javaDir.exists() && javaDir.isDirectory) {
            val javaFiles = javaDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("java", true) }
                .sortedBy { it.path }
                .toList()
            for (jf in javaFiles) {
                val relPath = jf.relativeTo(projectDir).path.replace('\\', '/')
                val relUnderJava = jf.relativeTo(javaDir).parentFile?.path?.replace('\\', '/')?.replace('/', '.') ?: ""
                val rawText = runCatching { jf.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                val cleaned = stripJavaComments(rawText, blankLiterals = false)
                val codeOnly = stripJavaComments(rawText, blankLiterals = true)
                val pkgMatch = JAVA_PACKAGE_REGEX.find(cleaned)
                val declaredPkg = pkgMatch?.groupValues?.get(1)?.trim()

                if (declaredPkg.isNullOrBlank()) {
                    issues.add(
                        PreflightIssue(
                            severity = PreflightSeverity.ERROR,
                            category = PreflightCategory.JAVA_PACKAGE,
                            title = "Missing Java package declaration",
                            message = "File '$relPath' has no 'package ...;' declaration.",
                            filePath = relPath,
                            line = 1,
                            fixHint = "Add 'package ${relUnderJava.ifBlank { config.packageName }};' at the top of '$relPath'."
                        )
                    )
                } else {
                    if (relUnderJava.isBlank() || declaredPkg != relUnderJava) {
                        val lineNo = lineNumberOf(rawText, pkgMatch.range.first)
                        issues.add(
                            PreflightIssue(
                                severity = PreflightSeverity.ERROR,
                                category = PreflightCategory.JAVA_PACKAGE,
                                title = "Java package does not match directory path",
                                message = "File '$relPath' declares 'package $declaredPkg;' but sits in directory '${relUnderJava.ifBlank { "(root java/)" }}'.",
                                filePath = relPath,
                                line = lineNo,
                                fixHint = "Move file to app/src/main/java/${declaredPkg.replace('.', '/')}/${jf.name} or change package statement to 'package ${relUnderJava.ifBlank { config.packageName }};'."
                            )
                        )
                    }
                    val effectiveRootPkg = manifestPkg.ifBlank { config.packageName }
                    val matchesProjectPkg = declaredPkg == config.packageName ||
                        declaredPkg.startsWith("${config.packageName}.") ||
                        declaredPkg == effectiveRootPkg ||
                        declaredPkg.startsWith("$effectiveRootPkg.")
                    if (!matchesProjectPkg) {
                        val lineNo = lineNumberOf(rawText, pkgMatch.range.first)
                        issues.add(
                            PreflightIssue(
                                severity = PreflightSeverity.ERROR,
                                category = PreflightCategory.JAVA_PACKAGE,
                                title = "Java package mismatches project packageName",
                                message = "File '$relPath' declares 'package $declaredPkg;', which does not match project package '${config.packageName}'.",
                                filePath = relPath,
                                line = lineNo,
                                fixHint = "Use '${config.packageName}' (or a subpackage like '${config.packageName}.ui') and move the file into the matching folder."
                            )
                        )
                    }
                }

                // Detect accidental Kotlin syntax inside .java files
                val ktMatch = KOTLIN_FUN_REGEX.find(codeOnly)
                    ?: KOTLIN_PROP_REGEX.find(codeOnly)
                    ?: KOTLIN_CLASS_COLON_REGEX.find(codeOnly)
                if (ktMatch != null) {
                    val lineNo = lineNumberOf(codeOnly, ktMatch.range.first)
                    issues.add(
                        PreflightIssue(
                            severity = PreflightSeverity.ERROR,
                            category = PreflightCategory.SYNTAX_SANITY,
                            title = "Kotlin syntax found in .java file",
                            message = "File '$relPath' contains Kotlin syntax ('${ktMatch.value.trim()}'). The App Builder compiles Java 8-17 only.",
                            filePath = relPath,
                            line = lineNo,
                            fixHint = "Rewrite '$relPath' using pure Java syntax."
                        )
                    )
                }

                // Subpackage R import check & Java R.<type>.<name> reference check
                val imports = JAVA_IMPORT_REGEX.findAll(cleaned).map { it.groupValues[1] }.toList()
                val hasRootRImport = imports.any {
                    it == "${config.packageName}.R" ||
                        it == "${config.packageName}.*" ||
                        (manifestPkg.isNotBlank() && (it == "$manifestPkg.R" || it == "$manifestPkg.*"))
                }
                val rRefs = JAVA_R_REF_REGEX.findAll(codeOnly).toList()
                if (declaredPkg != null &&
                    declaredPkg != config.packageName &&
                    declaredPkg != manifestPkg &&
                    rRefs.isNotEmpty() &&
                    !hasRootRImport
                ) {
                    val firstRefLine = lineNumberOf(codeOnly, rRefs.first().range.first)
                    issues.add(
                        PreflightIssue(
                            severity = PreflightSeverity.ERROR,
                            category = PreflightCategory.R_IMPORT,
                            title = "Missing R import in Java subpackage",
                            message = "File '$relPath' (package '$declaredPkg') references 'R.*' without importing '${config.packageName}.R'.",
                            filePath = relPath,
                            line = firstRefLine,
                            fixHint = "Add 'import ${config.packageName}.R;' to '$relPath'."
                        )
                    )
                }

                // Validate R.<type>.<name> usages in Java
                for (m in rRefs) {
                    val resType = m.groupValues[1]
                    val resName = m.groupValues[2]
                    val lineNo = lineNumberOf(cleaned, m.range.first)
                    if (resType == "id") {
                        // Exact R.id check when no external AARs can contribute hidden IDs
                        if (!hasDeps) {
                            val definedIds = definedRes["id"].orEmpty()
                            if (resName !in definedIds) {
                                issues.add(
                                    PreflightIssue(
                                        severity = PreflightSeverity.ERROR,
                                        category = PreflightCategory.RESOURCE_REF,
                                        title = "Undefined R.id.$resName in Java",
                                        message = "'R.id.$resName' in '$relPath' does not match any '@+id/$resName' in res/layout or res/menu.",
                                        filePath = relPath,
                                        line = lineNo,
                                        fixHint = "Add android:id=\"@+id/$resName\" to the target XML view or fix the ID typo."
                                    )
                                )
                            }
                        }
                    } else if (resType == "style") {
                        val projectStyles = definedRes["style"].orEmpty().map { it.replace('.', '_') }.toSet()
                        val extStyles = externalRes["style"].orEmpty().map { it.replace('.', '_') }.toSet()
                        if (resName !in projectStyles && resName !in extStyles && !(hasDeps && isLikelyExternalStyle(resName.replace('_', '.')))) {
                            issues.add(
                                PreflightIssue(
                                    severity = PreflightSeverity.ERROR,
                                    category = PreflightCategory.RESOURCE_REF,
                                    title = "Undefined R.style.$resName in Java",
                                    message = "'R.style.$resName' referenced in '$relPath' is not defined in res/values/styles.xml or themes.xml.",
                                    filePath = relPath,
                                    line = lineNo,
                                    fixHint = "Define <style name=\"${resName.replace('_', '.')}\"> in res/values/themes.xml or fix the name."
                                )
                            )
                        }
                    } else {
                        val projectSet = definedRes[resType].orEmpty()
                        val extSet = externalRes[resType].orEmpty()
                        if (resName !in projectSet && resName !in extSet) {
                            val isExternalPrefix = hasDeps && KNOWN_EXTERNAL_RES_PREFIXES.any { resName.startsWith(it) }
                            if (!isExternalPrefix) {
                                val hint = when (resType) {
                                    "drawable" -> "Add the icon with app_browse_local_icons + app_add_local_icon, generate in-app artwork with app_generate_image, download an image with app_download_asset, or create res/drawable/$resName.xml."
                                    "raw" -> "Download or save '$resName' into res/raw/ using app_download_asset(target_location='raw', resource_name='$resName')."
                                    "font" -> "Download or save a TTF/OTF font into res/font/ using app_download_asset(target_location='font', resource_name='$resName')."
                                    else -> "Define '$resName' in the corresponding res/$resType or res/values file."
                                }
                                issues.add(
                                    PreflightIssue(
                                        severity = PreflightSeverity.ERROR,
                                        category = PreflightCategory.RESOURCE_REF,
                                        title = "Undefined R.$resType.$resName in Java",
                                        message = "'R.$resType.$resName' referenced in '$relPath' does not exist in project resources.",
                                        filePath = relPath,
                                        line = lineNo,
                                        fixHint = hint
                                    )
                                )
                            }
                        }
                    }
                }

                // Parse class declarations in this Java file
                val pkgForClasses = declaredPkg ?: relUnderJava
                val classes = JAVA_CLASS_REGEX.findAll(codeOnly).map { cm ->
                    val modifiers = cm.groupValues[1]
                    val simple = cm.groupValues[2]
                    val superRaw = cm.groupValues[3].trim().takeIf { it.isNotEmpty() }
                    val fqcn = if (pkgForClasses.isNotBlank()) "$pkgForClasses.$simple" else simple
                    ParsedJavaClass(
                        simpleName = simple,
                        fqcn = fqcn,
                        superClassName = superRaw,
                        isAbstract = Regex("""\babstract\b""").containsMatchIn(modifiers),
                        line = lineNumberOf(codeOnly, cm.range.first)
                    )
                }.toList()

                parsedJavaFiles.add(
                    JavaFileSummary(
                        relPath = relPath,
                        file = jf,
                        declaredPackage = declaredPkg,
                        expectedDirPackage = relUnderJava,
                        cleanedCode = cleaned,
                        rawText = rawText,
                        classes = classes
                    )
                )
            }
        }

        // 5. Activity registration check (Java concrete Activity subclasses <-> AndroidManifest.xml)
        val allClassesBySimple = parsedJavaFiles.flatMap { it.classes }.associateBy { it.simpleName }
        val allClassesByFqcn = parsedJavaFiles.flatMap { it.classes }.associateBy { it.fqcn }
        val activityClassNames = mutableSetOf<String>()
        activityClassNames.addAll(KNOWN_ANDROIDX_ACTIVITY_SUPERCLASSES)

        // Multi-pass resolution for custom BaseActivity inheritance inside project
        var added = true
        while (added) {
            added = false
            for (jf in parsedJavaFiles) {
                for (cls in jf.classes) {
                    val sup = cls.superClassName ?: continue
                    val supSimple = sup.substringAfterLast('.')
                    if (sup in activityClassNames || supSimple in activityClassNames) {
                        if (activityClassNames.add(cls.fqcn)) added = true
                        if (activityClassNames.add(cls.simpleName)) added = true
                    }
                }
            }
        }

        val concreteActivities = mutableListOf<Pair<JavaFileSummary, ParsedJavaClass>>()
        for (jf in parsedJavaFiles) {
            for (cls in jf.classes) {
                if (cls.isAbstract) continue
                val sup = cls.superClassName ?: continue
                val supSimple = sup.substringAfterLast('.')
                if (sup in activityClassNames || supSimple in activityClassNames) {
                    concreteActivities.add(jf to cls)
                }
            }
        }

        val declaredActivityFqcns = declaredActivities.map { it.resolvedFqcn }.toSet()
        for ((jf, cls) in concreteActivities) {
            if (cls.fqcn !in declaredActivityFqcns) {
                val manifestShortName = if (manifestPkg.isNotBlank() && cls.fqcn.startsWith("$manifestPkg.")) {
                    ".${cls.fqcn.removePrefix("$manifestPkg.")}"
                } else {
                    cls.fqcn
                }
                issues.add(
                    PreflightIssue(
                        severity = PreflightSeverity.ERROR,
                        category = PreflightCategory.ACTIVITY_REGISTRATION,
                        title = "Unregistered Activity in AndroidManifest.xml",
                        message = "Activity class '${cls.fqcn}' (${jf.relPath}:${cls.line}) is not declared in AndroidManifest.xml.",
                        filePath = "app/src/main/AndroidManifest.xml",
                        line = cls.line,
                        fixHint = "Add <activity android:name=\"$manifestShortName\" android:exported=\"false\" /> inside <application> in AndroidManifest.xml."
                    )
                )
            }
        }

        // Also check manifest <activity> entries pointing to local package classes actually exist in Java sources
        val effectivePkg = manifestPkg.ifBlank { config.packageName }
        for (decl in declaredActivities) {
            val belongsToProject = effectivePkg.isNotBlank() &&
                (decl.resolvedFqcn.startsWith("$effectivePkg.") || decl.rawName.startsWith(".") || !decl.rawName.contains('.'))
            if (belongsToProject && decl.resolvedFqcn !in allClassesByFqcn) {
                val simple = decl.resolvedFqcn.substringAfterLast('.')
                val alt = allClassesBySimple[simple]
                val hint = if (alt != null) {
                    "Did you mean '${alt.fqcn}'? Update android:name in AndroidManifest.xml or move the class."
                } else {
                    "Create '${decl.resolvedFqcn.replace('.', '/')}.java' under app/src/main/java/ or remove the unused <activity> entry."
                }
                issues.add(
                    PreflightIssue(
                        severity = PreflightSeverity.ERROR,
                        category = PreflightCategory.ACTIVITY_REGISTRATION,
                        title = "Manifest <activity> class not found",
                        message = "AndroidManifest.xml declares <activity android:name=\"${decl.rawName}\"> (resolved to '${decl.resolvedFqcn}'), which was not found in app/src/main/java.",
                        filePath = "app/src/main/AndroidManifest.xml",
                        line = decl.line,
                        fixHint = hint
                    )
                )
            }
        }

        val dedupedIssues = issues.distinctBy { "${it.severity}:${it.category}:${it.filePath}:${it.line}:${it.message}" }
        val errorCount = dedupedIssues.count { it.severity == PreflightSeverity.ERROR }
        val warningCount = dedupedIssues.count { it.severity == PreflightSeverity.WARNING }
        val totalDefs = definedRes.values.sumOf { it.size }
        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        return PreflightReport(
            passed = errorCount == 0,
            errorCount = errorCount,
            warningCount = warningCount,
            issues = dedupedIssues,
            stats = PreflightStats(
                xmlFilesScanned = xmlFilesScanned,
                javaFilesScanned = parsedJavaFiles.size,
                resourceDefsCount = totalDefs,
                activityClassesCount = concreteActivities.size,
                declaredActivitiesCount = declaredActivities.size,
                durationMs = durationMs
            )
        )
    }

    private data class ParsedManifestResult(
        val packageName: String,
        val activities: List<ManifestActivityDecl>
    )

    private fun parseManifestFile(
        manifestFile: File,
        projectRoot: File,
        config: AppProjectConfig,
        issues: MutableList<PreflightIssue>,
        xmlRefs: MutableList<ResRefOccurrence>
    ): ParsedManifestResult {
        val relPath = manifestFile.relativeTo(projectRoot).path.replace('\\', '/')
        val raw = runCatching { manifestFile.readText(Charsets.UTF_8) }.getOrElse { e ->
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.MANIFEST,
                    title = "Unreadable AndroidManifest.xml",
                    message = e.message ?: "Failed to read AndroidManifest.xml",
                    filePath = relPath
                )
            )
            return ParsedManifestResult("", emptyList())
        }

        var manifestPkg = ""
        val activities = mutableListOf<ManifestActivityDecl>()
        var hasApplicationTag = false
        var hasLauncherActivity = false

        try {
            val parser = newXmlPullParser(raw)
            var currentCompTag: String? = null
            var currentCompName = ""
            var currentCompLine = 1
            var currentCompHasExported = false
            var currentCompHasIntentFilter = false
            var inIntentFilter = false
            var intentHasMain = false
            var intentHasLauncher = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        val line = parser.lineNumber.takeIf { it > 0 }
                        for (i in 0 until parser.attributeCount) {
                            collectRefsFromValue(parser.getAttributeValue(i), relPath, line, xmlRefs)
                        }
                        when (tag) {
                            "manifest" -> {
                                manifestPkg = parser.getAttributeValue(null, "package").orEmpty().trim()
                                if (manifestPkg.isBlank()) {
                                    issues.add(
                                        PreflightIssue(
                                            severity = PreflightSeverity.ERROR,
                                            category = PreflightCategory.MANIFEST,
                                            title = "Missing package attribute in AndroidManifest.xml",
                                            message = "<manifest> element must declare package=\"${config.packageName}\".",
                                            filePath = relPath,
                                            line = line,
                                            fixHint = "Set package=\"${config.packageName}\" on the root <manifest> tag."
                                        )
                                    )
                                } else if (manifestPkg != config.packageName) {
                                    issues.add(
                                        PreflightIssue(
                                            severity = PreflightSeverity.ERROR,
                                            category = PreflightCategory.MANIFEST,
                                            title = "Manifest package differs from project packageName",
                                            message = "AndroidManifest.xml package=\"$manifestPkg\" does not match project config packageName=\"${config.packageName}\".",
                                            filePath = relPath,
                                            line = line,
                                            fixHint = "Align AndroidManifest.xml package attribute with '${config.packageName}' (or update via app_update_config)."
                                        )
                                    )
                                }
                            }
                            "application" -> {
                                hasApplicationTag = true
                            }
                            "activity", "activity-alias", "service", "receiver" -> {
                                currentCompTag = tag
                                currentCompName = getAndroidAttr(parser, "name").orEmpty().trim()
                                currentCompLine = line ?: 1
                                currentCompHasExported = getAndroidAttr(parser, "exported") != null
                                currentCompHasIntentFilter = false
                                intentHasMain = false
                                intentHasLauncher = false
                            }
                            "intent-filter" -> {
                                if (currentCompTag != null) {
                                    currentCompHasIntentFilter = true
                                    inIntentFilter = true
                                }
                            }
                            "action" -> {
                                if (inIntentFilter && getAndroidAttr(parser, "name") == "android.intent.action.MAIN") {
                                    intentHasMain = true
                                }
                            }
                            "category" -> {
                                if (inIntentFilter && getAndroidAttr(parser, "name") == "android.intent.category.LAUNCHER") {
                                    intentHasLauncher = true
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.orEmpty()
                        if (tag == "intent-filter") {
                            inIntentFilter = false
                        } else if (tag == currentCompTag) {
                            if (currentCompHasIntentFilter && config.targetSdk >= 31 && !currentCompHasExported) {
                                issues.add(
                                    PreflightIssue(
                                        severity = PreflightSeverity.ERROR,
                                        category = PreflightCategory.MANIFEST,
                                        title = "Missing android:exported on component with <intent-filter>",
                                        message = "<$tag android:name=\"$currentCompName\"> declares an <intent-filter> for targetSdk=${config.targetSdk} without android:exported.",
                                        filePath = relPath,
                                        line = currentCompLine,
                                        fixHint = "Add android:exported=\"${if (intentHasMain && intentHasLauncher) "true" else "false"}\" on <$tag>."
                                    )
                                )
                            }
                            if (tag == "activity" || tag == "activity-alias") {
                                val resolved = resolveManifestClassName(manifestPkg.ifBlank { config.packageName }, currentCompName)
                                val isLauncher = intentHasMain && intentHasLauncher
                                if (isLauncher) hasLauncherActivity = true
                                if (currentCompName.isNotBlank()) {
                                    activities.add(
                                        ManifestActivityDecl(
                                            rawName = currentCompName,
                                            resolvedFqcn = resolved,
                                            line = currentCompLine,
                                            hasIntentFilter = currentCompHasIntentFilter,
                                            hasExportedAttr = currentCompHasExported,
                                            isLauncher = isLauncher
                                        )
                                    )
                                }
                            }
                            currentCompTag = null
                        }
                    }
                }
                event = parser.next()
            }
        } catch (e: XmlPullParserException) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.XML_SYNTAX,
                    title = "XML syntax error in AndroidManifest.xml",
                    message = cleanXmlPullMessage(e),
                    filePath = relPath,
                    line = e.lineNumber.takeIf { it > 0 },
                    fixHint = "Fix malformed XML tag, unclosed quotes, or unescaped characters in AndroidManifest.xml."
                )
            )
            return ParsedManifestResult(manifestPkg, activities)
        }

        if (!hasApplicationTag) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.MANIFEST,
                    title = "Missing <application> element",
                    message = "AndroidManifest.xml does not contain an <application> element.",
                    filePath = relPath
                )
            )
        } else if (!hasLauncherActivity) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.WARNING,
                    category = PreflightCategory.MANIFEST,
                    title = "No LAUNCHER activity declared",
                    message = "No <activity> in AndroidManifest.xml declares android.intent.action.MAIN + android.intent.category.LAUNCHER.",
                    filePath = relPath,
                    fixHint = "Add MAIN + LAUNCHER <intent-filter> to your entry Activity so the app can be launched from home screen."
                )
            )
        }

        return ParsedManifestResult(manifestPkg, activities)
    }

    private fun parseValuesXml(
        file: File,
        relPath: String,
        issues: MutableList<PreflightIssue>,
        addResDef: (String, String) -> Unit,
        xmlRefs: MutableList<ResRefOccurrence>
    ) {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return
        try {
            val parser = newXmlPullParser(raw)
            var currentValueTag: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.orEmpty()
                        val line = parser.lineNumber.takeIf { it > 0 }
                        for (i in 0 until parser.attributeCount) {
                            collectRefsFromValue(parser.getAttributeValue(i), relPath, line, xmlRefs)
                        }
                        when (tag) {
                            "string", "color", "dimen", "bool", "integer", "plurals", "drawable", "attr" -> {
                                val name = parser.getAttributeValue(null, "name").orEmpty().trim()
                                if (name.isNotEmpty()) addResDef(tag, name)
                                currentValueTag = tag
                            }
                            "string-array", "integer-array", "array" -> {
                                val name = parser.getAttributeValue(null, "name").orEmpty().trim()
                                if (name.isNotEmpty()) addResDef("array", name)
                                currentValueTag = tag
                            }
                            "style" -> {
                                val name = parser.getAttributeValue(null, "name").orEmpty().trim()
                                if (name.isNotEmpty()) addResDef("style", name)
                                val parentAttr = parser.getAttributeValue(null, "parent")?.trim().orEmpty()
                                if (parentAttr.isNotEmpty() &&
                                    !parentAttr.startsWith("android:") &&
                                    !parentAttr.startsWith("@android:") &&
                                    !parentAttr.startsWith("*android:")
                                ) {
                                    val cleanParent = parentAttr.removePrefix("@style/")
                                    xmlRefs.add(
                                        ResRefOccurrence(
                                            type = "style",
                                            name = cleanParent,
                                            rawRef = parentAttr,
                                            filePath = relPath,
                                            line = line
                                        )
                                    )
                                }
                                currentValueTag = tag
                            }
                            "declare-styleable" -> {
                                val name = parser.getAttributeValue(null, "name").orEmpty().trim()
                                if (name.isNotEmpty()) addResDef("styleable", name)
                                currentValueTag = tag
                            }
                            "item" -> {
                                val itemType = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                                val itemName = parser.getAttributeValue(null, "name")?.trim().orEmpty()
                                if (itemType.isNotEmpty() && itemName.isNotEmpty()) {
                                    addResDef(itemType, itemName)
                                }
                                currentValueTag = "item"
                            }
                            else -> currentValueTag = null
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (currentValueTag != null) {
                            val txt = parser.text.orEmpty().trim()
                            if (txt.isNotEmpty()) {
                                collectRefsFromValue(txt, relPath, parser.lineNumber.takeIf { it > 0 }, xmlRefs)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == currentValueTag) currentValueTag = null
                    }
                }
                event = parser.next()
            }
        } catch (e: XmlPullParserException) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.XML_SYNTAX,
                    title = "XML syntax error in values file",
                    message = cleanXmlPullMessage(e),
                    filePath = relPath,
                    line = e.lineNumber.takeIf { it > 0 },
                    fixHint = "Fix unclosed XML tags or unescaped apostrophes/ampersands (use \\' or &amp;) in '$relPath'."
                )
            )
        }
    }

    private fun parseGeneralResourceXml(
        file: File,
        relPath: String,
        issues: MutableList<PreflightIssue>,
        addResDef: (String, String) -> Unit,
        xmlRefs: MutableList<ResRefOccurrence>
    ) {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return
        try {
            val parser = newXmlPullParser(raw)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val line = parser.lineNumber.takeIf { it > 0 }
                    for (i in 0 until parser.attributeCount) {
                        val attrVal = parser.getAttributeValue(i)
                        collectRefsFromValue(attrVal, relPath, line, xmlRefs, recordPlusId = addResDef)
                    }
                }
                event = parser.next()
            }
        } catch (e: XmlPullParserException) {
            issues.add(
                PreflightIssue(
                    severity = PreflightSeverity.ERROR,
                    category = PreflightCategory.XML_SYNTAX,
                    title = "XML syntax error in resource file",
                    message = cleanXmlPullMessage(e),
                    filePath = relPath,
                    line = e.lineNumber.takeIf { it > 0 },
                    fixHint = "Fix malformed tags, missing quotes, or invalid characters in '$relPath'."
                )
            )
        }
    }

    private fun collectRefsFromValue(
        rawValue: String?,
        relPath: String,
        line: Int?,
        xmlRefs: MutableList<ResRefOccurrence>,
        recordPlusId: ((String, String) -> Unit)? = null
    ) {
        val value = rawValue?.trim() ?: return
        if (value.isEmpty()) return
        if (value.startsWith("@android:") ||
            value.startsWith("@*android:") ||
            value.startsWith("?android:") ||
            value.startsWith("?attr/") ||
            value.startsWith("@tools:") ||
            value == "@null" ||
            value == "@empty"
        ) {
            return
        }
        XML_RES_REF_REGEX.findAll(value).forEach { match ->
            val fullToken = match.value
            val type = match.groupValues[1]
            val name = match.groupValues[2]
            if (fullToken.startsWith("@+id/")) {
                recordPlusId?.invoke("id", name)
            } else if (type != "id" && type in SUPPORTED_REF_TYPES) {
                xmlRefs.add(
                    ResRefOccurrence(
                        type = type,
                        name = name,
                        rawRef = fullToken,
                        filePath = relPath,
                        line = line
                    )
                )
            }
        }
    }

    private fun validateResourceReference(
        ref: ResRefOccurrence,
        definedRes: Map<String, Set<String>>,
        externalRes: Map<String, Set<String>>,
        hasDeps: Boolean,
        hasMaterialDep: Boolean,
        hasAppCompatDep: Boolean,
        issues: MutableList<PreflightIssue>
    ) {
        val localSet = definedRes[ref.type].orEmpty()
        if (ref.name in localSet) return

        val extSet = externalRes[ref.type].orEmpty()
        if (ref.name in extSet) return

        if (ref.type == "style") {
            if (isMaterialStyle(ref.name)) {
                if (!hasMaterialDep) {
                    issues.add(
                        PreflightIssue(
                            severity = PreflightSeverity.ERROR,
                            category = PreflightCategory.RESOURCE_REF,
                            title = "Material theme/style used without Material dependency",
                            message = "'${ref.rawRef}' in '${ref.filePath}' requires com.google.android.material:material.",
                            filePath = ref.filePath,
                            line = ref.line,
                            fixHint = "Add com.google.android.material:material via app_add_dependency, or switch to android:Theme.Material.Light / Theme.DeviceDefault."
                        )
                    )
                }
                return
            }
            if (isAppCompatStyle(ref.name)) {
                if (!hasAppCompatDep) {
                    issues.add(
                        PreflightIssue(
                            severity = PreflightSeverity.ERROR,
                            category = PreflightCategory.RESOURCE_REF,
                            title = "AppCompat theme/style used without AppCompat dependency",
                            message = "'${ref.rawRef}' in '${ref.filePath}' requires androidx.appcompat:appcompat.",
                            filePath = ref.filePath,
                            line = ref.line,
                            fixHint = "Add androidx.appcompat:appcompat via app_add_dependency, or use android:Theme.Material.Light."
                        )
                    )
                }
                return
            }
            if (hasDeps && isLikelyExternalStyle(ref.name)) return
        } else if (hasDeps && KNOWN_EXTERNAL_RES_PREFIXES.any { ref.name.startsWith(it) }) {
            return
        }

        val hint = when (ref.type) {
            "drawable" -> "Use app_browse_local_icons + app_add_local_icon, generate in-app artwork with app_generate_image, download an image with app_download_asset, or create res/drawable/${ref.name}.xml."
            "raw" -> "Download or place '${ref.name}' in res/raw/ using app_download_asset(target_location='raw', resource_name='${ref.name}')."
            "font" -> "Download or place a font in res/font/ using app_download_asset(target_location='font', resource_name='${ref.name}')."
            "string" -> "Add <string name=\"${ref.name}\">...</string> to res/values/strings.xml."
            "color" -> "Add <color name=\"${ref.name}\">#RRGGBB</color> to res/values/colors.xml."
            "style" -> "Define <style name=\"${ref.name}\"> in res/values/themes.xml or styles.xml."
            "layout" -> "Create res/layout/${ref.name}.xml or fix the layout reference."
            "mipmap" -> "Create res/mipmap*/${ref.name}.png or generate a launcher icon with app_generate_app_icon."
            else -> "Define '${ref.name}' in res/${ref.type} or res/values/."
        }
        issues.add(
            PreflightIssue(
                severity = PreflightSeverity.ERROR,
                category = PreflightCategory.RESOURCE_REF,
                title = "Missing @${ref.type}/${ref.name} resource",
                message = "Reference '${ref.rawRef}' in '${ref.filePath}' does not resolve to any defined resource.",
                filePath = ref.filePath,
                line = ref.line,
                fixHint = hint
            )
        )
    }

    private fun loadCachedAarSymbols(
        config: AppProjectConfig,
        mavenCacheDir: File?
    ): Map<String, Set<String>> {
        if (mavenCacheDir == null || !mavenCacheDir.exists() || config.dependencies.isEmpty()) {
            return emptyMap()
        }
        val extractedRoot = File(mavenCacheDir, "extracted_aars")
        if (!extractedRoot.exists() || !extractedRoot.isDirectory) return emptyMap()

        val result = mutableMapOf<String, MutableSet<String>>()
        val dirs = extractedRoot.listFiles { f -> f.isDirectory }.orEmpty()
        for (dir in dirs) {
            val rTxt = File(dir, "R.txt")
            if (!rTxt.exists() || !rTxt.isFile) continue
            runCatching {
                rTxt.forEachLine(Charsets.UTF_8) { line ->
                    // Format: int drawable abc_btn_check 0x7f080001
                    val parts = line.trim().split(' ')
                    if (parts.size >= 4) {
                        val type = parts[1].trim()
                        val name = parts[2].trim()
                        if (type.isNotEmpty() && name.isNotEmpty()) {
                            result.getOrPut(type) { mutableSetOf() }.add(name)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun newXmlPullParser(xmlText: String): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newPullParser().apply {
            setInput(StringReader(xmlText))
        }
    }

    private fun getAndroidAttr(parser: XmlPullParser, localName: String): String? {
        return parser.getAttributeValue(ANDROID_NS, localName)
            ?: parser.getAttributeValue(null, "android:$localName")
    }

    private fun resolveManifestClassName(manifestPkg: String, rawName: String): String {
        val clean = rawName.trim()
        if (clean.isEmpty()) return ""
        return when {
            clean.startsWith(".") -> if (manifestPkg.isNotBlank()) "$manifestPkg$clean" else clean.removePrefix(".")
            !clean.contains('.') -> if (manifestPkg.isNotBlank()) "$manifestPkg.$clean" else clean
            else -> clean
        }
    }

    private fun isValidAndroidResourceFileName(baseName: String): Boolean {
        if (baseName.isEmpty()) return false
        return Regex("^[a-z][a-z0-9_]*$").matches(baseName)
    }

    private fun isMaterialStyle(name: String): Boolean =
        name.startsWith("Theme.Material3") ||
            name.startsWith("Widget.Material3") ||
            name.startsWith("TextAppearance.Material3") ||
            name.startsWith("Theme.MaterialComponents") ||
            name.startsWith("Widget.MaterialComponents") ||
            name.startsWith("TextAppearance.MaterialComponents") ||
            name.startsWith("ShapeAppearance.Material3") ||
            name.startsWith("ShapeAppearance.MaterialComponents")

    private fun isAppCompatStyle(name: String): Boolean =
        name.startsWith("Theme.AppCompat") ||
            name.startsWith("Widget.AppCompat") ||
            name.startsWith("TextAppearance.AppCompat") ||
            name.startsWith("Base.Theme.AppCompat")

    private fun isLikelyExternalStyle(name: String): Boolean =
        isMaterialStyle(name) ||
            isAppCompatStyle(name) ||
            name.startsWith("ThemeOverlay.") ||
            name.startsWith("Widget.Support.") ||
            name.startsWith("Base.") ||
            name.startsWith("Platform.")

    private fun cleanXmlPullMessage(e: XmlPullParserException): String {
        val raw = (e.message ?: e.toString()).trim()
        return raw.substringBefore("\n").take(260)
    }

    private fun stripJavaComments(src: String, blankLiterals: Boolean = false): String {
        val sb = StringBuilder(src.length)
        var i = 0
        var inString = false
        var inChar = false
        var inLineComment = false
        var inBlockComment = false
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else '\u0000'
            when {
                inLineComment -> {
                    if (c == '\n') {
                        inLineComment = false
                        sb.append('\n')
                    } else {
                        sb.append(' ')
                    }
                    i++
                }
                inBlockComment -> {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        sb.append("  ")
                        i += 2
                    } else {
                        sb.append(if (c == '\n') '\n' else ' ')
                        i++
                    }
                }
                inString -> {
                    if (c == '\\' && i + 1 < src.length) {
                        sb.append(if (blankLiterals) "  " else "$c$next")
                        i += 2
                    } else {
                        if (c == '"') {
                            inString = false
                            sb.append(c)
                        } else {
                            sb.append(if (blankLiterals) (if (c == '\n') '\n' else ' ') else c)
                        }
                        i++
                    }
                }
                inChar -> {
                    if (c == '\\' && i + 1 < src.length) {
                        sb.append(if (blankLiterals) "  " else "$c$next")
                        i += 2
                    } else {
                        if (c == '\'') {
                            inChar = false
                            sb.append(c)
                        } else {
                            sb.append(if (blankLiterals) (if (c == '\n') '\n' else ' ') else c)
                        }
                        i++
                    }
                }
                c == '/' && next == '/' -> {
                    inLineComment = true
                    sb.append("  ")
                    i += 2
                }
                c == '/' && next == '*' -> {
                    inBlockComment = true
                    sb.append("  ")
                    i += 2
                }
                c == '"' -> {
                    inString = true
                    sb.append(c)
                    i++
                }
                c == '\'' -> {
                    inChar = true
                    sb.append(c)
                    i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun lineNumberOf(text: String, offset: Int): Int {
        var line = 1
        val safeEnd = offset.coerceIn(0, text.length)
        for (i in 0 until safeEnd) {
            if (text[i] == '\n') line++
        }
        return line
    }
}
