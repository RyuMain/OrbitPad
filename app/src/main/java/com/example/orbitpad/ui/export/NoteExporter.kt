package com.example.orbitpad.ui.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.provider.CalendarContract
import android.text.Spannable
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.content.FileProvider
import androidx.ink.strokes.Stroke
import com.example.orbitpad.domain.content.CheckItem
import com.example.orbitpad.domain.content.LinkMarkup
import com.example.orbitpad.domain.content.NoteFont
import com.example.orbitpad.domain.content.ResolvedTitleStyle
import com.example.orbitpad.ui.ink.InkThumbnails
import com.example.orbitpad.ui.ink.isEraser
import com.example.orbitpad.ui.theme.Slate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A note flattened into format-neutral blocks for export. */
sealed interface ExportBlock {
    /** [styled] feeds PDF (bold/underline/colors kept); [markdown] feeds .md. */
    data class Text(val styled: AnnotatedString, val markdown: String = styled.text) : ExportBlock
    data class Section(val title: String) : ExportBlock
    data class Checklist(val items: List<CheckItem>) : ExportBlock
    data class Image(val path: String) : ExportBlock
    data object Divider : ExportBlock
    data object PageBreak : ExportBlock
    data class Ink(val strokes: List<Stroke>) : ExportBlock
    data class Field(val label: String, val value: String) : ExportBlock
}

data class ExportDoc(
    val title: String,
    val blocks: List<ExportBlock>,
    /** Contains secrets (Airlock): the UI warns before exporting. */
    val sensitive: Boolean = false,
    val titleStyle: ResolvedTitleStyle = ResolvedTitleStyle(),
    val fileExtensionOverride: String? = null,
)

enum class ExportFormat(val extension: String, val mime: String, val label: String) {
    ORBIT_NOTE("orbitnote", "application/vnd.orbitpad.note", "OrbitPad Note (.orbitnote)"),
    PDF("pdf", "application/pdf", "PDF"),
    IMAGE("png", "image/png", "Long image (.png)"),
    TXT("txt", "text/plain", "Plain text (.txt)"),
    MARKDOWN("md", "text/markdown", "Markdown (.md)"),
    CODE("src", "text/plain", "Source Code"),
}

object NoteExporter {

    /**
     * Plain-text fields carry links as `[label](url)` markup (see [LinkMarkup]). Markdown export keeps
     * that as-is; every other format shows "label (url)".
     */
    private fun ExportDoc.withReadableLinks(): ExportDoc = copy(
        blocks = blocks.map { block ->
            when (block) {
                is ExportBlock.Checklist -> block.copy(items = block.items.map { it.withReadableLinks() })
                is ExportBlock.Field -> block.copy(value = LinkMarkup.readable(block.value))
                else -> block
            }
        },
    )

    private fun CheckItem.withReadableLinks(): CheckItem =
        copy(text = LinkMarkup.readable(text), subItems = subItems.map { it.withReadableLinks() })

    fun toText(doc: ExportDoc): String = buildString {
        if (doc.title.isNotBlank()) appendLine(doc.title.trim()).appendLine()
        doc.withReadableLinks().blocks.forEach { block ->
            when (block) {
                is ExportBlock.Text -> if (block.styled.text.isNotBlank()) appendLine(block.styled.text.trimEnd()).appendLine()
                is ExportBlock.Section -> if (block.title.isNotBlank()) appendLine("[${block.title.trim()}]")
                is ExportBlock.Checklist -> {
                    block.items.filter { it.text.isNotBlank() }.forEach { appendLine((if (it.checked) "[x] " else "[ ] ") + it.text.trim()) }
                    appendLine()
                }
                is ExportBlock.Image -> appendLine("[Image]").appendLine()
                ExportBlock.Divider -> appendLine("────────").appendLine()
                ExportBlock.PageBreak -> appendLine().appendLine()
                is ExportBlock.Ink -> appendLine("[Drawing]").appendLine()
                is ExportBlock.Field -> if (block.value.isNotBlank()) appendLine("${block.label}: ${block.value}")
            }
        }
    }.trimEnd() + "\n"

    fun toMarkdown(doc: ExportDoc): String = buildString {
        if (doc.title.isNotBlank()) appendLine("# ${doc.title.trim()}").appendLine()
        doc.blocks.forEach { block ->
            when (block) {
                is ExportBlock.Text -> if (block.markdown.isNotBlank()) appendLine(block.markdown.trimEnd()).appendLine()
                is ExportBlock.Section -> if (block.title.isNotBlank()) appendLine("## ${block.title.trim()}")
                is ExportBlock.Checklist -> {
                    block.items.filter { it.text.isNotBlank() }.forEach { appendLine((if (it.checked) "- [x] " else "- [ ] ") + it.text.trim()) }
                    appendLine()
                }
                is ExportBlock.Image -> appendLine("*[Image]*").appendLine()
                ExportBlock.Divider -> appendLine("---").appendLine()
                ExportBlock.PageBreak -> appendLine("<div style=\"page-break-after: always\"></div>").appendLine()
                is ExportBlock.Ink -> appendLine("*[Drawing]*").appendLine()
                is ExportBlock.Field -> if (block.value.isNotBlank()) appendLine("**${block.label}:** ${block.value}  ")
            }
        }
    }.trimEnd() + "\n"

    /** Writes [doc] to cache/exports and returns the file (the only folder the FileProvider shares). */
    suspend fun export(context: Context, doc: ExportDoc, format: ExportFormat): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { deleteRecursively(); mkdirs() }
        val ext = if (format == ExportFormat.CODE) doc.fileExtensionOverride ?: format.extension else format.extension
        val file = File(dir, "${safeName(doc.title)}.$ext")
        file.outputStream().use { out ->
            when (format) {
                ExportFormat.ORBIT_NOTE -> Unit // handled separately via AppContainer
                ExportFormat.TXT -> out.write(toText(doc).toByteArray())
                ExportFormat.MARKDOWN -> out.write(toMarkdown(doc).toByteArray())
                ExportFormat.CODE -> out.write(doc.blocks.filterIsInstance<ExportBlock.Text>().joinToString("\n") { it.styled.text }.toByteArray())
                ExportFormat.PDF -> writePdf(doc.withReadableLinks(), out)
                ExportFormat.IMAGE -> writeLongImage(doc.withReadableLinks(), out)
            }
        }
        file
    }

    fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share note"))
    }

    /** Unsafe characters become spaces ("Trip/plan" → "Trip plan"), then runs of spaces collapse. */
    fun safeName(title: String): String =
        title.replace(Regex("[^\\p{L}\\p{N} _-]+"), " ").replace(Regex("\\s+"), " ").trim().take(60).trim()
            .ifEmpty { "OrbitPad note" }

    // ── PDF ──────────────────────────────────────────────────────────────────

    private fun writePdf(doc: ExportDoc, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            val writer = PdfPageWriter(pdf)
            if (doc.title.isNotBlank()) {
                writer.text(styledTitleForPdf(doc.title.trim(), doc.titleStyle), writer.titlePaint(doc.titleStyle), spacingAfter = 14f)
            }
            doc.blocks.forEach { block ->
                when (block) {
                    is ExportBlock.Text -> if (block.styled.text.isNotBlank()) writer.text(block.styled.toSpanned(), writer.bodyPaint)
                    is ExportBlock.Section -> writer.sectionHeader(block.title)
                    is ExportBlock.Checklist -> {
                        block.items.filter { it.text.isNotBlank() }.forEach {
                            writer.text((if (it.checked) "☑ " else "☐ ") + it.text.trim(), writer.bodyPaint, spacingAfter = 3f)
                        }
                        writer.space(8f)
                    }
                    is ExportBlock.Image -> writer.image(block.path)
                    ExportBlock.Divider -> writer.divider()
                    ExportBlock.PageBreak -> writer.newPage()
                    is ExportBlock.Ink -> writer.ink(block.strokes)
                    is ExportBlock.Field -> if (block.value.isNotBlank()) {
                        val text = SpannableString("${block.label}\n${block.value}").apply {
                            setSpan(StyleSpan(Typeface.BOLD), 0, block.label.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        writer.text(text, writer.bodyPaint)
                    }
                }
            }
            writer.finish()
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    // ── Long Image (PNG) ─────────────────────────────────────────────────────

    private fun writeLongImage(doc: ExportDoc, out: OutputStream) {
        val baseWidth = 1080f
        val margin = 56f
        val contentW = baseWidth - margin * 2f
        val drawOps = mutableListOf<(Canvas) -> Unit>()
        var y = 64f

        val bgColor = 0xFFF4F7FB.toInt()
        val cardBgColor = 0xFFFFFFFF.toInt()
        val cardBorderColor = 0xFFDCE4F0.toInt()
        val sectionTintColor = 0xFFEFF6FF.toInt()
        val accentColor = 0xFF2563EB.toInt()
        val inkColor = 0xFF0F172A.toInt()
        val mutedInkColor = 0xFF64748B.toInt()
        val dividerColor = 0xFFE2E8F0.toInt()

        val titleColor = doc.titleStyle.textColorArgb?.toInt()?.let { argb ->
            if (Color(argb).luminance() > 0.65f) inkColor else argb
        } ?: inkColor

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titleColor
            textSize = 56f
            typeface = titleTypeface(doc.titleStyle)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInkColor
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1D4ED8.toInt()
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sectionCountPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInkColor
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val itemPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val checkedItemPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInkColor
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val displayTitle = doc.title.trim().ifBlank { "Checklist" }
        val styledTitle = styledTitleForPdf(displayTitle, doc.titleStyle)
        val titleLayout = StaticLayout.Builder.obtain(styledTitle, 0, styledTitle.length, titlePaint, contentW.toInt())
            .setLineSpacing(0f, 1.12f)
            .build()
        val titleY = y
        drawOps += { canvas ->
            canvas.save()
            canvas.translate(margin, titleY)
            titleLayout.draw(canvas)
            canvas.restore()
        }
        y += titleLayout.height + 12f

        val checklistBlocks = doc.blocks.filterIsInstance<ExportBlock.Checklist>()
        val allItems = checklistBlocks.flatMap { it.items }.filter { it.text.isNotBlank() }
        val namedSections = doc.blocks.filterIsInstance<ExportBlock.Section>().count { it.title.isNotBlank() }
        if (allItems.isNotEmpty()) {
            val done = allItems.count { it.checked }
            val summary = buildString {
                append("$done of ${allItems.size} checked")
                if (namedSections > 1) append("  ·  $namedSections sections")
            }
            val sumY = y
            val sumLayout = StaticLayout.Builder.obtain(summary, 0, summary.length, subtitlePaint, contentW.toInt()).build()
            drawOps += { canvas ->
                canvas.save()
                canvas.translate(margin, sumY)
                sumLayout.draw(canvas)
                canvas.restore()
            }
            y += sumLayout.height + 18f
        } else {
            y += 6f
        }

        val barY = y
        drawOps += { canvas ->
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            canvas.drawRoundRect(RectF(margin, barY, margin + 104f, barY + 7f), 3.5f, 3.5f, barPaint)
        }
        y += 36f

        val cardPadX = 32f
        val innerW = contentW - cardPadX * 2f
        val boxSize = 36f
        val boxGap = 24f
        val itemTextW = (innerW - boxSize - boxGap).toInt().coerceAtLeast(100)

        var idx = 0
        while (idx < doc.blocks.size) {
            val block = doc.blocks[idx]
            when (block) {
                is ExportBlock.Section -> {
                    val nextChecklist = doc.blocks.getOrNull(idx + 1) as? ExportBlock.Checklist
                    if (nextChecklist != null) {
                        y = recordChecklistCard(
                            drawOps = drawOps,
                            startY = y,
                            margin = margin,
                            contentW = contentW,
                            cardPadX = cardPadX,
                            boxSize = boxSize,
                            boxGap = boxGap,
                            itemTextW = itemTextW,
                            sectionTitle = block.title.trim(),
                            items = nextChecklist.items,
                            cardBgColor = cardBgColor,
                            cardBorderColor = cardBorderColor,
                            sectionTintColor = sectionTintColor,
                            accentColor = accentColor,
                            dividerColor = dividerColor,
                            sectionTitlePaint = sectionTitlePaint,
                            sectionCountPaint = sectionCountPaint,
                            itemPaint = itemPaint,
                            checkedItemPaint = checkedItemPaint,
                        )
                        idx += 2
                        continue
                    } else if (block.title.isNotBlank()) {
                        val layout = StaticLayout.Builder.obtain(block.title.trim(), 0, block.title.trim().length, sectionTitlePaint, contentW.toInt()).build()
                        val sy = y
                        drawOps += { canvas ->
                            canvas.save()
                            canvas.translate(margin, sy)
                            layout.draw(canvas)
                            canvas.restore()
                        }
                        y += layout.height + 14f
                    }
                }
                is ExportBlock.Checklist -> {
                    y = recordChecklistCard(
                        drawOps = drawOps,
                        startY = y,
                        margin = margin,
                        contentW = contentW,
                        cardPadX = cardPadX,
                        boxSize = boxSize,
                        boxGap = boxGap,
                        itemTextW = itemTextW,
                        sectionTitle = "",
                        items = block.items,
                        cardBgColor = cardBgColor,
                        cardBorderColor = cardBorderColor,
                        sectionTintColor = sectionTintColor,
                        accentColor = accentColor,
                        dividerColor = dividerColor,
                        sectionTitlePaint = sectionTitlePaint,
                        sectionCountPaint = sectionCountPaint,
                        itemPaint = itemPaint,
                        checkedItemPaint = checkedItemPaint,
                    )
                }
                is ExportBlock.Text -> {
                    if (block.styled.text.isNotBlank()) {
                        val spanned = block.styled.toSpanned()
                        val layout = StaticLayout.Builder.obtain(spanned, 0, spanned.length, bodyPaint, contentW.toInt())
                            .setLineSpacing(0f, 1.18f)
                            .build()
                        val ty = y
                        drawOps += { canvas ->
                            canvas.save()
                            canvas.translate(margin, ty)
                            layout.draw(canvas)
                            canvas.restore()
                        }
                        y += layout.height + 20f
                    }
                }
                is ExportBlock.Field -> {
                    if (block.value.isNotBlank()) {
                        val content = "${block.label}: ${block.value}"
                        val layout = StaticLayout.Builder.obtain(content, 0, content.length, bodyPaint, contentW.toInt()).build()
                        val fy = y
                        drawOps += { canvas ->
                            canvas.save()
                            canvas.translate(margin, fy)
                            layout.draw(canvas)
                            canvas.restore()
                        }
                        y += layout.height + 16f
                    }
                }
                ExportBlock.Divider -> {
                    val dy = y + 12f
                    drawOps += { canvas ->
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dividerColor; strokeWidth = 2f }
                        canvas.drawLine(margin, dy, margin + contentW, dy, p)
                    }
                    y += 28f
                }
                is ExportBlock.Image -> {
                    val bmp = BitmapFactory.decodeFile(block.path)
                    if (bmp != null) {
                        val scale = min(1f, contentW / bmp.width)
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val iy = y
                        drawOps += { canvas ->
                            canvas.drawBitmap(bmp, null, RectF(margin, iy, margin + drawW, iy + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                            bmp.recycle()
                        }
                        y += drawH + 20f
                    }
                }
                ExportBlock.PageBreak, is ExportBlock.Ink -> Unit
            }
            idx++
        }

        y += 8f
        val footerText = "OrbitPad"
        val footerLayout = StaticLayout.Builder.obtain(footerText, 0, footerText.length, footerPaint, contentW.toInt()).build()
        val footerY = y
        drawOps += { canvas ->
            canvas.save()
            canvas.translate(margin, footerY)
            footerLayout.draw(canvas)
            canvas.restore()
        }
        val totalHeight = (y + footerLayout.height + 52f).coerceAtLeast(320f)

        val maxHeight = 14_000f
        val scale = if (totalHeight > maxHeight) maxHeight / totalHeight else 1f
        val bmpWidth = ceil(baseWidth * scale).toInt().coerceAtLeast(360)
        val bmpHeight = ceil(totalHeight * scale).toInt().coerceAtLeast(320)

        val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(bgColor)
            if (scale != 1f) canvas.scale(scale, scale)
            drawOps.forEach { it(canvas) }
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } finally {
            bitmap.recycle()
        }
    }

    private fun recordChecklistCard(
        drawOps: MutableList<(Canvas) -> Unit>,
        startY: Float,
        margin: Float,
        contentW: Float,
        cardPadX: Float,
        boxSize: Float,
        boxGap: Float,
        itemTextW: Int,
        sectionTitle: String,
        items: List<CheckItem>,
        cardBgColor: Int,
        cardBorderColor: Int,
        sectionTintColor: Int,
        accentColor: Int,
        dividerColor: Int,
        sectionTitlePaint: TextPaint,
        sectionCountPaint: TextPaint,
        itemPaint: TextPaint,
        checkedItemPaint: TextPaint,
    ): Float {
        val visibleItems = items.filter { it.text.isNotBlank() }
        if (visibleItems.isEmpty() && sectionTitle.isBlank()) return startY

        val cardTop = startY
        var cursorY = cardTop
        val cardDrawOps = mutableListOf<(Canvas) -> Unit>()

        if (sectionTitle.isNotBlank()) {
            val doneCount = visibleItems.count { it.checked }
            val countText = if (visibleItems.isNotEmpty()) "$doneCount/${visibleItems.size}" else ""
            val countW = if (countText.isNotEmpty()) sectionCountPaint.measureText(countText) + 16f else 0f
            val secTitleW = (contentW - cardPadX * 2f - countW).toInt().coerceAtLeast(120)
            val secLayout = StaticLayout.Builder.obtain(sectionTitle, 0, sectionTitle.length, sectionTitlePaint, secTitleW)
                .setLineSpacing(0f, 1.15f)
                .build()
            val headerHeight = max(secLayout.height.toFloat(), 36f) + 36f
            val headerTop = cursorY
            val headerBottom = headerTop + headerHeight
            cardDrawOps += { canvas ->
                val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sectionTintColor }
                val path = Path().apply {
                    addRoundRect(
                        RectF(margin, headerTop, margin + contentW, headerBottom),
                        floatArrayOf(28f, 28f, 28f, 28f, 0f, 0f, 0f, 0f),
                        Path.Direction.CW,
                    )
                }
                canvas.drawPath(path, tintPaint)
                canvas.save()
                canvas.translate(margin + cardPadX, headerTop + (headerHeight - secLayout.height) / 2f)
                secLayout.draw(canvas)
                canvas.restore()
                if (countText.isNotEmpty()) {
                    val textW = sectionCountPaint.measureText(countText)
                    val baseline = headerTop + headerHeight / 2f - (sectionCountPaint.ascent() + sectionCountPaint.descent()) / 2f
                    canvas.drawText(countText, margin + contentW - cardPadX - textW, baseline, sectionCountPaint)
                }
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dividerColor; strokeWidth = 2f }
                canvas.drawLine(margin, headerBottom, margin + contentW, headerBottom, rulePaint)
            }
            cursorY = headerBottom
        }

        if (visibleItems.isEmpty()) {
            val emptyMsg = "No items yet"
            val emptyLayout = StaticLayout.Builder.obtain(emptyMsg, 0, emptyMsg.length, sectionCountPaint, itemTextW).build()
            val rowTop = cursorY
            val rowH = emptyLayout.height + 40f
            cardDrawOps += { canvas ->
                canvas.save()
                canvas.translate(margin + cardPadX, rowTop + 20f)
                emptyLayout.draw(canvas)
                canvas.restore()
            }
            cursorY += rowH
        } else {
            visibleItems.forEachIndexed { index, item ->
                val text = item.text.trim()
                val paint = if (item.checked) checkedItemPaint else itemPaint
                val textLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, itemTextW)
                    .setLineSpacing(0f, 1.15f)
                    .build()
                val rowPadY = 22f
                val rowContentH = max(textLayout.height.toFloat(), boxSize)
                val rowH = rowContentH + rowPadY * 2f
                val rowTop = cursorY
                val boxTop = rowTop + (rowH - boxSize) / 2f
                val boxLeft = margin + cardPadX
                val textTop = rowTop + (rowH - textLayout.height) / 2f
                val textLeft = boxLeft + boxSize + boxGap

                cardDrawOps += { canvas ->
                    if (index > 0) {
                        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F5F9.toInt(); strokeWidth = 2f }
                        canvas.drawLine(margin + cardPadX, rowTop, margin + contentW - cardPadX, rowTop, rulePaint)
                    }
                    val boxRect = RectF(boxLeft, boxTop, boxLeft + boxSize, boxTop + boxSize)
                    if (item.checked) {
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                        canvas.drawRoundRect(boxRect, 10f, 10f, fillPaint)
                        val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xFFFFFFFF.toInt()
                            style = Paint.Style.STROKE
                            strokeWidth = 4.5f
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                        }
                        val checkPath = Path().apply {
                            moveTo(boxLeft + boxSize * 0.24f, boxTop + boxSize * 0.52f)
                            lineTo(boxLeft + boxSize * 0.43f, boxTop + boxSize * 0.72f)
                            lineTo(boxLeft + boxSize * 0.77f, boxTop + boxSize * 0.30f)
                        }
                        canvas.drawPath(checkPath, checkPaint)
                    } else {
                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0xFF94A3B8.toInt()
                            style = Paint.Style.STROKE
                            strokeWidth = 2.8f
                        }
                        canvas.drawRoundRect(boxRect, 10f, 10f, strokePaint)
                    }

                    canvas.save()
                    canvas.translate(textLeft, textTop)
                    textLayout.draw(canvas)
                    canvas.restore()
                }
                cursorY += rowH
            }
        }

        val cardBottom = cursorY
        drawOps += { canvas ->
            val cardRect = RectF(margin, cardTop, margin + contentW, cardBottom)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBgColor }
            canvas.drawRoundRect(cardRect, 28f, 28f, fillPaint)
            cardDrawOps.forEach { it(canvas) }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cardBorderColor
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            canvas.drawRoundRect(cardRect, 28f, 28f, borderPaint)
        }
        return cardBottom + 24f
    }

    /** Keeps bold, italic, underline, text color and highlight from the rich-text editor. */
    private fun AnnotatedString.toSpanned(): CharSequence {
        val spannable = SpannableString(text)
        spanStyles.forEach { range ->
            val style = range.item
            val start = range.start.coerceIn(0, text.length)
            val end = range.end.coerceIn(start, text.length)
            if (start == end) return@forEach
            fun set(what: Any) = spannable.setSpan(what, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            if ((style.fontWeight?.weight ?: 0) >= FontWeight.SemiBold.weight) set(StyleSpan(Typeface.BOLD))
            if (style.fontStyle == FontStyle.Italic) set(StyleSpan(Typeface.ITALIC))
            if (style.textDecoration?.contains(TextDecoration.Underline) == true) set(UnderlineSpan())
            if (style.color != Color.Unspecified) set(ForegroundColorSpan(style.color.toArgb()))
            if (style.background != Color.Unspecified) set(BackgroundColorSpan(style.background.toArgb()))
        }
        return spannable
    }

    private fun styledTitleForPdf(title: String, style: ResolvedTitleStyle): CharSequence {
        val spannable = SpannableString(title)
        if (style.underline) {
            spannable.setSpan(UnderlineSpan(), 0, title.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        style.highlightArgb?.let { argb ->
            spannable.setSpan(BackgroundColorSpan(argb.toInt()), 0, title.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return spannable
    }

    private fun titleTypeface(style: ResolvedTitleStyle): Typeface {
        val baseFamily = when (style.font) {
            NoteFont.SANS -> Typeface.SANS_SERIF
            NoteFont.SERIF -> Typeface.SERIF
            NoteFont.MONO -> Typeface.MONOSPACE
            NoteFont.SCRIPT -> Typeface.create("cursive", Typeface.NORMAL)
            NoteFont.ELEGANT_LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            NoteFont.EXECUTIVE_MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            NoteFont.ACADEMIC_SERIF -> Typeface.SERIF
            NoteFont.SLAB_SERIF -> Typeface.create("sans-serif-slab", Typeface.NORMAL)
            NoteFont.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            NoteFont.CONDENSED_LIGHT -> Typeface.create("sans-serif-condensed-light", Typeface.NORMAL)
            NoteFont.CASUAL -> Typeface.create("casual", Typeface.NORMAL)
            NoteFont.ROUNDED -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
            NoteFont.SMALL_CAPS -> Typeface.create("sans-serif-smallcaps", Typeface.NORMAL)
            NoteFont.HEADLINE_BLACK -> Typeface.create("sans-serif-black", Typeface.BOLD)
            NoteFont.SERIF_MONO -> Typeface.create("serif-monospace", Typeface.NORMAL)
            NoteFont.VINTAGE_TYPEWRITER -> Typeface.MONOSPACE
            NoteFont.GOTHIC_CALLIGRAPHY -> Typeface.create("cursive", Typeface.NORMAL)
            NoteFont.MINIMALIST_THIN -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
            NoteFont.SUBHEAD_SEMI -> Typeface.create("sans-serif-medium", Typeface.BOLD)
            NoteFont.JOURNAL_CURSIVE -> Typeface.create("cursive", Typeface.ITALIC)
            NoteFont.FORMAL_CORPORATE -> Typeface.create("sans-serif-black", Typeface.BOLD)
        }
        return Typeface.create(baseFamily, if (style.bold) Typeface.BOLD else Typeface.NORMAL)
    }

    /** Transparent border (stroke units) around rasterized ink, so anti-aliased edges aren't clipped. */
    private const val RASTER_PADDING = 8f

    /** Lays content top-to-bottom on A4 pages, breaking text between lines. */
    private class PdfPageWriter(private val pdf: PdfDocument) {
        private val pageW = 595
        private val pageH = 842
        private val margin = 54f
        private val contentW = pageW - margin * 2
        private val bottom = pageH - margin
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var y = margin

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Slate.toArgb(); textSize = 11.5f }

        fun titlePaint(style: ResolvedTitleStyle) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.textColorArgb?.toInt() ?: Slate.toArgb()
            textSize = 20f
            typeface = titleTypeface(style)
        }

        private val canvas get() = (page ?: newPage().let { page!! }).canvas

        fun newPage() {
            page?.let(pdf::finishPage)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
            y = margin
        }

        private fun ensure(height: Float) {
            if (page == null || (y + height > bottom && y > margin)) newPage()
        }

        fun space(amount: Float) {
            y += amount
        }

        fun sectionHeader(title: String) {
            if (title.isBlank()) return
            ensure(28f)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1D4ED8.toInt()
                textSize = 13f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val clean = title.trim()
            val layout = StaticLayout.Builder.obtain(clean, 0, clean.length, paint, contentW.toInt()).build()
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 3f
            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFCBD5E1.toInt()
                strokeWidth = 1f
            }
            canvas.drawLine(margin, y, margin + contentW, y, rulePaint)
            y += 7f
        }

        fun text(content: CharSequence, paint: TextPaint, spacingAfter: Float = 8f) {
            val layout = StaticLayout.Builder.obtain(content, 0, content.length, paint, contentW.toInt())
                .setLineSpacing(0f, 1.2f)
                .build()
            var line = 0
            while (line < layout.lineCount) {
                ensure((layout.getLineBottom(line) - layout.getLineTop(line)).toFloat())
                val available = bottom - y
                var last = line
                while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - layout.getLineTop(line) <= available) last++
                val top = layout.getLineTop(line).toFloat()
                val lineBottom = layout.getLineBottom(last).toFloat()
                canvas.save()
                canvas.translate(margin, y - top)
                canvas.clipRect(0f, top, contentW, lineBottom)
                layout.draw(canvas)
                canvas.restore()
                y += lineBottom - top
                line = last + 1
                if (line < layout.lineCount) newPage()
            }
            y += spacingAfter
        }

        fun divider() {
            ensure(18f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Slate.copy(alpha = 0.3f).toArgb(); strokeWidth = 1f }
            canvas.drawLine(margin, y + 8f, margin + contentW, y + 8f, paint)
            y += 18f
        }

        fun image(path: String) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= contentW * 2) sample *= 2
            val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
            val maxH = bottom - margin
            val scale = min(contentW / bitmap.width, maxH / bitmap.height)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            ensure(h)
            canvas.drawBitmap(bitmap, null, RectF(margin, y, margin + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            bitmap.recycle()
            y += h + 10f
        }

        fun ink(strokes: List<Stroke>) {
            val visible = strokes.filterNot { it.isEraser }
            if (visible.isEmpty()) return
            var xMin = Float.MAX_VALUE
            var yMin = Float.MAX_VALUE
            var xMax = -Float.MAX_VALUE
            var yMax = -Float.MAX_VALUE
            visible.forEach { s ->
                val box = s.shape.computeBoundingBox() ?: return@forEach
                xMin = min(xMin, box.xMin); yMin = min(yMin, box.yMin)
                xMax = max(xMax, box.xMax); yMax = max(yMax, box.yMax)
            }
            if (xMin > xMax) return
            val w = max(1f, xMax - xMin)
            val h = max(1f, yMax - yMin)
            val scale = min(contentW / w, (bottom - margin) / h)
            ensure(h * scale)
            if (strokes.any { it.isEraser }) {
                // Erase marks need DST_OUT, which PDF pages don't support: rasterize this block.
                val pad = RASTER_PADDING
                val bmp = InkThumbnails.renderPng(strokes, Slate, maxPx = 1600, paddingPx = pad)
                if (bmp != null) {
                    val decoded = BitmapFactory.decodeByteArray(bmp, 0, bmp.size)
                    if (decoded != null) {
                        val dest = RectF(
                            margin - pad * scale,
                            y - pad * scale,
                            margin + (w + pad) * scale,
                            y + (h + pad) * scale,
                        )
                        canvas.drawBitmap(decoded, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                        decoded.recycle()
                    }
                }
            } else {
                canvas.save()
                canvas.translate(margin, y)
                canvas.scale(scale, scale)
                canvas.translate(-xMin, -yMin)
                InkThumbnails.drawStrokes(canvas, strokes, Slate, scale = scale)
                canvas.restore()
            }
            y += h * scale + 10f
        }

        fun finish() {
            if (page == null) newPage()
            page?.let(pdf::finishPage)
            page = null
        }
    }
}

/** Opens the default calendar app with an event pre-filled from the note. False if no calendar app. */
fun sendToCalendar(context: Context, title: String, description: String, startMillis: Long): Boolean {
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, title.ifBlank { "OrbitPad note" })
        .putExtra(CalendarContract.Events.DESCRIPTION, description.take(4000))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 60 * 60 * 1000L)
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
