package com.levinium.photos.ui

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.levinium.photos.EditorViewModel
import com.levinium.photos.cancelColorPicker
import com.levinium.photos.previewPickerColor
import com.levinium.photos.usePickerColor
import com.levinium.photos.SystemBarSizes
import com.levinium.photos.Tool

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: EditorViewModel, bars: SystemBarSizes, onExit: () -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmOverwrite by remember { mutableStateOf(false) }
    var confirmClose by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    fun requestClose() {
        if (vm.isDirty && vm.loadError == null) confirmClose = true else onExit()
    }

    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) vm.overwrite() else vm.message = "Overwrite cancelled"
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) vm.saveCopy() else vm.message = "Storage permission is needed to save on this Android version"
    }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }
    LaunchedEffect(vm.shareIntent) {
        vm.shareIntent?.let {
            context.startActivity(it)
            vm.shareIntent = null
        }
    }
    LaunchedEffect(vm.writeRequest) {
        vm.writeRequest?.let {
            writeLauncher.launch(IntentSenderRequest.Builder(it).build())
            vm.writeRequest = null
        }
    }
    LaunchedEffect(vm.needsStoragePermission) {
        if (vm.needsStoragePermission) {
            vm.needsStoragePermission = false
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    // Back steps out of the open tool first; with none open it closes the photo.
    BackHandler {
        if (vm.picker.eyedropping) {
            vm.picker.eyedropping = false
        } else if (vm.picker.pick != null) {
            vm.cancelColorPicker()
        } else if (vm.textDraft != null) {
            vm.finishText()
        } else if (vm.selectedId != null) {
            vm.selectedId = null
        } else if (vm.tool != Tool.NONE) {
            vm.openTool(Tool.NONE)
        } else {
            requestClose()
        }
    }

    Scaffold(
        // The tool bar pads itself for the navigation bar; the top app bar pads for the status bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().padding(bottom = 140.dp)) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                title = {},
                navigationIcon = {
                    IconButton(onClick = ::requestClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    // A long press on Undo lists every step to jump to.
                    LongPressIconButton(
                        onClick = vm::undo,
                        onLongClick = { historyOpen = true },
                        enabled = vm.canUndo || vm.canRedo,
                        dimmed = !vm.canUndo,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = vm::redo, enabled = vm.canRedo) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = vm::share, enabled = vm.image != null && !vm.busy) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                    Button(
                        onClick = vm::saveCopy,
                        enabled = vm.image != null && !vm.busy,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) { Text("Save") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Save as copy") },
                                leadingIcon = { Icon(Icons.Outlined.FileCopy, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    vm.saveCopy()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Overwrite original…") },
                                leadingIcon = { Icon(Icons.Outlined.SaveAs, contentDescription = null) },
                                enabled = vm.sourceUri != null,
                                onClick = {
                                    menuOpen = false
                                    confirmOverwrite = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit history") },
                                leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                                enabled = vm.canUndo || vm.canRedo,
                                onClick = {
                                    menuOpen = false
                                    historyOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("About") },
                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    aboutOpen = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            if (vm.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            val error = vm.loadError
            if (error != null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Could not open the image: $error", Modifier.padding(24.dp))
                }
            } else {
                EditorCanvas(vm, Modifier.weight(1f))
                val draft = vm.textDraft
                val pick = vm.picker.pick
                if (pick != null && vm.picker.eyedropping) {
                    EyedropperBar({ vm.picker.eyedropping = false })
                } else if (pick != null) {
                    ColorPickerPanel(
                        PickerUi(vm.picker.hsv, pick.start, vm.picker.recent),
                        PickerActions(
                            change = vm::previewPickerColor,
                            eyedropper = { vm.picker.eyedropping = true },
                            cancel = vm::cancelColorPicker,
                            use = vm::usePickerColor,
                        ),
                    )
                } else if (draft != null) {
                    // Typing: the mark is on the photo, and the bar above the keyboard fills it in.
                    TextEntryBar(draft, vm::typeText, vm::cancelText, vm::finishText)
                } else {
                    // No tools for an image that could not be opened: they would wait for it forever.
                    if (vm.tool != Tool.NONE) {
                        ToolHeader(
                            toolLabel(vm.tool),
                            onCancel = vm::cancelTool,
                            onApply = { vm.openTool(Tool.NONE) },
                            canApply = vm.pendingErase == null,
                        )
                        ToolOptions(vm, bars)
                    }
                    ToolBar(vm)
                }
            }
        }
    }

    if (confirmOverwrite) {
        AlertDialog(
            onDismissRequest = { confirmOverwrite = false },
            title = { Text("Overwrite the original?") },
            text = { Text("The original image is replaced with the edited one. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    confirmOverwrite = false
                    vm.overwrite()
                }) { Text("Overwrite original") }
            },
            dismissButton = { TextButton(onClick = { confirmOverwrite = false }) { Text("Cancel") } },
        )
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Save your changes?") },
            text = { Text("This photo has edits that are not saved yet.") },
            confirmButton = {
                Button(onClick = {
                    confirmClose = false
                    vm.saveCopy(then = onExit)
                }) { Text("Save copy") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmClose = false
                        onExit()
                    }) { Text("Discard edits") }
                    TextButton(onClick = { confirmClose = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (historyOpen) {
        val (steps, applied) = remember(vm.ops) { vm.historySteps() }
        HistorySheet(steps, applied, onPick = vm::jumpTo, onDismiss = { historyOpen = false })
    }

    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
}

