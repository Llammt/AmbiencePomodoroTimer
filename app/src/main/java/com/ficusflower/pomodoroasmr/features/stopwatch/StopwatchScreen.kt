package com.ficusflower.pomodoroasmr.features.stopwatch

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ficusflower.pomodoroasmr.R
import com.ficusflower.pomodoroasmr.domain.audio.AudioMode
import com.ficusflower.pomodoroasmr.domain.audio.mapIndexToAudioMode
import com.ficusflower.pomodoroasmr.domain.engines.StopwatchStatus
import org.koin.androidx.compose.koinViewModel

@Composable
fun StopwatchScreen(
    viewModel: StopwatchViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    StopwatchContent(
        state = uiState,
        onStart = viewModel::onStart,
        onPause = viewModel::onPause,
        onStop = viewModel::onStopClicked,
        onConfirmSave = viewModel::onConfirmSave,
        onDiscardSave = viewModel::onDiscardSave,
        onDismissDialog = viewModel::onDismissDialog,
        onAudioSelected = viewModel::onAudioSelected
    )
}

@Composable
fun StopwatchContent(
    state: StopwatchUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onConfirmSave: () -> Unit = {},
    onDiscardSave: () -> Unit = {},
    onDismissDialog: () -> Unit = {},
    onAudioSelected: (AudioMode) -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.stopwatch_text_label),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Выпадающий список выбора аудиотрека (аналогично Помидору)
            SoundSelectionDropdown(
                modifier = Modifier.fillMaxWidth(),
                enabled = state.isAudioSelectionEnabled,
                onModeSelected = onAudioSelected
            )

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = state.formattedTime,
                fontSize = 56.sp,
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(modifier = Modifier.height(48.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StartPauseSessionButton(
                    state = state,
                    onStart = onStart,
                    onPause = onPause,
                    onResume = onStart
                )

                StopSessionButton(clicked = onStop)
            }
            StopwatchImageFooter(modifier = Modifier)
        }

        if (state.showSaveDialog) {
            DurationSavingDialogue(
                formattedTime = state.formattedTime,
                onConfirm = onConfirmSave,
                onDiscard = onDiscardSave,
                onDismissRequest = onDismissDialog
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundSelectionDropdown(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onModeSelected: (AudioMode) -> Unit
) {
    val context = LocalContext.current
    val labelText = stringResource(R.string.ambient_sound_menu_text_label)
    val baseOptions = stringArrayResource(R.array.ambient_sound_list)
    val defaultCustomName = stringResource(R.string.custom_filename_text_label)

    var customSoundName by remember { mutableStateOf<String?>(null) }

    val options = remember(customSoundName) {
        val list = baseOptions.toMutableList()
        if (customSoundName != null && list.isNotEmpty()) {
            list[list.lastIndex] = customSoundName!!
        }
        list
    }

    var expanded by remember { mutableStateOf(false) }
    var selectedOption by remember { mutableStateOf(baseOptions.getOrElse(1) { "" }) }

    LaunchedEffect(Unit) {
        onModeSelected(mapIndexToAudioMode(1))
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )

                val uriString = uri.toString()
                val fileName = getFileNameFromUri(context, uri) ?: defaultCustomName

                customSoundName = fileName
                selectedOption = fileName

                onModeSelected(AudioMode.CustomAmbient(uriString))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val lightGreenField = Color(0xFFDCE5D8)
    val sandAccentMenu = Color(0xFFF7EFE0)

    Column(
        modifier = modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = labelText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )

        ExposedDropdownMenuBox(
            expanded = expanded && enabled,
            onExpandedChange = { if (enabled) expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                readOnly = true,
                value = selectedOption,
                onValueChange = {},
                enabled = enabled,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = lightGreenField,
                    unfocusedContainerColor = lightGreenField,
                    disabledContainerColor = lightGreenField.copy(alpha = 0.6f),
                    focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                ),
                modifier = Modifier
                    .menuAnchor(type = MenuAnchorType.PrimaryNotEditable, enabled = enabled)
                    .fillMaxWidth()
            )

            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    surface = sandAccentMenu,
                    surfaceContainer = sandAccentMenu,
                    surfaceContainerHigh = sandAccentMenu
                )
            ) {
                ExposedDropdownMenu(
                    expanded = expanded && enabled,
                    onDismissRequest = { expanded = false }
                ) {
                    options.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            onClick = {
                                if (index == options.lastIndex) {
                                    expanded = false
                                    filePickerLauncher.launch(arrayOf("audio/*"))
                                } else {
                                    selectedOption = option
                                    expanded = false
                                    onModeSelected(mapIndexToAudioMode(index))
                                }
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                        )
                    }
                }
            }
        }
    }
}

private fun getFileNameFromUri(context: android.content.Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        try {
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    result = cursor.getString(index)
                }
            }
        } finally {
            cursor?.close()
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result?.lastIndexOf('/')
        if (cut != null && cut != -1) {
            result = result?.substring(cut + 1)
        }
    }
    return result
}

@Composable
fun StartPauseSessionButton(
    state: StopwatchUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit
) {
    Button(
        onClick = {
            when (state.status) {
                StopwatchStatus.IDLE -> onStart()
                StopwatchStatus.RUNNING -> onPause()
                StopwatchStatus.PAUSED -> onResume()
            }
        }
    ) {
        val buttonText = when (state.status) {
            StopwatchStatus.IDLE -> stringResource(R.string.start_button_text_label)
            StopwatchStatus.RUNNING -> stringResource(R.string.pause_button_text_label)
            StopwatchStatus.PAUSED -> stringResource(R.string.resume_button_text_label)
        }

        Text(
            text = buttonText,
            fontFamily = FontFamily(Font(R.font.kurale_regular)),
            fontSize = 24.sp
        )
    }
}

@Composable
fun StopSessionButton(clicked: () -> Unit) {
    Button(onClick = clicked) {
        Text(
            text = stringResource(R.string.stop_button_text_label),
            fontFamily = FontFamily(Font(R.font.kurale_regular)),
            fontSize = 24.sp
        )
    }
}

@Composable
private fun DurationSavingDialogue(
    formattedTime: String,
    onConfirm: () -> Unit,
    onDiscard: () -> Unit,
    onDismissRequest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.pomodoro_session_if_user_want_to_save_work_time)) },
        text = {
            Text(stringResource(R.string.pomodoro_session_work_time_dialog_info, formattedTime))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.pomodoro_session_save_work_time))
            }
        },
        dismissButton = {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.pomodoro_session_not_save_work_time))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun StopwatchContentPreview() {
    MaterialTheme {
        StopwatchContent(
            state = StopwatchUiState(
                status = StopwatchStatus.RUNNING,
                formattedTime = "12:34",
                showSaveDialog = false
            ),
            onStart = {},
            onPause = {},
            onStop = {}
        )
    }
}

@Composable
fun StopwatchImageFooter(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.stopwatch_footer),
        contentDescription = null,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun StopwatchImageHeader(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.stopwatch_header),
        contentDescription = null,
        modifier = modifier.fillMaxWidth()
    )
}