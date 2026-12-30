package com.nex.player

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.text.Cue
import java.io.File

internal fun subPrefs(c: Context) = c.getSharedPreferences("nex_sub", 0)

/** Menyalin font dari folder pilihan agar bisa dipakai sebagai Typeface. */
internal fun importFonts(c: Context, tree: Uri): Int {
    val dir = File(c.filesDir, "fonts").apply { mkdirs() }
    var n = 0
    DocumentFile.fromTreeUri(c, tree)?.listFiles()?.forEach { f ->
        val name = f.name ?: return@forEach
        if (name.endsWith(".ttf", true) || name.endsWith(".otf", true)) runCatching {
            c.contentResolver.openInputStream(f.uri)!!.use { i -> File(dir, name).outputStream().use { i.copyTo(it) } }
            n++
        }
    }
    return n
}

internal fun fontNames(c: Context): List<String> =
    listOf("Mono", "Sans Serif", "Serif", "Standar") + File(c.filesDir, "fonts").list().orEmpty().sorted()

private fun typeface(c: Context, name: String): Typeface = when (name) {
    "Mono" -> Typeface.MONOSPACE
    "Sans Serif" -> Typeface.SANS_SERIF
    "Serif" -> Typeface.SERIF
    "Standar" -> Typeface.DEFAULT
    else -> runCatching { Typeface.createFromFile(File(c.filesDir, "fonts/$name")) }.getOrDefault(Typeface.DEFAULT)
}

/** Penggambar subtitel sendiri: tepian, bayangan, latar, memudar. */
class SubView(c: Context) : View(c) {
    private var cues: List<Cue> = emptyList()

    fun setCues(list: List<Cue>) {
        val fade = subPrefs(context).getBoolean("fade", true)
        if (list.isEmpty() && cues.isNotEmpty() && fade) {
            animate().alpha(0f).setDuration(250).withEndAction { cues = list; invalidate() }.start()
        } else {
            animate().cancel(); alpha = 1f; cues = list; invalidate()
        }
    }

    /** Di dalam bingkai video atau menutupi seluruh layar. */
    fun place(root: ViewGroup) {
        val fit = subPrefs(context).getBoolean("fit", true)
        val target = if (fit) root.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_content_frame) else root
        if (parent !== target) {
            (parent as? ViewGroup)?.removeView(this)
            target.addView(this, FrameLayout.LayoutParams(-1, -1))
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val p = subPrefs(context)
        val sp = resources.displayMetrics.scaledDensity
        val dp = resources.displayMetrics.density
        var bottom = height - p.getInt("bottom", 8) * dp
        val align = p.getInt("align", 1)
        for (cue in cues.asReversed()) {
            cue.bitmap?.let { b ->
                val w = (if (cue.size == Cue.DIMEN_UNSET) 0.8f else cue.size) * width
                val h = w * b.height / b.width
                canvas.drawBitmap(b, null, RectF((width - w) / 2, bottom - h, (width + w) / 2, bottom), null)
                bottom -= h
            }
            val text = cue.text?.toString() ?: continue
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
            paint.textSize = p.getInt("size", 22) * sp * Prefs.subScale / 100f
            val base = typeface(context, p.getString("font", "Standar")!!)
            paint.typeface = Typeface.create(base, if (p.getBoolean("bold", true)) Typeface.BOLD else Typeface.NORMAL)
            val max = (width - 16 * dp).toInt().coerceAtLeast(1)
            val how = when (align) { 0 -> Layout.Alignment.ALIGN_NORMAL; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_CENTER }
            fun layout() = StaticLayout.Builder.obtain(text, 0, text.length, paint, max).setAlignment(how).build()
            val l = layout()
            val top = bottom - l.height
            val fill = Paint()
            if (p.getBoolean("window", false)) {
                fill.color = p.getInt("cWindow", 0x88000000.toInt())
                canvas.drawRect(0f, top - 4 * dp, width.toFloat(), bottom + 4 * dp, fill)
            }
            canvas.save()
            canvas.translate(8 * dp, top)
            if (p.getBoolean("bg", false)) {
                fill.color = p.getInt("cBg", Color.BLACK)
                for (i in 0 until l.lineCount) canvas.drawRect(l.getLineLeft(i) - 4 * dp,
                    l.getLineTop(i).toFloat(), l.getLineRight(i) + 4 * dp, l.getLineBottom(i).toFloat(), fill)
            }
            if (p.getBoolean("shadow", true)) paint.setShadowLayer(3 * dp, 2 * dp, 2 * dp, Color.BLACK)
            if (p.getBoolean("edge", true)) {
                paint.style = Paint.Style.STROKE
                paint.strokeJoin = Paint.Join.ROUND
                paint.strokeWidth = paint.textSize * 0.12f * p.getInt("edgeW", 80) / 100f
                paint.color = p.getInt("cEdge", Color.BLACK)
                l.draw(canvas)
                paint.clearShadowLayer()
            }
            paint.style = Paint.Style.FILL
            paint.color = p.getInt("cText", Color.WHITE)
            l.draw(canvas)
            canvas.restore()
            bottom = top - 4 * dp
        }
    }
}
