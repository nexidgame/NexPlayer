package com.nex.player

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

private val Accent = Color(0xFF64B5F6)

@Composable private fun T(t: String, size: Int = 14, color: Color = Color.White, m: Modifier = Modifier) =
    Text(t, m, color = color, fontSize = size.sp)

/** pick: kunci warna yang sedang diedit, null = halaman utama. */
@Composable
fun SubtitleStyle(pick: String?, onPick: (String) -> Unit, scale: Int, onScale: (Int) -> Unit, onChange: () -> Unit) {
    val c = LocalContext.current
    val p = subPrefs(c)
    var tick by remember { mutableIntStateOf(0) }
    fun put(f: android.content.SharedPreferences.Editor.() -> Unit) { p.edit().apply(f).apply(); tick++; onChange() }
    if (pick != null) {
        val def = when (pick) { "cText" -> -1; "cWindow" -> 0x88000000.toInt(); else -> 0xFF000000.toInt() }
        ColorPicker(p.getInt(pick, def), pick == "cWindow") { put { putInt(pick, it) } }
        return
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            Toast.makeText(c, "${importFonts(c, u)} fon ditambahkan", Toast.LENGTH_SHORT).show(); tick++
        }
    }
    var more by remember { mutableStateOf(false) }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            tick.let { } // dibaca agar tampilan diperbarui saat nilai berubah
            @Composable fun check(label: String, k: String, def: Boolean, enabled: Boolean = true, m: Modifier = Modifier) =
                Row(m.clickable(enabled = enabled) { put { putBoolean(k, !p.getBoolean(k, def)) } }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(p.getBoolean(k, def), { v -> put { putBoolean(k, v) } }, enabled = enabled,
                        colors = CheckboxDefaults.colors(checkedColor = Accent))
                    T(label)
                }
            @Composable fun slide(label: String, value: Int, range: IntRange, unit: String = "", set: (Int) -> Unit) =
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (label.isNotEmpty()) T(label, 13, Color.LightGray, Modifier.width(84.dp))
                    Slider(value.toFloat(), { set(it.roundToInt()) }, Modifier.weight(1f),
                        valueRange = range.first.toFloat()..range.last.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent))
                    T("$value$unit", 13, m = Modifier.width(48.dp).padding(start = 8.dp))
                }
            @Composable fun drop(label: String, current: String, items: List<String>, set: (Int) -> Unit) =
                Row(verticalAlignment = Alignment.CenterVertically) {
                    var open by remember { mutableStateOf(false) }
                    T(label, 13, Color.LightGray, Modifier.width(96.dp))
                    Box {
                        Row(Modifier.width(180.dp).clickable { open = true }.padding(vertical = 10.dp), Arrangement.SpaceBetween) {
                            T(current); T(if (open) "▴" else "▾")
                        }
                        DropdownMenu(open, { open = false }, Modifier.background(Color(0xF2000000)).width(200.dp)) {
                            items.forEachIndexed { i, s -> DropdownMenuItem({ T(s) }, { open = false; set(i) }) }
                        }
                    }
                }
            @Composable fun swatch(k: String, def: Int) = Box(
                Modifier.padding(horizontal = 8.dp).size(40.dp, 20.dp).background(Color(p.getInt(k, def)))
                    .border(1.dp, Color.Gray).clickable { onPick(k) })

            T("Tata Letak", 15)
            val aligns = listOf("Kiri", "Tengah", "Kanan")
            drop("Penyelarasan", aligns[p.getInt("align", 1)], aligns) { put { putInt("align", it) } }
            slide("Batas Bawah", p.getInt("bottom", 8), 0..160) { put { putInt("bottom", it) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                check("Latar Belakang", "window", false); swatch("cWindow", 0x88000000.toInt())
            }
            check("Sesuaikan subtitel ke dalam ukuran video", "fit", true)

            T("Teks", 15, m = Modifier.padding(top = 12.dp))
            val fonts = listOf("Pilih Folder Fon…") + fontNames(c)
            drop("Fon", p.getString("font", "Standar")!!, fonts) { i ->
                if (i == 0) folder.launch(null) else put { putString("font", fonts[i]) }
            }
            slide("Ukuran", p.getInt("size", 22), 16..60) { put { putInt("size", it) } }
            slide("Skala", scale, 50..400, "%") { onScale(it); tick++; onChange() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Warna", 13, Color.LightGray, Modifier.width(76.dp)); swatch("cText", -1)
                check("Tebal", "bold", true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                check("Warna latar belakang", "bg", false); swatch("cBg", 0xFF000000.toInt())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                check("Tepian", "edge", true); swatch("cEdge", 0xFF000000.toInt())
                Box(Modifier.weight(1f)) { slide("", p.getInt("edgeW", 80), 50..300, "%") { put { putInt("edgeW", it) } } }
            }
            Row(Modifier.fillMaxWidth().clickable { more = !more }.padding(vertical = 12.dp), Arrangement.SpaceBetween) {
                T("Tingkat Lanjut"); T(if (more) "▴" else "▾", color = Accent)
            }
            if (more) Column(Modifier.fillMaxWidth().background(Color(0x22FFFFFF)).padding(8.dp)) {
                // Opsi mesin SSA/stroke milik MX tidak ada padanannya di ExoPlayer: ditampilkan nonaktif
                @Composable fun off(t: String, on: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, null, Modifier.padding(12.dp), enabled = false); T(t, color = Color.Gray)
                }
                off("Tingkatkan pengolahan guratan (stroke)", true)
                Row {
                    check("Bayangan", "shadow", true, m = Modifier.weight(1f))
                    check("'Fade Out' (Memudar)", "fade", true, m = Modifier.weight(1f))
                }
                off("Tingkatkan pengolahan SSA", false)
                off("Tingkatkan pengolahan skrip yang kompleks", true)
                off("Abaikan jenis fon yang ada di subtitel SSA", false)
                off("Abaikan jenis fon rusak yang ada di subtitel SSA (percobaan)", false)
            }
        }
}

@Composable
private fun ColorPicker(start: Int, alpha: Boolean, set: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    var a by remember { mutableIntStateOf(start ushr 24) }
    val rgb = android.graphics.Color.HSVToColor(a, floatArrayOf(h, s, v))
    fun emit() = set(android.graphics.Color.HSVToColor(a, floatArrayOf(h, s, v)))

    fun Modifier.touch(f: (Offset, Float, Float) -> Unit) = pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown()
            f(d.position, size.width.toFloat(), size.height.toFloat())
            drag(d.id) { it.consume(); f(it.position, size.width.toFloat(), size.height.toFloat()) }
        }
    }
    @Composable fun bar(value: Float, top: Color, bottom: Color, set: (Float) -> Unit) =
        Canvas(Modifier.size(32.dp, 200.dp).touch { o, _, hh -> set((1f - o.y / hh).coerceIn(0f, 1f)); emit() }) {
            val x = size.width / 2
            drawLine(Brush.verticalGradient(listOf(top, bottom)), Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
            drawCircle(Color.White, 8.dp.toPx(), Offset(x, (1f - value) * size.height))
        }

    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        Canvas(Modifier.size(200.dp).touch { o, w, hh ->
            h = (360f - Math.toDegrees(atan2(o.y - hh / 2, o.x - w / 2).toDouble()).toFloat()) % 360f
            if (v == 0f) { v = 1f; s = 1f }
            emit()
        }) {
            val r = size.width / 2 - 14.dp.toPx()
            // sudut 0 = merah di kanan, searah jarum jam
            val wheel = listOf(360f, 300f, 240f, 180f, 120f, 60f, 0f).map { Color.hsv(it % 360f, 1f, 1f) }
            drawCircle(Brush.sweepGradient(wheel), r, style = Stroke(8.dp.toPx()))
            drawCircle(Color(rgb), r * 0.53f)
            val t = Math.toRadians(-h.toDouble())
            drawCircle(Color.hsv(h, 1f, 1f), 14.dp.toPx(), center + Offset((r * cos(t)).toFloat(), (r * sin(t)).toFloat()))
        }
        bar(1f - s, Color.White, Color.hsv(h, 1f, 1f)) { s = 1f - it }
        bar(v, Color.White, Color.Black) { v = it }
        if (alpha) bar(a / 255f, Color.White, Color.Transparent) { a = (it * 255).roundToInt() }
    }
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.Center) {
        val names = if (alpha) listOf("R", "G", "B", "A") else listOf("R", "G", "B")
        names.forEachIndexed { i, n ->
            val shift = intArrayOf(16, 8, 0, 24)[i]
            T("$n:", m = Modifier.padding(start = 12.dp, end = 4.dp))
            BasicTextField(((rgb ushr shift) and 255).toString(), { txt ->
                val x = (txt.filter(Char::isDigit).takeLast(3).toIntOrNull() ?: 0).coerceAtMost(255)
                val new = (rgb and (255 shl shift).inv()) or (x shl shift)
                val out = FloatArray(3).also { android.graphics.Color.colorToHSV(new, it) }
                h = out[0]; s = out[1]; v = out[2]; a = new ushr 24; emit()
            }, Modifier.width(44.dp), textStyle = TextStyle(Color.White, 15.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), cursorBrush = SolidColor(Color.White))
        }
    }
}
