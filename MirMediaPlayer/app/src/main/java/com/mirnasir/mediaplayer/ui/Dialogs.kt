package com.mirnasir.mediaplayer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mirnasir.mediaplayer.FolderInfo
import com.mirnasir.mediaplayer.MediaEntry
import com.mirnasir.mediaplayer.PlayerViewModel
import com.mirnasir.mediaplayer.SortMode
import com.mirnasir.mediaplayer.filterItems
import com.mirnasir.mediaplayer.sortFolders
import com.mirnasir.mediaplayer.sortItems

sealed interface Dlg {
    data object None : Dlg
    data object Folders : Dlg
    data class Files(val folder: FolderInfo) : Dlg
    data class Sort(val back: Dlg) : Dlg
    data class FileSearchInput(
        val title: String,
        val pool: List<MediaEntry>,
        val folderKey: String,
        val folderLabel: String?
    ) : Dlg
    data class FileResults(val matches: List<MediaEntry>, val folderKey: String, val folderLabel: String) : Dlg
    data object MainSearchInput : Dlg
    data class MainSearchChoice(val query: String, val folders: List<FolderInfo>, val files: List<MediaEntry>) : Dlg
    data class FolderResults(val folders: List<FolderInfo>) : Dlg
    data object Rename : Dlg
    data object ConfirmDelete : Dlg
    data object About : Dlg
}

data class DialogAction(val label: String, val onClick: () -> Unit)

@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: List<DialogAction>,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = DialogBg,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth(0.95f).heightIn(max = 640.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(10.dp))
                Column(Modifier.weight(1f, fill = false)) { content() }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    actions.forEach { a ->
                        TextButton(onClick = a.onClick) { Text(a.label, fontSize = 14.sp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Color.White,
        fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 6.dp)
    )
}

@Composable
private fun ChoiceList(labels: List<String>, onPick: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth()) {
        itemsIndexed(labels) { i, label -> ListRow(label) { onPick(i) } }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    hint: String,
    initial: TextFieldValue,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    var value by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AppDialog(
        title = title,
        onDismiss = onCancel,
        actions = listOf(
            DialogAction(confirmLabel) { onConfirm(value.text) },
            DialogAction("Cancel", onCancel)
        )
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(hint) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConfirm(value.text) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
    }
}

@Composable
fun DialogHost(vm: PlayerViewModel, dialog: Dlg, setDialog: (Dlg) -> Unit) {
    val close = { setDialog(Dlg.None) }
    when (dialog) {
        Dlg.None -> Unit
        Dlg.Folders -> FoldersDialog(vm, setDialog)
        is Dlg.Files -> FilesDialog(vm, dialog, setDialog)
        is Dlg.Sort -> SortDialog(vm, dialog, setDialog)
        is Dlg.FileSearchInput -> TextInputDialog(
            title = dialog.title,
            hint = "Type file or folder name...",
            initial = TextFieldValue(""),
            confirmLabel = "Search",
            onConfirm = { q ->
                val matches = sortItems(filterItems(dialog.pool, q), vm.sortMode)
                if (matches.isEmpty()) {
                    vm.say("No matching files found")
                    close()
                } else {
                    val label = dialog.folderLabel ?: ("Search: " + q.trim().ifEmpty { "All" })
                    setDialog(Dlg.FileResults(matches, dialog.folderKey, label))
                }
            },
            onCancel = close
        )
        is Dlg.FileResults -> FileResultsDialog(vm, dialog, setDialog)
        Dlg.MainSearchInput -> TextInputDialog(
            title = "Search Folders & Media",
            hint = "Search folder or audio/video file...",
            initial = TextFieldValue(""),
            confirmLabel = "Search",
            onConfirm = { raw ->
                val q = raw.trim().lowercase()
                val folders = sortFolders(
                    vm.folders.filter { f ->
                        q.isEmpty() || f.lname.contains(q) || f.items.any { it.lname.contains(q) }
                    },
                    vm.sortMode
                )
                val files = sortItems(filterItems(vm.pool, q), vm.sortMode)
                if (folders.isEmpty() && files.isEmpty()) {
                    vm.say("No matching folders or files found")
                    close()
                } else {
                    setDialog(Dlg.MainSearchChoice(q, folders, files))
                }
            },
            onCancel = close
        )
        is Dlg.MainSearchChoice -> AppDialog(
            title = "Search Results for \"" + dialog.query.ifEmpty { "All" } + "\"",
            onDismiss = close,
            actions = listOf(DialogAction("Cancel", close))
        ) {
            ChoiceList(
                listOf("Folders (${dialog.folders.size})", "Files (${dialog.files.size})")
            ) { which ->
                if (which == 0) {
                    if (dialog.folders.isEmpty()) vm.say("No matching folders found")
                    else setDialog(Dlg.FolderResults(dialog.folders))
                } else {
                    if (dialog.files.isEmpty()) vm.say("No matching files found")
                    else setDialog(Dlg.FileResults(dialog.files, "", "Search Results"))
                }
            }
        }
        is Dlg.FolderResults -> AppDialog(
            title = "Matching Folders (${dialog.folders.size})",
            onDismiss = close,
            actions = listOf(DialogAction("Close", close))
        ) {
            ChoiceList(dialog.folders.map { "${it.name} (${it.items.size} items)" }) { i ->
                dialog.folders.getOrNull(i)?.let { setDialog(Dlg.Files(it)) }
            }
        }
        Dlg.Rename -> {
            val item = vm.currentItem
            if (item == null) {
                close()
            } else {
                val baseLen = item.name.length - (item.name.substringAfterLast('.', "").let { if (it.isEmpty()) 0 else it.length + 1 })
                TextInputDialog(
                    title = "Rename File",
                    hint = "Enter new file name",
                    initial = TextFieldValue(item.name, TextRange(0, baseLen.coerceAtLeast(0))),
                    confirmLabel = "Rename",
                    onConfirm = { name ->
                        close()
                        vm.renameCurrent(name)
                    },
                    onCancel = close
                )
            }
        }
        Dlg.ConfirmDelete -> AppDialog(
            title = "Confirm Delete",
            onDismiss = close,
            actions = listOf(
                DialogAction("Yes") {
                    close()
                    vm.deleteCurrent()
                },
                DialogAction("No", close)
            )
        ) {
            Text("Are you sure you want to delete the current file?", color = Color.White, fontSize = 16.sp)
        }
        Dlg.About -> AboutDialog(close)
    }
}

@Composable
private fun FoldersDialog(vm: PlayerViewModel, setDialog: (Dlg) -> Unit) {
    val sorted = sortFolders(vm.folders, vm.sortMode)
    val unit = if (vm.audioMode) "audio" else "video"
    val all = vm.allFolder()
    val counts = sorted.groupingBy { it.lname }.eachCount()

    val labels = ArrayList<String>()
    labels.add("${all.name} (${all.items.size} $unit)")
    sorted.forEach { f ->
        var l = f.name
        if ((counts[f.lname] ?: 0) > 1) {
            val parent = f.path.trimEnd('/').substringBeforeLast('/', "").substringAfterLast('/')
            if (parent.isNotEmpty()) l += " in $parent"
        }
        labels.add("$l (${f.items.size} $unit)")
    }

    var title = (if (vm.audioMode) "Audio Folders (" else "Video Folders (") +
        sorted.size + ") [" + vm.sortMode.short + "]"
    if (vm.scanning) title += " - scanning..."

    AppDialog(
        title = title,
        onDismiss = { setDialog(Dlg.None) },
        actions = listOf(
            DialogAction("Sort") { setDialog(Dlg.Sort(Dlg.Folders)) },
            DialogAction("Search") {
                setDialog(
                    Dlg.FileSearchInput(
                        if (vm.audioMode) "Search Audio Files" else "Search Video Files",
                        vm.pool, "", if (vm.audioMode) "Search Audio" else "Search Videos"
                    )
                )
            },
            DialogAction("Rescan") {
                vm.rescan()
                setDialog(Dlg.None)
            },
            DialogAction("Close") { setDialog(Dlg.None) }
        )
    ) {
        ChoiceList(labels) { which ->
            if (which == 0) setDialog(Dlg.Files(all))
            else sorted.getOrNull(which - 1)?.let { setDialog(Dlg.Files(it)) }
        }
    }
}

@Composable
private fun FilesDialog(vm: PlayerViewModel, d: Dlg.Files, setDialog: (Dlg) -> Unit) {
    val items = sortItems(vm.itemsForFolder(d.folder.key), vm.sortMode)
    val labels = items.mapIndexed { i, it -> "${i + 1}. ${it.name}" }
    AppDialog(
        title = "${d.folder.name} (${items.size} | ${vm.sortMode.short})",
        onDismiss = { setDialog(Dlg.None) },
        actions = listOf(
            DialogAction("Sort") { setDialog(Dlg.Sort(d)) },
            DialogAction("Search") {
                setDialog(Dlg.FileSearchInput("Search in ${d.folder.name}", items, d.folder.key, d.folder.name))
            },
            DialogAction("Back") { setDialog(Dlg.Folders) }
        )
    ) {
        if (items.isEmpty()) {
            Text("Is folder me ab koi file nahi.", color = Color.White, fontSize = 16.sp)
        } else {
            ChoiceList(labels) { which ->
                setDialog(Dlg.None)
                vm.playItems(items, which, d.folder.key, d.folder.name, persist = true, presorted = true)
                vm.say("Playing from folder: ${d.folder.name}", toast = false)
            }
        }
    }
}

@Composable
private fun SortDialog(vm: PlayerViewModel, d: Dlg.Sort, setDialog: (Dlg) -> Unit) {
    val modes = SortMode.values().toList()
    val labels = modes.map { it.label + if (it == vm.sortMode) " [Selected]" else "" }
    AppDialog(
        title = "Sort By (${vm.sortMode.short})",
        onDismiss = { setDialog(d.back) },
        actions = listOf(DialogAction("Cancel") { setDialog(d.back) })
    ) {
        ChoiceList(labels) { which ->
            val chosen = modes[which]
            vm.setSort(chosen)
            vm.say("Sorted by ${chosen.label}", toast = false)
            setDialog(d.back)
        }
    }
}

@Composable
private fun FileResultsDialog(vm: PlayerViewModel, d: Dlg.FileResults, setDialog: (Dlg) -> Unit) {
    val labels = d.matches.mapIndexed { i, it -> "${i + 1}. ${it.name} (${it.folderName})" }
    AppDialog(
        title = "Search Results (${d.matches.size})",
        onDismiss = { setDialog(Dlg.None) },
        actions = listOf(
            DialogAction("Play All Matches") {
                setDialog(Dlg.None)
                vm.playItems(d.matches, 0, d.folderKey, d.folderLabel, persist = false, presorted = true)
            },
            DialogAction("Close") { setDialog(Dlg.None) }
        )
    ) {
        ChoiceList(labels) { which ->
            setDialog(Dlg.None)
            vm.playItems(d.matches, which, d.folderKey, d.folderLabel, persist = false, presorted = true)
        }
    }
}

@Composable
private fun AboutDialog(onClose: () -> Unit) {
    AppDialog(
        title = "About",
        onDismiss = onClose,
        actions = listOf(DialogAction("Close", onClose))
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Accessible Media Player", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(APP_VERSION, color = Color(0xFFB0BEC5), fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Text(CREATED_BY, color = Color(0xFFFFF59D), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Mukammal Usage Guide", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() })
            GUIDE.forEach { s ->
                Spacer(Modifier.height(12.dp))
                Text(s.title, color = Color(0xFF90CAF9), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(4.dp))
                Text(s.body, color = Color.White, fontSize = 15.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text(CREATED_BY, color = Color(0xFFFFF59D), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
