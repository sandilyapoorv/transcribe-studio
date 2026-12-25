package com.transcribestudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.transcribestudio.app.data.LocalTranscript
import com.transcribestudio.app.ui.components.SectionTag
import com.transcribestudio.app.ui.components.formatDuration
import com.transcribestudio.app.ui.theme.StudioColors
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<LocalTranscript>,
    onOpenTranscript: (LocalTranscript) -> Unit,
    onDeleteTranscript: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioColors.PineSurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(34.dp),
                        tint = StudioColors.AcidLime,
                    )
                }
                Text(
                    text = "NO SAVED .TXT FILES",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioColors.TextPrimary,
                )
                Text(
                    text = "Every completed YouTube or audio/video transcription is stored offline right here for instant export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextSecondary,
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTag(
                index = String.format(Locale.US, "%02d", items.size),
                label = "Offline transcripts",
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        itemsIndexed(items, key = { _, item -> item.id }) { idx, item ->
            val isYt = item.sourceType == "youtube"
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenTranscript(item) },
                shape = RoundedCornerShape(12.dp),
                color = StudioColors.PineSurface,
                border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isYt) StudioColors.AcidLime else StudioColors.PineSurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isYt) "YT" else String.format(Locale.US, "%02d", idx + 1),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                            color = if (isYt) StudioColors.InkOnLime else StudioColors.AcidLime,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${item.wordCount} WORDS · ${formatDuration(item.durationSeconds)} · ${item.method.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.AcidLime,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.plainText.take(90).replace("\n", " "),
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onDeleteTranscript(item.id) }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = StudioColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}
