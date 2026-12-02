package com.nex.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun InfoDialog(data: InfoData, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Okay", color = NexColors.Accent, fontWeight = FontWeight.Bold) } },
        title = { Text(data.title, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                data.subtitle?.let {
                    Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                data.sections.forEach { s ->
                    s.header?.let {
                        Text(it, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    }
                    s.rows.forEach { (k, v) ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(k, Modifier.width(104.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(v, Modifier.weight(1f), fontSize = 13.sp)
                        }
                    }
                }
            }
        },
    )
}

@Composable
fun OptionDialog(title: String, options: List<String>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        title = { Text(title, fontSize = 18.sp) },
        text = {
            Column {
                options.forEachIndexed { i, o ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(i) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = false, onClick = { onPick(i) })
                        Spacer(Modifier.width(8.dp))
                        Text(o)
                    }
                }
            }
        },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    onOk: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 18.sp) },
        text = { TextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onOk(text) }) { Text("OKE", color = NexColors.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("BATAL", color = NexColors.Muted) } },
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    names: List<String>,
    okText: String = "OKE",
    onOk: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 18.sp) },
        text = {
            Column {
                Text(message)
                if (names.isNotEmpty()) {
                    Spacer(Modifier.size(10.dp))
                    names.take(4).forEach {
                        Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (names.size > 4) {
                        Text("dan ${names.size - 4} lainnya", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onOk) { Text(okText, color = NexColors.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("BATAL", color = NexColors.Muted) } },
    )
}

@Composable
fun BusyDialog() {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(32.dp))
                Spacer(Modifier.width(16.dp))
                Text("Memproses…")
            }
        },
    )
}

/** Pemilih folder tujuan untuk Pindah / Salin (gaya MX). */
@Composable
fun FolderPicker(
    move: Boolean,
    count: Int,
    onConfirm: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val root = remember { FileOps.root }
    var cur by remember { mutableStateOf(root) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val dirs by produceState(emptyList<Pair<File, Int>>(), cur, refresh) {
        value = withContext(Dispatchers.IO) { FileOps.listDirs(cur) }
    }
    fun up() {
        if (cur.path == root.path) onDismiss() else cur = cur.parentFile ?: root
    }

    Dialog(
        onDismissRequest = { up() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(NexColors.GradTop, Color.White)))
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { up() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = NexColors.Ink)
                        }
                        Text(
                            if (move) "Pindah" else "Salin", color = NexColors.Ink,
                            fontWeight = FontWeight.Medium, fontSize = 20.sp, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Tutup", tint = NexColors.Ink) }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Folder, null, Modifier.size(14.dp), tint = NexColors.Muted)
                        Spacer(Modifier.width(8.dp))
                        Text("$count item dipilih", fontSize = 12.sp, color = NexColors.Muted)
                    }
                }
                val rel = cur.relativeTo(root).path.replace(File.separatorChar, '/')
                Text(
                    "Penyimpanan Telepon" + if (rel.isNotEmpty()) " / " + rel.replace("/", " / ") else "",
                    color = NexColors.Link, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn(Modifier.weight(1f)) {
                    items(dirs, key = { it.first.path }) { (f, n) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { cur = f }.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolderGlyph(NexColors.Folder, Modifier.size(68.dp, 50.dp))
                            Spacer(Modifier.width(18.dp))
                            Column {
                                Text(f.name, fontSize = 16.sp, color = NexColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$n folder", fontSize = 12.sp, color = NexColors.Muted)
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.clickable { creating = true }.padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, null, Modifier.size(20.dp), tint = NexColors.IconDark)
                        Text("BUAT", fontSize = 11.sp, color = NexColors.IconDark)
                    }
                    Button(
                        onClick = { onConfirm(cur) },
                        shape = RoundedCornerShape(3.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexColors.Accent, contentColor = Color.White),
                    ) { Text(if (move) "PINDAH KE SINI" else "SALIN KE SINI", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
            }
        }
    }

    if (creating) {
        TextInputDialog(
            title = "Buat folder", initial = "",
            onOk = { name -> FileOps.mkdir(cur, name); creating = false; refresh++ },
            onDismiss = { creating = false },
        )
    }
}

/** Dialog izin "akses semua berkas" saat aplikasi pertama kali dibuka (gaya MX). */
@Composable
fun AllFilesDialog(onOpenSettings: () -> Unit, onLater: () -> Unit) {
    var why by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onLater,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = RoundedCornerShape(4.dp), color = Color.White) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(width = 96.dp, height = 74.dp), contentAlignment = Alignment.Center) {
                        FolderGlyph(Color(0xFFC8B29B), Modifier.fillMaxSize())
                        Icon(
                            Icons.Filled.Lock, null, Modifier.align(Alignment.Center).offset(y = 6.dp).size(26.dp),
                            tint = Color(0xFF9C8268),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "Dibutuhkan akses ke semua berkas pada perangkat untuk memutar video, audio & ada sulih teks.",
                        color = Color(0xFF5A5F73), fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 22.sp,
                    )
                    if (why) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Android 11 ke atas membatasi akses ke folder. Izin ini dipakai untuk membaca video dan file subtitel di folder yang sama, serta memindah, menyalin, mengganti nama, dan menghapus berkas.",
                            color = NexColors.Muted, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(3.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexColors.Accent, contentColor = Color.White),
                    ) { Text("BUKA SETELAN", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onLater) {
                        Text("NANTI SAJA", color = NexColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Row(
                Modifier.clickable { why = !why }.padding(top = 14.dp, bottom = 6.dp, start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Info, null, Modifier.size(15.dp), tint = Color(0xFF6FA8F5))
                Spacer(Modifier.width(6.dp))
                Text("Kenapa saya melihat ini?", color = Color(0xFF6FA8F5), fontSize = 12.sp)
            }
        }
    }
}
