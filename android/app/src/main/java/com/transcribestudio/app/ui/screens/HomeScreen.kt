package com.transcribestudio.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.transcribestudio.app.data.InputMode
import com.transcribestudio.app.ui.components.SectionTag
import com.transcribestudio.app.ui.components.formatFileSize
import com.transcribestudio.app.ui.theme.StudioColors
import com.transcribestudio.app.viewmodel.MainUiState

@Composable
fun HomeScreen(
    state: MainUiState,
    onSelectInputMode: (InputMode) -> Unit,
    onUrlChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onClearFile: () -> Unit,
    onPreferCaptionsChange: (Boolean) -> Unit,
    onIncludeTimestampsChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onStartTranscription: () -> Unit,
    onCancelJob: () -> Unit,
    onClearError: () -> Unit,
    contentPadding: PaddingValues,
) {
    val clipboard = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Signature tilted Acid Lime editorial ribbon (inspired by the reference visual)
        EditorialLimeHero()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Section 01: Source Mode Switcher
            SectionTag(index = "01", label = "Select source")

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = StudioColors.PineSurface,
                border = BorderStroke(1.dp, StudioColors.PineBorder),
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    InputMode.entries.forEach { mode ->
                        val selected = mode == state.inputMode
                        val label = if (mode == InputMode.YOUTUBE) "YOUTUBE" else "MEDIA FILE"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (selected) StudioColors.AcidLime else Color.Transparent)
                                .clickable(enabled = !state.isBusy) { onSelectInputMode(mode) }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (mode == InputMode.YOUTUBE) Icons.Rounded.Link else Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selected) StudioColors.InkOnLime else StudioColors.TextSecondary,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) StudioColors.InkOnLime else StudioColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Source Input Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StudioColors.PineSurface,
                border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.inputMode == InputMode.YOUTUBE) {
                        Text(
                            text = "PASTE ANY YOUTUBE LINK",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioColors.AcidLime,
                        )
                        OutlinedTextField(
                            value = state.youtubeUrl,
                            onValueChange = onUrlChange,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.isBusy,
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            placeholder = {
                                Text(
                                    "https://youtu.be/... or watch?v=...",
                                    color = StudioColors.TextMuted,
                                )
                            },
                            colors = studioTextFieldColors(),
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = StudioColors.AcidLime,
                                )
                            },
                            trailingIcon = {
                                if (state.youtubeUrl.isNotEmpty()) {
                                    IconButton(onClick = { onUrlChange("") }, enabled = !state.isBusy) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear link",
                                            tint = StudioColors.TextSecondary,
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val pasted = clipboard.getText()?.text.orEmpty()
                                            if (pasted.isNotBlank()) onUrlChange(pasted.trim())
                                        },
                                        enabled = !state.isBusy,
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentPaste,
                                            contentDescription = "Paste link",
                                            tint = StudioColors.AcidLime,
                                        )
                                    }
                                }
                            },
                        )
                        Text(
                            text = "Works with Shorts, Live, Music, and direct Share → Transcribe Studio from the YouTube app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.TextSecondary,
                        )
                    } else {
                        Text(
                            text = "LOCAL AUDIO OR VIDEO FILE",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioColors.AcidLime,
                        )
                        val file = state.selectedFile
                        if (file == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StudioColors.PineSurfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = StudioColors.AcidLime.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable(enabled = !state.isBusy, onClick = onPickFile)
                                    .padding(vertical = 28.dp, horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(StudioColors.AcidLime),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.UploadFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp),
                                            tint = StudioColors.InkOnLime,
                                        )
                                    }
                                    Text(
                                        text = "TAP TO CHOOSE FILE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StudioColors.TextPrimary,
                                    )
                                    Text(
                                        text = "MP3 · WAV · M4A · AAC · OGG · FLAC · MP4 · MKV · WEBM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioColors.TextSecondary,
                                    )
                                }
                            }
                        } else {
                            val isVideo = file.mimeType.startsWith("video/")
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = StudioColors.PineSurfaceElevated,
                                border = BorderStroke(1.dp, StudioColors.AcidLime.copy(alpha = 0.65f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(StudioColors.AcidLime),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isVideo) Icons.Rounded.VideoFile else Icons.Rounded.AudioFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = StudioColors.InkOnLime,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = StudioColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${if (isVideo) "VIDEO" else "AUDIO"} // ${formatFileSize(file.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioColors.AcidLime,
                                        )
                                    }
                                    IconButton(onClick = onClearFile, enabled = !state.isBusy) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove file",
                                            tint = StudioColors.TextSecondary,
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onPickFile,
                                enabled = !state.isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
                            ) {
                                Text(
                                    "SWAP FILE",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StudioColors.AcidLime,
                                )
                            }
                        }
                    }
                }
            }

            // Section 02: Output Config
            SectionTag(index = "02", label = "Output config")

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = StudioColors.PineSurface,
                border = BorderStroke(1.dp, StudioColors.PineBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StudioToggleRow(
                        title = "Include timestamps",
                        subtitle = "Prefix each line with [MM:SS] inside the .txt",
                        checked = state.settings.includeTimestamps,
                        enabled = !state.isBusy,
                        onCheckedChange = onIncludeTimestampsChange,
                    )

                    if (state.inputMode == InputMode.YOUTUBE) {
                        HorizontalDivider(color = StudioColors.PineBorder)
                        StudioToggleRow(
                            title = "Prefer YouTube captions",
                            subtitle = "Instant fetch; falls back to on-device Whisper",
                            checked = state.settings.preferCaptions,
                            enabled = !state.isBusy,
                            onCheckedChange = onPreferCaptionsChange,
                        )
                    }

                    HorizontalDivider(color = StudioColors.PineBorder)

                    OutlinedTextField(
                        value = state.settings.language,
                        onValueChange = onLanguageChange,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.isBusy,
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = studioTextFieldColors(),
                        label = {
                            Text(
                                "LANGUAGE CODE (OPTIONAL)",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        placeholder = {
                            Text("Auto-detect (or en, hi, es, fr...)", color = StudioColors.TextMuted)
                        },
                    )
                }
            }

            // Error banner
            AnimatedVisibility(visible = state.errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = StudioColors.DangerContainer,
                    border = BorderStroke(1.dp, StudioColors.Danger.copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.Danger,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onClearError, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = StudioColors.Danger,
                            )
                        }
                    }
                }
            }

            // Progress or CTA
            if (state.isBusy) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = StudioColors.PineSurfaceElevated,
                    border = BorderStroke(1.5.dp, StudioColors.AcidLime),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.jobTitle.ifBlank { "PROCESSING..." }.uppercase(),
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${state.jobProgress}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = StudioColors.AcidLime,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (state.jobProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = StudioColors.AcidLime,
                            trackColor = StudioColors.PineBlack,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.jobStage.ifBlank { "Running locally on device..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onCancelJob) {
                                Text(
                                    "CANCEL",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioColors.Danger,
                                )
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = onStartTranscription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioColors.AcidLime,
                        contentColor = StudioColors.InkOnLime,
                    ),
                ) {
                    Text(
                        text = "TRANSCRIBE TO .TXT",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * Tilted #D8F06F electric lime band with heavy #001713 condensed headline
 * and crisp outlined echo text, directly capturing the visual signature
 * of the uploaded reference image.
 */
@Composable
private fun EditorialLimeHero() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
            .clipToBounds(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationZ = -2.1f
                    scaleX = 1.08f
                }
                .background(StudioColors.AcidLime)
                .padding(horizontal = 26.dp, vertical = 18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "AUDIO",
                        style = TextStyle(
                            color = StudioColors.InkOnLime,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1.2).sp,
                        ),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = StudioColors.InkOnLime,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = ".TXT",
                        style = TextStyle(
                            color = StudioColors.InkOnLime,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-1.2).sp,
                        ),
                    )
                }
                Text(
                    text = "ONE APP / OFFLINE",
                    style = TextStyle(
                        color = StudioColors.InkOnLime,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp,
                        drawStyle = Stroke(
                            miter = 4f,
                            width = 3f,
                            join = StrokeJoin.Round,
                        ),
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StudioToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = StudioColors.TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.TextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioColors.InkOnLime,
                checkedTrackColor = StudioColors.AcidLime,
                checkedBorderColor = StudioColors.AcidLime,
                uncheckedThumbColor = StudioColors.TextSecondary,
                uncheckedTrackColor = StudioColors.PineBlack,
                uncheckedBorderColor = StudioColors.PineBorderStrong,
            ),
        )
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = StudioColors.TextPrimary,
    unfocusedTextColor = StudioColors.TextPrimary,
    focusedContainerColor = StudioColors.PineBlack,
    unfocusedContainerColor = StudioColors.PineBlack,
    focusedBorderColor = StudioColors.AcidLime,
    unfocusedBorderColor = StudioColors.PineBorderStrong,
    cursorColor = StudioColors.AcidLime,
    focusedLabelColor = StudioColors.AcidLime,
    unfocusedLabelColor = StudioColors.TextSecondary,
)
