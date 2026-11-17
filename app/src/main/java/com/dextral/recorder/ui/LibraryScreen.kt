package com.dextral.recorder.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.dextral.recorder.AppContainer
import com.dextral.recorder.core.Fmt
import com.dextral.recorder.core.Library
import com.dextral.recorder.core.RecordingInfo
import com.dextral.recorder.core.SortOrder
import com.dextral.recorder.data.RecordingsRepository
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

fun shareRecording(ctx: Context, c: AppContainer, info: RecordingInfo) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", c.repo.file(info.name))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = RecordingsRepository.mime(info.name)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, "Share recording"))
}

@Composable
fun LibraryScreen(c: AppContainer, activity: Activity, onOpen: (String) -> Unit, onTrim: (String) -> Unit, snack: SnackbarHostState) {
    val items by c.repo.items.collectAsState()
    val favs by c.prefs.favourites.collectAsState()
    val sort by c.prefs.sort.collectAsState()
    var query by remember { mutableStateOf("") }
    var favOnly by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<RecordingInfo?>(null) }
    var deleting by remember { mutableStateOf<RecordingInfo?>(null) }
    var exportPending by remember { mutableStateOf<RecordingInfo?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // Below Android 10 there is no storage permission to write to Music/, so the system file picker is used instead.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val info = exportPending
        val uri = r.data?.data
        exportPending = null
        if (info != null && uri != null) scope.launch {
            snack.showSnackbar(if (c.repo.copyTo(info, uri)) "Saved a copy" else "Could not save the copy")
        }
    }

    fun export(info: RecordingInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scope.launch { snack.showSnackbar(if (c.repo.exportToMusic(info)) "Saved to Music/Recordings" else "Could not export") }
        } else {
            exportPending = info
            picker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(RecordingsRepository.mime(info.name)).putExtra(Intent.EXTRA_TITLE, info.name))
        }
    }

    val shown = Library.filterSort(items, query, sort, favs, favOnly)
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search recordings") },
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    SortOrder.entries.forEach { o ->
                        DropdownMenuItem(text = { Text(o.label + if (o == sort) "  ✓" else "") }, onClick = { c.prefs.setSort(o); sortMenu = false })
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = favOnly, onClick = { favOnly = !favOnly }, label = { Text("Favourites") })
            Text("${shown.size} of ${items.size}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
        }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(if (items.isEmpty()) "No recordings yet. Record something first." else "Nothing matches.", style = MaterialTheme.typography.bodyLarge)
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.name }) { r ->
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clickable { onOpen(r.name) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            "${Fmt.duration(r.durationMs)} · ${Fmt.size(r.size)} · ${dateFmt.format(Date(r.modified))}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { c.prefs.toggleFavourite(r.name) }) {
                        Icon(if (r.name in favs) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite", tint = MaterialTheme.colorScheme.primary)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = r })
                            DropdownMenuItem(text = { Text("Trim") }, onClick = { menu = false; onTrim(r.name) })
                            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; shareRecording(ctx, c, r) })
                            DropdownMenuItem(text = { Text("Save to Music/Recordings") }, onClick = { menu = false; export(r) })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; deleting = r })
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }

    renaming?.let { r ->
        var text by remember(r.name) { mutableStateOf(r.title) }
        AlertDialog(
            onDismissRequest = { renaming = null }, title = { Text("Rename") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    renaming = null
                    scope.launch { if (c.repo.rename(r, text) == null) snack.showSnackbar("That name is not valid") }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text("Delete recording?") },
            text = { Text("\"${r.title}\" will be deleted permanently. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { deleting = null; scope.launch { c.repo.delete(r) } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
