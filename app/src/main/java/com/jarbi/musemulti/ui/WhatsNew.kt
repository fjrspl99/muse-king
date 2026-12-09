package com.jarbi.musemulti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarbi.musemulti.BuildConfig
import com.jarbi.musemulti.R
import com.jarbi.musemulti.theme.LocalMusePalette

/**
 * "What's New" (0.1.6): the changelog for the CURRENT version only.
 *
 * There is deliberately NO version history here (user 4 Des 11:25 WIB:
 * hemat tempat). The list lives in a single string-array
 * (R.array.whats_new_items, one per locale) and the version comes from
 * BuildConfig.VERSION_NAME. On the next update, REPLACE the array's
 * contents with the new version's changes — do not add another entry.
 */
@Composable
fun WhatsNewCard() {
    val palette = LocalMusePalette.current
    var showDialog by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .clickable { showDialog = true }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.whats_new_title),
                fontWeight = FontWeight.Bold,
                color = palette.text,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .border(1.dp, palette.outline, RoundedCornerShape(50))
                    .background(palette.card, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_version,
                        BuildConfig.VERSION_NAME,
                    ),
                    fontSize = 12.sp,
                    color = palette.text,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.whats_new_hint),
            fontSize = 12.sp,
            color = palette.muted,
        )
    }
    if (showDialog) {
        WhatsNewDialog(onDismiss = { showDialog = false })
    }
}

@Composable
private fun WhatsNewDialog(onDismiss: () -> Unit) {
    val palette = LocalMusePalette.current
    val items = LocalContext.current.resources
        .getStringArray(R.array.whats_new_items)
    AlertDialog(
        onDismissRequest = onDismiss,
        // Theme-aware colours (0.1.6): card surface + text from the
        // palette, so the dialog follows light/dark.
        containerColor = palette.card,
        titleContentColor = palette.text,
        textContentColor = palette.text,
        title = {
            Text(
                text = stringResource(R.string.whats_new_title),
                fontWeight = FontWeight.Bold,
                color = palette.text,
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(
                        R.string.settings_version,
                        BuildConfig.VERSION_NAME,
                    ),
                    fontSize = 13.sp,
                    color = palette.muted,
                )
                Spacer(modifier = Modifier.height(10.dp))
                items.forEach { item ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                    ) {
                        Text(
                            text = "•  ",
                            fontSize = 14.sp,
                            color = palette.text,
                        )
                        Text(
                            text = item,
                            fontSize = 14.sp,
                            color = palette.text,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.diag_close))
            }
        },
    )
}
