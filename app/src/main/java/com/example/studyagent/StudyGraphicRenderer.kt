package com.example.studyagent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class StudyGraphicRenderer(private val context: Context) {

    private val fontRegular: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
    }
    private val fontMedium: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.vazirmatn_medium) ?: fontRegular
    }
    private val fontSemiBold: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.vazirmatn_semibold) ?: Typeface.DEFAULT_BOLD
    }
    private val fontBold: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.vazirmatn_bold) ?: Typeface.DEFAULT_BOLD
    }

    private fun isLikelyRtl(text: String): Boolean {
        for (ch in text) {
            val dir = Character.getDirectionality(ch)
            if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
            ) return true
            if (dir == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return false
        }
        return false
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        isRtl: Boolean,
        lineSpacingMult: Float = 1.24f,
        alignOverride: Layout.Alignment? = null
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(10)
        val align = alignOverride ?: Layout.Alignment.ALIGN_NORMAL
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(align)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(true)
            .setTextDirection(
                if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
            )
            .build()
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun paintFrom(color: Int, sizePx: Float, typeface: Typeface): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = sizePx
            this.typeface = typeface
        }

    private fun drawBackgroundDecor(
        canvas: Canvas,
        width: Float,
        height: Float,
        theme: StudyThemeStyle
    ) {
        val bgColor = theme.bgHex.toInt()
        val primary = theme.primaryHex.toInt()
        val accent = theme.accentHex.toInt()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width, height,
                intArrayOf(bgColor, blend(bgColor, accent, if (theme.isDark) 0.14f else 0.06f)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        // Subtle notebook lines for NOTEBOOK theme
        if (theme == StudyThemeStyle.NOTEBOOK) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.borderHex.toInt()
                strokeWidth = 1f
                alpha = 95
            }
            var ly = 64f
            while (ly < height - 40f) {
                canvas.drawLine(0f, ly, width, ly, linePaint)
                ly += 28f
            }
        } else {
            // Subtle decorative corner orbs
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primary
                alpha = if (theme.isDark) 32 else 18
            }
            canvas.drawCircle(width * 0.92f, height * 0.06f, width * 0.24f, orbPaint)
            orbPaint.color = accent
            orbPaint.alpha = if (theme.isDark) 28 else 16
            canvas.drawCircle(width * 0.06f, height * 0.96f, width * 0.22f, orbPaint)
        }
    }

    private fun blend(base: Int, target: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val a = 255
        val red = (Color.red(base) * (1f - r) + Color.red(target) * r).toInt()
        val grn = (Color.green(base) * (1f - r) + Color.green(target) * r).toInt()
        val blu = (Color.blue(base) * (1f - r) + Color.blue(target) * r).toInt()
        return Color.argb(a, red, grn, blu)
    }

    /**
     * Generates a crisp, multi-page vector A4 PDF study handout with cover card, styled sections,
     * rules/formulas, examples, tips, tables, and automatic pagination.
     */
    fun renderStudyNotesPdf(
        outputDir: File,
        title: String,
        subtitle: String,
        subject: String,
        theme: StudyThemeStyle,
        sections: List<StudyNoteSection>,
        forceRtl: Boolean? = null
    ): Pair<File, Int> {
        outputDir.mkdirs()
        val file = File(outputDir, "study_notes_${UUID.randomUUID().toString().take(8)}.pdf")
        val pageW = 595
        val pageH = 842
        val margin = 36f
        val contentW = pageW - margin * 2f
        val maxContentY = pageH - 46f

        val isRtl = forceRtl ?: isLikelyRtl("$title $subtitle ${sections.firstOrNull()?.heading.orEmpty()}")
        val primary = theme.primaryHex.toInt()
        val accent = theme.accentHex.toInt()
        val surface = theme.surfaceHex.toInt()
        val border = theme.borderHex.toInt()
        val textMain = theme.textPrimaryHex.toInt()
        val textMuted = theme.textMutedHex.toInt()

        val pdf = PdfDocument()
        var pageIndex = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create())
        var canvas = page.canvas
        drawBackgroundDecor(canvas, pageW.toFloat(), pageH.toFloat(), theme)
        var cursorY = margin

        fun drawFooter(c: Canvas, pNum: Int) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = border; strokeWidth = 0.8f }
            c.drawLine(margin, pageH - 32f, pageW - margin, pageH - 32f, linePaint)
            val fPaint = paintFrom(textMuted, 8.5f, fontMedium)
            val footLeft = buildLayout(title.take(44), fPaint, (contentW * 0.7f).toInt(), isRtl)
            drawLayout(c, footLeft, if (isRtl) pageW - margin - footLeft.width else margin, pageH - 27f)
            val numPaint = paintFrom(primary, 9f, fontBold)
            val pLabel = "$pNum"
            val pWidth = numPaint.measureText(pLabel)
            c.drawText(pLabel, if (isRtl) margin else pageW - margin - pWidth, pageH - 17f, numPaint)
        }

        fun nextPage() {
            drawFooter(canvas, pageIndex)
            pdf.finishPage(page)
            pageIndex++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create())
            canvas = page.canvas
            drawBackgroundDecor(canvas, pageW.toFloat(), pageH.toFloat(), theme)
            cursorY = margin
        }

        // Cover Header Card
        val heroTitlePaint = paintFrom(Color.WHITE, 20f, fontBold)
        val heroSubPaint = paintFrom(Color.argb(232, 255, 255, 255), 11f, fontMedium)
        val badgePaint = paintFrom(Color.WHITE, 9f, fontSemiBold)
        val innerHeroW = (contentW - 40f).toInt()
        val titleLayout = buildLayout(title, heroTitlePaint, innerHeroW, isRtl, 1.2f)
        val subLayout = if (subtitle.isNotBlank()) buildLayout(subtitle, heroSubPaint, innerHeroW, isRtl, 1.2f) else null
        val badgeH = if (subject.isNotBlank()) 22f else 0f
        val heroH = 22f + badgeH + titleLayout.height + (subLayout?.height?.plus(6f) ?: 0f) + 20f
        val heroRect = RectF(margin, cursorY, pageW - margin, cursorY + heroH)
        val heroFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                heroRect.left, heroRect.top, heroRect.right, heroRect.bottom,
                primary, blend(primary, accent, 0.55f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(heroRect, 16f, 16f, heroFill)

        var hy = cursorY + 16f
        if (subject.isNotBlank()) {
            val pillW = (badgePaint.measureText(subject) + 20f).coerceAtMost(contentW - 40f)
            val pillRect = if (isRtl) {
                RectF(pageW - margin - 20f - pillW, hy, pageW - margin - 20f, hy + 18f)
            } else {
                RectF(margin + 20f, hy, margin + 20f + pillW, hy + 18f)
            }
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(58, 255, 255, 255) }
            canvas.drawRoundRect(pillRect, 9f, 9f, pillBg)
            canvas.drawText(subject.take(28), pillRect.left + 10f, pillRect.top + 12.5f, badgePaint)
            hy += 24f
        }
        drawLayout(canvas, titleLayout, margin + 20f, hy)
        hy += titleLayout.height + 6f
        if (subLayout != null) {
            drawLayout(canvas, subLayout, margin + 20f, hy)
        }
        cursorY += heroH + 16f

        // Render Section Cards
        sections.forEachIndexed { idx, sec ->
            val pad = 14f
            val innerW = (contentW - pad * 2f - 8f).toInt()
            val headPaint = paintFrom(primary, 13.5f, fontBold)
            val bodyPaint = paintFrom(textMain, 10.2f, fontRegular)
            val mutedPaint = paintFrom(textMuted, 9.6f, fontMedium)
            val boldBodyPaint = paintFrom(primary, 9.5f, fontBold)

            val hLayout = buildLayout("${idx + 1}. ${sec.heading}", headPaint, innerW, isRtl, 1.18f)
            val sumLayout = if (sec.summary.isNotBlank()) buildLayout(sec.summary, bodyPaint, innerW, isRtl, 1.28f) else null
            val bulletLayouts = sec.bullets.map { b -> buildLayout("• $b", bodyPaint, innerW - 6, isRtl, 1.26f) }
            val hlLayout = if (sec.highlightText.isNotBlank()) {
                val label = sec.highlightLabel.ifBlank { if (isRtl) "نکته / قاعده" else "Rule / Key Formula" }
                buildLayout(sec.highlightText, paintFrom(textMain, 10f, fontSemiBold), innerW - 18, isRtl, 1.25f) to
                    buildLayout(label, boldBodyPaint, innerW - 18, isRtl, 1.15f)
            } else null
            val exLayout = if (sec.exampleText.isNotBlank()) {
                val label = if (isRtl) "مثال:" else "Example:"
                buildLayout("$label ${sec.exampleText}", mutedPaint, innerW - 14, isRtl, 1.26f)
            } else null
            val tipLayout = if (sec.tipText.isNotBlank()) {
                val label = if (isRtl) "نکته طلایی:" else "Tip:"
                buildLayout("$label ${sec.tipText}", paintFrom(accent, 9.6f, fontSemiBold), innerW - 14, isRtl, 1.25f)
            } else null

            // Estimate card height
            var cardH = pad + hLayout.height + 6f
            if (sumLayout != null) cardH += sumLayout.height + 6f
            bulletLayouts.forEach { cardH += it.height + 3.5f }
            if (hlLayout != null) cardH += hlLayout.second.height + hlLayout.first.height + 20f
            if (exLayout != null) cardH += exLayout.height + 14f
            if (tipLayout != null) cardH += tipLayout.height + 14f
            if (sec.tableRows.isNotEmpty()) cardH += (sec.tableRows.size * 22f) + 12f
            cardH += pad

            if (cursorY + cardH > maxContentY && cursorY > margin + 20f) {
                nextPage()
            }

            val drawH = cardH.coerceAtMost(maxContentY - cursorY)
            val cardRect = RectF(margin, cursorY, pageW - margin, cursorY + drawH)
            val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface }
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = border
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            canvas.drawRoundRect(cardRect, 12f, 12f, cardFill)
            canvas.drawRoundRect(cardRect, 12f, 12f, cardStroke)

            // Side accent strip
            val stripRect = if (isRtl) {
                RectF(cardRect.right - 5f, cardRect.top + 8f, cardRect.right, cardRect.bottom - 8f)
            } else {
                RectF(cardRect.left, cardRect.top + 8f, cardRect.left + 5f, cardRect.bottom - 8f)
            }
            val stripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (idx % 2 == 0) primary else accent }
            canvas.drawRoundRect(stripRect, 3f, 3f, stripPaint)

            val contentX = if (isRtl) margin + pad else margin + pad + 8f
            var y = cursorY + pad
            drawLayout(canvas, hLayout, contentX, y)
            y += hLayout.height + 6f

            if (sumLayout != null && y + sumLayout.height <= maxContentY) {
                drawLayout(canvas, sumLayout, contentX, y)
                y += sumLayout.height + 6f
            }

            bulletLayouts.forEach { bl ->
                if (y + bl.height > maxContentY) {
                    nextPage()
                    y = cursorY + 10f
                }
                drawLayout(canvas, bl, contentX + if (isRtl) 0f else 4f, y)
                y += bl.height + 3.5f
            }

            if (hlLayout != null) {
                val boxH = hlLayout.second.height + hlLayout.first.height + 12f
                if (y + boxH <= maxContentY) {
                    val boxRect = RectF(contentX, y + 3f, contentX + innerW, y + boxH + 3f)
                    val boxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = blend(surface, primary, if (theme.isDark) 0.22f else 0.08f)
                    }
                    canvas.drawRoundRect(boxRect, 8f, 8f, boxBg)
                    drawLayout(canvas, hlLayout.second, boxRect.left + 9f, boxRect.top + 5f)
                    drawLayout(canvas, hlLayout.first, boxRect.left + 9f, boxRect.top + 5f + hlLayout.second.height + 2f)
                    y += boxH + 8f
                }
            }

            if (sec.tableRows.isNotEmpty()) {
                val cols = sec.tableRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                val colW = innerW.toFloat() / cols
                val tPaint = paintFrom(textMain, 9f, fontRegular)
                val tHeadPaint = paintFrom(Color.WHITE, 9f, fontBold)
                sec.tableRows.forEachIndexed { rIdx, row ->
                    val rowH = 21f
                    if (y + rowH > maxContentY) {
                        nextPage()
                        y = cursorY + 10f
                    }
                    val rRect = RectF(contentX, y, contentX + innerW, y + rowH)
                    val rBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = when {
                            rIdx == 0 -> primary
                            rIdx % 2 == 0 -> blend(surface, border, 0.35f)
                            else -> surface
                        }
                    }
                    canvas.drawRect(rRect, rBg)
                    row.forEachIndexed { cIdx, cell ->
                        val cx = if (isRtl) contentX + innerW - (cIdx + 1) * colW else contentX + cIdx * colW
                        val cellLayout = buildLayout(
                            cell.take(40),
                            if (rIdx == 0) tHeadPaint else tPaint,
                            (colW - 6f).toInt().coerceAtLeast(20),
                            isRtl,
                            1.05f
                        )
                        drawLayout(canvas, cellLayout, cx + 3f, y + 3f)
                    }
                    y += rowH
                }
                y += 8f
            }

            if (exLayout != null && y + exLayout.height + 8f <= maxContentY) {
                val eRect = RectF(contentX, y + 2f, contentX + innerW, y + exLayout.height + 10f)
                val eBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blend(surface, border, 0.35f) }
                canvas.drawRoundRect(eRect, 7f, 7f, eBg)
                drawLayout(canvas, exLayout, eRect.left + 7f, eRect.top + 4f)
                y += exLayout.height + 14f
            }

            if (tipLayout != null && y + tipLayout.height + 6f <= maxContentY) {
                drawLayout(canvas, tipLayout, contentX + 4f, y + 2f)
            }

            cursorY = maxOf(cursorY + drawH, y) + 12f
        }

        drawFooter(canvas, pageIndex)
        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file to pageIndex
    }

    /**
     * Renders one or more high-DPI graphic study cards (1080x1350 PNG, 4:5 portrait)
     * natively on Canvas with Vazirmatn font and curated themes — zero AI image model cost!
     */
    fun renderGraphicCardsPng(
        outputDir: File,
        deckTitle: String,
        theme: StudyThemeStyle,
        cards: List<StudyGraphicCardSpec>,
        forceRtl: Boolean? = null
    ): List<File> {
        outputDir.mkdirs()
        val width = 1080
        val height = 1350
        val pad = 72f
        val innerW = (width - pad * 2f).toInt()
        val primary = theme.primaryHex.toInt()
        val accent = theme.accentHex.toInt()
        val surface = theme.surfaceHex.toInt()
        val border = theme.borderHex.toInt()
        val textMain = theme.textPrimaryHex.toInt()
        val textMuted = theme.textMutedHex.toInt()
        val files = mutableListOf<File>()

        cards.forEachIndexed { idx, card ->
            val isRtl = forceRtl ?: isLikelyRtl("$deckTitle ${card.title} ${card.bullets.firstOrNull().orEmpty()}")
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawBackgroundDecor(canvas, width.toFloat(), height.toFloat(), theme)

            // Outer frame bar at top
            val topBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, width.toFloat(), 0f, primary, accent, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, width.toFloat(), 18f, topBarPaint)

            var y = 66f
            // Top Header Row: Subject / Badge + Slide Counter
            val badgeText = card.badge.ifBlank { deckTitle.take(28) }
            val badgePaint = paintFrom(primary, 26f, fontBold)
            val pillW = (badgePaint.measureText(badgeText) + 52f).coerceAtMost(innerW * 0.68f)
            val pillRect = if (isRtl) {
                RectF(width - pad - pillW, y, width - pad, y + 54f)
            } else {
                RectF(pad, y, pad + pillW, y + 54f)
            }
            val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = blend(surface, primary, if (theme.isDark) 0.28f else 0.12f)
            }
            canvas.drawRoundRect(pillRect, 27f, 27f, pillBg)
            canvas.drawText(
                badgeText.take(24),
                pillRect.left + 26f,
                pillRect.top + 36f,
                badgePaint
            )

            val counterText = String.format("%02d / %02d", idx + 1, cards.size)
            val counterPaint = paintFrom(textMuted, 28f, fontBold)
            val cw = counterPaint.measureText(counterText)
            canvas.drawText(counterText, if (isRtl) pad else width - pad - cw, y + 36f, counterPaint)
            y += 96f

            // Title & Subtitle
            val titleLayout = buildLayout(card.title, paintFrom(textMain, 54f, fontBold), innerW, isRtl, 1.15f)
            drawLayout(canvas, titleLayout, pad, y)
            y += titleLayout.height + 16f

            if (card.subtitle.isNotBlank()) {
                val subLayout = buildLayout(card.subtitle, paintFrom(textMuted, 31f, fontMedium), innerW, isRtl, 1.25f)
                drawLayout(canvas, subLayout, pad, y)
                y += subLayout.height + 24f
            }

            // Divider accent
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; strokeWidth = 5f }
            if (isRtl) {
                canvas.drawLine(width - pad - 120f, y, width - pad, y, divPaint)
            } else {
                canvas.drawLine(pad, y, pad + 120f, y, divPaint)
            }
            y += 32f

            // Main Content Surface Card
            val footerReserve = 120f
            val cardRect = RectF(pad, y, width - pad, height - footerReserve)
            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface }
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = border
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(cardRect, 34f, 34f, cardBg)
            canvas.drawRoundRect(cardRect, 34f, 34f, cardStroke)

            val cardPad = 42f
            val cardInnerW = (cardRect.width() - cardPad * 2f).toInt()
            var cy = cardRect.top + cardPad

            // Formula / Grammar Rule Highlight Box
            if (card.formulaOrRule.isNotBlank()) {
                val rulePaint = paintFrom(Color.WHITE, 32f, fontBold)
                val ruleLayout = buildLayout(card.formulaOrRule, rulePaint, cardInnerW - 44, isRtl, 1.24f)
                val ruleH = ruleLayout.height + 36f
                val ruleRect = RectF(cardRect.left + cardPad, cy, cardRect.right - cardPad, cy + ruleH)
                val ruleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        ruleRect.left, ruleRect.top, ruleRect.right, ruleRect.bottom,
                        primary, blend(primary, accent, 0.5f), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(ruleRect, 20f, 20f, ruleBg)
                drawLayout(canvas, ruleLayout, ruleRect.left + 22f, ruleRect.top + 18f)
                cy += ruleH + 30f
            }

            // Bullet Points with clean accent circles
            val bPaint = paintFrom(textMain, 30f, fontMedium)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            val bulletMaxY = cardRect.bottom - if (card.example.isNotBlank()) 170f else 48f
            card.bullets.forEach { bullet ->
                val bLayout = buildLayout(bullet, bPaint, cardInnerW - 38, isRtl, 1.28f)
                if (cy + bLayout.height > bulletMaxY) return@forEach
                val dotX = if (isRtl) cardRect.right - cardPad - 10f else cardRect.left + cardPad + 10f
                val textX = if (isRtl) cardRect.left + cardPad else cardRect.left + cardPad + 34f
                canvas.drawCircle(dotX, cy + 24f, 8.5f, dotPaint)
                drawLayout(canvas, bLayout, textX, cy)
                cy += bLayout.height + 20f
            }

            // Example box pinned nicely at bottom of card if present
            if (card.example.isNotBlank()) {
                val exLabel = if (isRtl) "مثال:" else "Example:"
                val exLayout = buildLayout("$exLabel ${card.example}", paintFrom(textMuted, 26f, fontRegular), cardInnerW - 36, isRtl, 1.25f)
                val exH = exLayout.height + 28f
                val exTop = maxOf(cy + 10f, cardRect.bottom - cardPad - exH)
                if (exTop + exH <= cardRect.bottom - 18f) {
                    val exRect = RectF(cardRect.left + cardPad, exTop, cardRect.right - cardPad, exTop + exH)
                    val exBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = blend(surface, primary, if (theme.isDark) 0.24f else 0.08f)
                    }
                    canvas.drawRoundRect(exRect, 16f, 16f, exBg)
                    drawLayout(canvas, exLayout, exRect.left + 18f, exRect.top + 14f)
                }
            }

            // Footer: takeaway + branding
            val footY = height - 86f
            val takeawayText = card.takeaway.ifBlank { deckTitle.take(40) }
            val fLayout = buildLayout(takeawayText, paintFrom(primary, 24f, fontSemiBold), (innerW * 0.78f).toInt(), isRtl, 1.15f)
            drawLayout(canvas, fLayout, if (isRtl) width - pad - fLayout.width else pad, footY)

            val outFile = File(outputDir, "study_card_${UUID.randomUUID().toString().take(6)}_${idx + 1}.png")
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 96, it) }
            bmp.recycle()
            files.add(outFile)
        }
        return files
    }

    /**
     * Generates a printable Exam/Quiz PDF with questions, multiple-choice options or ruled lines
     * for descriptive questions, and a separate Answer Key & Explanations section at the end.
     */
    fun renderQuizPdf(
        outputDir: File,
        quiz: StudyQuiz,
        includeAnswerKey: Boolean = true,
        forceRtl: Boolean? = null
    ): Pair<File, Int> {
        val sections = mutableListOf<StudyNoteSection>()
        val isRtl = forceRtl ?: isLikelyRtl("${quiz.title} ${quiz.questions.firstOrNull()?.prompt.orEmpty()}")
        quiz.questions.forEachIndexed { idx, q ->
            val typeTag = when (q.type) {
                StudyQuestionType.MULTIPLE_CHOICE -> if (isRtl) "چندگزینه‌ای" else "Multiple Choice"
                StudyQuestionType.TRUE_FALSE -> if (isRtl) "درست / نادرست" else "True / False"
                StudyQuestionType.DESCRIPTIVE -> if (isRtl) "تشریحی" else "Descriptive"
            }
            val bullets = when (q.type) {
                StudyQuestionType.MULTIPLE_CHOICE -> q.options.mapIndexed { oIdx, opt ->
                    val letter = ('A' + oIdx)
                    "$letter) $opt"
                }
                StudyQuestionType.TRUE_FALSE -> if (isRtl) listOf("درست (True)", "نادرست (False)") else listOf("True", "False")
                StudyQuestionType.DESCRIPTIVE -> listOf("________________________________________", "________________________________________")
            }
            sections.add(
                StudyNoteSection(
                    heading = "[$typeTag] ${q.prompt}",
                    bullets = bullets,
                    tipText = if (q.sourceRef.isNotBlank()) q.sourceRef else ""
                )
            )
        }

        if (includeAnswerKey && quiz.questions.isNotEmpty()) {
            val answerBullets = quiz.questions.mapIndexed { idx, q ->
                val ans = when (q.type) {
                    StudyQuestionType.MULTIPLE_CHOICE -> {
                        val opt = q.options.getOrNull(q.correctOptionIndex) ?: q.modelAnswer
                        val letter = if (q.correctOptionIndex >= 0) "${'A' + q.correctOptionIndex}) " else ""
                        "$letter$opt"
                    }
                    StudyQuestionType.TRUE_FALSE -> q.modelAnswer.ifBlank {
                        if (q.correctOptionIndex == 0) (if (isRtl) "درست" else "True") else (if (isRtl) "نادرست" else "False")
                    }
                    StudyQuestionType.DESCRIPTIVE -> q.modelAnswer
                }
                val exp = if (q.explanation.isNotBlank()) " — ${q.explanation}" else ""
                "${idx + 1}. $ans$exp"
            }
            sections.add(
                StudyNoteSection(
                    heading = if (isRtl) "کلید پاسخ و توضیحات" else "Answer Key & Explanations",
                    bullets = answerBullets
                )
            )
        }

        return renderStudyNotesPdf(
            outputDir = outputDir,
            title = quiz.title,
            subtitle = "${quiz.questions.size} ${if (isRtl) "سوال" else "questions"}",
            subject = quiz.subject.ifBlank { if (isRtl) "آزمون" else "Quiz" },
            theme = StudyThemeStyle.fromId(quiz.themeId),
            sections = sections,
            forceRtl = isRtl
        )
    }
}
