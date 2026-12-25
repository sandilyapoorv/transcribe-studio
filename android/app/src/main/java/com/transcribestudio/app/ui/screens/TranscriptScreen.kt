package com.transcribestudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.transcribestudio.app.data.LocalTranscript
import com.transcribestudio.app.ui.components.StudioGridBackground
import com.transcribestudio.app.ui.components.formatDuration
import com.transcribestudio.app.ui.theme.StudioColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptScreen(
    transcript: LocalTranscript,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onSaveTxt: (LocalTranscript, Boolean) -> Unit,
    onShareTxt: (LocalTranscript, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showTimestamps by remember(transcript.id) {
        mutableStateOf(transcript.includeTimestamps && transcript.timestampedText.isNotBlank())
    }
    var searchQuery by remember(transcript.id) { mutableStateOf("") }

    val displayedText = remember(transcript, showTimestamps) {
        transcript.textForDisplay(showTimestamps)
    }

    val annotated = remember(displayedText, searchQuery) {
        highlightMatches(displayedText, searchQuery.trim())
    }

    val matchCount = remember(displayedText, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) 0 else Regex(Regex.escape(q), RegexOption.IGNORE_CASE).findAll(displayedText).count()
    }

    StudioGridBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = StudioColors.PineBlack.copy(alpha = 0.94f),
                            titleContentColor = StudioColors.TextPrimary,
                            navigationIconContentColor = StudioColors.AcidLime,
                            actionIconContentColor = StudioColors.TextSecondary,
                        ),
                        title = {
                            Column {
                                Text(
                                    text = transcript.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${transcript.wordCount} WORDS · ${formatDuration(transcript.durationSeconds)} · ${transcript.language.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioColors.AcidLime,
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            IconButton(onClick = { onCopy(displayedText) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy transcript", tint = StudioColors.AcidLime)
                            }
                            IconButton(onClick = { onDelete(transcript.id) }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Delete transcript",
                                    tint = StudioColors.Danger,
                                )
                            }
                        },
                    )
                    HorizontalDivider(color = StudioColors.PineBorder)
                }
            },
            bottomBar = {
                Surface(
                    color = StudioColors.PineBlack,
                    border = BorderStroke(1.dp, StudioColors.PineBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onShareTxt(transcript, showTimestamps) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
                        ) {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = StudioColors.AcidLime,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "SHARE .TXT",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudioColors.TextPrimary,
                            )
                        }
                        Button(
                            onClick = { onSaveTxt(transcript, showTimestamps) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioColors.AcidLime,
                                contentColor = StudioColors.InkOnLime,
                            ),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "SAVE .TXT",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (transcript.timestampedText.isNotBlank()) {
                        FilterChip(
                            selected = showTimestamps,
                            onClick = { showTimestamps = !showTimestamps },
                            shape = RoundedCornerShape(6.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioColors.AcidLime,
                                selectedLabelColor = StudioColors.InkOnLime,
                                selectedLeadingIconColor = StudioColors.InkOnLime,
                                containerColor = StudioColors.PineSurface,
                                labelColor = StudioColors.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = showTimestamps,
                                borderColor = StudioColors.PineBorderStrong,
                                selectedBorderColor = StudioColors.AcidLime,
                            ),
                            leadingIcon = {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = {
                                Text(
                                    if (showTimestamps) "TIMESTAMPS ON" else "TIMESTAMPS OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StudioColors.PineSurfaceElevated,
                        border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
                    ) {
                        Text(
                            text = transcript.method.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.AcidLime,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    placeholder = { Text("Search in transcript...", color = StudioColors.TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = StudioColors.TextPrimary,
                        unfocusedTextColor = StudioColors.TextPrimary,
                        focusedContainerColor = StudioColors.PineSurface,
                        unfocusedContainerColor = StudioColors.PineSurface,
                        focusedBorderColor = StudioColors.AcidLime,
                        unfocusedBorderColor = StudioColors.PineBorderStrong,
                        cursorColor = StudioColors.AcidLime,
                    ),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = StudioColors.AcidLime) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$matchCount",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioColors.AcidLime,
                                )
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = StudioColors.TextSecondary)
                                }
                            }
                        }
                    },
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = StudioColors.PineSurface,
                    border = BorderStroke(1.dp, StudioColors.PineBorder),
                ) {
                    SelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            if (displayedText.isBlank()) {
                                Text(
                                    text = "No speech was detected in this recording.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioColors.TextSecondary,
                                )
                            } else {
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        lineHeight = 24.sp,
                                        fontFamily = if (showTimestamps) FontFamily.Monospace else FontFamily.Default,
                                    ),
                                    color = StudioColors.TextPrimary,
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun highlightMatches(text: String, query: String): AnnotatedString {
    if (query.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        val regex = Regex(Regex.escape(query), RegexOption.IGNORE_CASE)
        regex.findAll(text).forEach { match ->
            addStyle(
                style = SpanStyle(
                    background = StudioColors.AcidLime,
                    color = StudioColors.InkOnLime,
                    fontWeight = FontWeight.Black,
                ),
                start = match.range.first,
                end = match.range.last + 1,
            )
        }
    }
}
