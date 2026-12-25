package com.transcribestudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.transcribestudio.app.ui.theme.StudioColors

@Composable
fun EngineInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.PineSurface,
        shape = RoundedCornerShape(14.dp),
        titleContentColor = StudioColors.AcidLime,
        textContentColor = StudioColors.TextPrimary,
        title = {
            Text(
                text = "ON-DEVICE // ENGINE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Everything runs natively inside this APK. Zero laptop, zero backend server, zero cloud AI APIs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextSecondary,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = StudioColors.PineBlack,
                    border = BorderStroke(1.dp, StudioColors.PineBorderStrong),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InfoRow("SPEECH", "whisper.cpp (C++ NDK)")
                        HorizontalDivider(color = StudioColors.PineBorder)
                        InfoRow("MODEL", "base-q5_1 (57 MB offline)")
                        HorizontalDivider(color = StudioColors.PineBorder)
                        InfoRow("DECODER", "MediaExtractor + MediaCodec")
                        HorizontalDivider(color = StudioColors.PineBorder)
                        InfoRow("YOUTUBE", "InnerTube captions + audio")
                        HorizontalDivider(color = StudioColors.PineBorder)
                        InfoRow("EXPORT", "UTF-8 .txt (SAF / Share)")
                    }
                }
                Text(
                    text = "Local audio & video work even in Airplane Mode. Internet is only used when fetching YouTube URLs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.AcidLime,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioColors.AcidLime,
                    contentColor = StudioColors.InkOnLime,
                ),
            ) {
                Text(
                    "CLOSE",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StudioColors.TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = StudioColors.AcidLime,
        )
    }
}
