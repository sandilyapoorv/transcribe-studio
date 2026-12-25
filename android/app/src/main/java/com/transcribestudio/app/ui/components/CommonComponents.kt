package com.transcribestudio.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.transcribestudio.app.ui.theme.StudioColors
import java.util.Locale

/**
 * Full-screen deep pine canvas with faint vertical technical grid lines,
 * echoing the background texture of the reference image.
 */
@Composable
fun StudioGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioColors.PineBlack),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = size.width / 6f
            var x = step
            while (x < size.width) {
                drawLine(
                    color = StudioColors.PineGrid,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                x += step
            }
        }
        content()
    }
}

@Composable
fun OnDeviceBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = StudioColors.PineSurfaceElevated,
        border = BorderStroke(1.dp, StudioColors.AcidLime.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(StudioColors.AcidLime)
            )
            Text(
                text = "LOCAL // ON",
                style = MaterialTheme.typography.labelSmall,
                color = StudioColors.AcidLime,
            )
        }
    }
}

@Composable
fun SectionTag(
    index: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.AcidLime)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = index,
                style = MaterialTheme.typography.labelSmall,
                color = StudioColors.InkOnLime,
            )
        }
        Text(
            text = label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelMedium,
            color = StudioColors.TextSecondary,
        )
    }
}

fun formatDuration(seconds: Double?): String {
    if (seconds == null || seconds <= 0.0) return "--:--"
    val total = seconds.toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "UNKNOWN SIZE"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", kb)
    }
}

@Composable
fun Modifier.pineCardBorder(active: Boolean = false): Modifier {
    return this.border(
        width = if (active) 1.5.dp else 1.dp,
        color = if (active) StudioColors.AcidLime else StudioColors.PineBorder,
        shape = RoundedCornerShape(10.dp),
    )
}
