package dev.local.keyscroll

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.local.keyscroll.data.KeyScrollStateProvider
import dev.local.keyscroll.data.RemoteAppState
import dev.local.keyscroll.model.ScrollPreset
import dev.local.keyscroll.model.TriggerSource
import dev.local.keyscroll.ui.theme.KeyScrollTheme

/**
 * Lightweight translucent pop-up opened when the user long-presses the KeyScroll Quick Settings
 * tile. Lets the user pick a scroll style, toggle scrolling ON/OFF, or toggle Phone Volume Buttons
 * right over their current app without launching the full [MainActivity].
 */
class QuickStylePickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, android.R.anim.fade_out)
        }

        val initialState = KeyScrollStateProvider.call(
            this,
            KeyScrollStateProvider.METHOD_GET_STATE
        ) ?: RemoteAppState()

        setContent {
            KeyScrollTheme {
                var appState by remember { mutableStateOf(initialState) }

                QuickStylePickerPopup(
                    appState = appState,
                    onSelectPreset = { preset ->
                        KeyScrollStateProvider.call(
                            this,
                            KeyScrollStateProvider.METHOD_APPLY_PRESET,
                            arg = preset.name
                        )
                        finish()
                    },
                    onToggleScrolling = {
                        KeyScrollStateProvider.call(
                            this,
                            KeyScrollStateProvider.METHOD_TOGGLE_SCROLLING
                        )?.let { updated ->
                            appState = updated
                        }
                    },
                    onTogglePhoneVolume = { enabled ->
                        val extras = Bundle().apply {
                            putBoolean(KeyScrollStateProvider.EXTRA_BOOL_VALUE, enabled)
                        }
                        KeyScrollStateProvider.call(
                            this,
                            KeyScrollStateProvider.METHOD_SET_PHONE_VOLUME,
                            extras = extras
                        )?.let { updated ->
                            appState = updated
                        }
                    },
                    onOpenApp = {
                        runCatching {
                            val intent = Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            startActivity(intent)
                        }
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }
}

private val QuickPickerPresets = listOf(
    ScrollPreset.REELS_SWIPE,
    ScrollPreset.READING_SCROLL,
    ScrollPreset.BOOK_PAGES
)

@Composable
private fun QuickStylePickerPopup(
    appState: RemoteAppState,
    onSelectPreset: (ScrollPreset) -> Unit,
    onToggleScrolling: () -> Unit,
    onTogglePhoneVolume: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val config = appState.config
    val isServiceReady = appState.isServiceBound || appState.isServiceConnected
    val phoneVolumeEnabled = config.triggerSource == TriggerSource.ALL_DEVICES
    val statusText = when {
        !isServiceReady -> "Accessibility service off"
        config.isScrollingEnabled -> "Scrolling active"
        else -> "Paused (volume normal)"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Scroll Style",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isServiceReady) {
                        Switch(
                            checked = config.isScrollingEnabled,
                            onCheckedChange = { onToggleScrolling() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickPickerPresets.forEach { preset ->
                        QuickPresetRow(
                            preset = preset,
                            selected = config.preset == preset,
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "Phone Volume Buttons",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (phoneVolumeEnabled) {
                                "Volume keys also scroll"
                            } else {
                                "Bluetooth remote only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = phoneVolumeEnabled,
                        onCheckedChange = onTogglePhoneVolume
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenApp) {
                        Text("Open app")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPresetRow(
    preset: ScrollPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .size(20.dp)
                )
            }
        }
    }
}
