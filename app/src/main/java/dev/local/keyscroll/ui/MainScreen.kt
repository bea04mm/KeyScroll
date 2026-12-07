package dev.local.keyscroll.ui

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.local.keyscroll.R
import dev.local.keyscroll.domain.KeyEventMapper
import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollPreset
import dev.local.keyscroll.model.TriggerSource
import dev.local.keyscroll.ui.theme.KeyScrollTheme
import kotlin.math.roundToInt

/** UI state snapshot rendered by [MainScreenContent]. */
data class KeyScrollUiState(
    val isServiceActive: Boolean,
    val isEnabledInSettings: Boolean = isServiceActive,
    val isQuickTileAdded: Boolean = false,
    val isBatteryUnrestricted: Boolean = true,
    val isTouchExplorationActive: Boolean = false,
    val isXiaomiDevice: Boolean = isRunningOnXiaomi(),
    val config: ScrollConfig,
    val learningTarget: LearningTarget = LearningTarget.NONE,
    val customDownKeyLabel: String = "Default",
    val customUpKeyLabel: String = "Default"
)

/** User interaction callbacks hoisted out of [MainScreenContent] for clean previews and testing. */
data class KeyScrollActions(
    val onToggleScrolling: () -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onOpenAppInfoSettings: () -> Unit = {},
    val onOpenBatterySettings: () -> Unit = {},
    val onOpenXiaomiAutostart: () -> Unit = {},
    val onPinQuickSettingsTile: () -> Unit = {},
    val onSelectPreset: (ScrollPreset) -> Unit = {},
    val onDistanceChange: (Int) -> Unit = {},
    val onDurationChange: (Int) -> Unit = {},
    val onInvertButtonsChange: (Boolean) -> Unit = {},
    val onHoldToRepeatChange: (Boolean) -> Unit = {},
    val onPhoneVolumeButtonsChange: (Boolean) -> Unit = {},
    val onInterceptExternalTouchChange: (Boolean) -> Unit = {},
    val onStartLearning: (LearningTarget) -> Unit = {},
    val onCancelLearning: () -> Unit = {},
    val onClearCustomDown: () -> Unit = {},
    val onClearCustomUp: () -> Unit = {}
)

/** Stateful Compose screen collecting cross-process state from [MainViewModel]. */
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenXiaomiAutostart: () -> Unit,
    onPinQuickSettingsTile: () -> Unit
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val serviceConnected by viewModel.isServiceConnected.collectAsStateWithLifecycle()
    val serviceBound by viewModel.isServiceBound.collectAsStateWithLifecycle()
    val settingsEnabled by viewModel.isAccessibilityEnabledInSettings.collectAsStateWithLifecycle()
    val learningTarget by viewModel.learningTarget.collectAsStateWithLifecycle()
    val isQuickTileAdded by viewModel.isQuickTileAdded.collectAsStateWithLifecycle()
    val isBatteryUnrestricted by viewModel.isBatteryUnrestricted.collectAsStateWithLifecycle()
    val isTouchExplorationActive by viewModel.isTouchExplorationActive.collectAsStateWithLifecycle()

    val uiState = KeyScrollUiState(
        isServiceActive = serviceConnected || serviceBound,
        isEnabledInSettings = settingsEnabled,
        isQuickTileAdded = isQuickTileAdded,
        isBatteryUnrestricted = isBatteryUnrestricted,
        isTouchExplorationActive = isTouchExplorationActive,
        config = config,
        learningTarget = learningTarget,
        customDownKeyLabel = if (config.customDownKeyCode == AndroidKeyCodes.NO_KEY) {
            "Default"
        } else {
            KeyEventMapper.friendlyKeyName(config.customDownKeyCode)
        },
        customUpKeyLabel = if (config.customUpKeyCode == AndroidKeyCodes.NO_KEY) {
            "Default"
        } else {
            KeyEventMapper.friendlyKeyName(config.customUpKeyCode)
        }
    )

    val actions = remember(viewModel) {
        KeyScrollActions(
            onToggleScrolling = viewModel::toggleScrollingEnabled,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenAppInfoSettings = onOpenAppInfoSettings,
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenXiaomiAutostart = onOpenXiaomiAutostart,
            onPinQuickSettingsTile = onPinQuickSettingsTile,
            onSelectPreset = viewModel::selectPreset,
            onDistanceChange = viewModel::setDistancePercent,
            onDurationChange = viewModel::setDurationMs,
            onInvertButtonsChange = viewModel::setInvertButtons,
            onHoldToRepeatChange = viewModel::setHoldToRepeat,
            onPhoneVolumeButtonsChange = viewModel::setPhoneVolumeButtonsEnabled,
            onInterceptExternalTouchChange = viewModel::setInterceptExternalTouch,
            onStartLearning = viewModel::startLearning,
            onCancelLearning = viewModel::cancelLearning,
            onClearCustomDown = viewModel::clearCustomDownKey,
            onClearCustomUp = viewModel::clearCustomUpKey
        )
    }

    MainScreenContent(state = uiState, actions = actions)
}

/** Stateless screen layout used by both [MainScreen] and Jetpack Compose previews. */
@Composable
fun MainScreenContent(
    state: KeyScrollUiState,
    actions: KeyScrollActions,
    initialShowCustomize: Boolean = false
) {
    var showCustomize by remember { mutableStateOf(initialShowCustomize) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HeaderSection()

            MasterControlCard(
                isServiceActive = state.isServiceActive,
                isEnabledInSettings = state.isEnabledInSettings,
                isQuickTileAdded = state.isQuickTileAdded,
                isBatteryUnrestricted = state.isBatteryUnrestricted,
                isXiaomiDevice = state.isXiaomiDevice,
                config = state.config,
                onToggleScrolling = actions.onToggleScrolling,
                onOpenAccessibilitySettings = actions.onOpenAccessibilitySettings,
                onOpenAppInfoSettings = actions.onOpenAppInfoSettings,
                onOpenBatterySettings = actions.onOpenBatterySettings,
                onOpenXiaomiAutostart = actions.onOpenXiaomiAutostart,
                onPinQuickSettingsTile = actions.onPinQuickSettingsTile
            )

            ScrollStyleCard(
                config = state.config,
                showCustomize = showCustomize,
                onToggleCustomize = { showCustomize = !showCustomize },
                onSelectPreset = actions.onSelectPreset,
                onDistanceChange = actions.onDistanceChange,
                onDurationChange = actions.onDurationChange,
                onInvertButtonsChange = actions.onInvertButtonsChange,
                onHoldToRepeatChange = actions.onHoldToRepeatChange
            )

            ButtonsAndBluetoothCard(
                config = state.config,
                isServiceActive = state.isServiceActive,
                isTouchExplorationActive = state.isTouchExplorationActive,
                learningTarget = state.learningTarget,
                customDownKeyLabel = state.customDownKeyLabel,
                customUpKeyLabel = state.customUpKeyLabel,
                onPhoneVolumeButtonsChange = actions.onPhoneVolumeButtonsChange,
                onInterceptExternalTouchChange = actions.onInterceptExternalTouchChange,
                onOpenAccessibilitySettings = actions.onOpenAccessibilitySettings,
                onStartLearning = actions.onStartLearning,
                onCancelLearning = actions.onCancelLearning,
                onClearCustomDown = actions.onClearCustomDown,
                onClearCustomUp = actions.onClearCustomUp
            )

            PrivacyFooter()

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun HeaderSection() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.primary
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tile_scroll),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Text(
            text = "KeyScroll",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun MasterControlCard(
    isServiceActive: Boolean,
    isEnabledInSettings: Boolean,
    isQuickTileAdded: Boolean,
    isBatteryUnrestricted: Boolean,
    isXiaomiDevice: Boolean,
    config: ScrollConfig,
    onToggleScrolling: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenXiaomiAutostart: () -> Unit,
    onPinQuickSettingsTile: () -> Unit
) {
    val isDisconnected = isEnabledInSettings && !isServiceActive
    val targetContainerColor = when {
        !isServiceActive -> MaterialTheme.colorScheme.errorContainer
        config.isScrollingEnabled -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentTint = when {
        !isServiceActive -> MaterialTheme.colorScheme.onErrorContainer
        config.isScrollingEnabled -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconTint = when {
        !isServiceActive -> MaterialTheme.colorScheme.error
        config.isScrollingEnabled -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        label = "masterCardColor"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentTint
        ),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val statusIcon = when {
                    !isServiceActive -> Icons.Rounded.Warning
                    config.isScrollingEnabled -> Icons.Rounded.PlayCircle
                    else -> Icons.Rounded.PauseCircle
                }
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = iconTint
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isDisconnected -> "Service Stopped"
                            !isServiceActive -> "One-Time Setup Needed"
                            config.isScrollingEnabled -> "Scrolling is ON"
                            else -> "Paused (Volume Normal)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isDisconnected -> "Toggle KeyScroll OFF then ON in Accessibility, and set Battery to Unrestricted."
                            !isServiceActive -> "Enable KeyScroll in Accessibility Settings to get started."
                            config.isScrollingEnabled -> "Mode: ${config.preset.displayName}"
                            else -> "Tap the switch or Quick Settings tile to resume."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentTint.copy(alpha = 0.85f)
                    )
                }

                if (isServiceActive) {
                    Switch(
                        checked = config.isScrollingEnabled,
                        onCheckedChange = { onToggleScrolling() }
                    )
                }
            }

            if (!isServiceActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (isDisconnected) {
                                "1. Tap Open Accessibility -> toggle KeyScroll OFF then ON."
                            } else {
                                "1. Tap Open Accessibility -> Downloaded apps -> KeyScroll -> Enable."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "2. Tap App Info -> Battery -> Unrestricted / No restrictions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isXiaomiDevice) {
                            Text(
                                text = "3. Tap Autostart -> enable Background autostart so Recent Apps cleanup keeps KeyScroll alive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val restrictedStep = if (isXiaomiDevice) 4 else 3
                        Text(
                            text = "$restrictedStep. On Android 13+, if blocked as Restricted, tap App Info -> ⋮ -> Allow restricted settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Accessibility")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenAppInfoSettings,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text("App Info")
                        }
                        if (isXiaomiDevice) {
                            OutlinedButton(
                                onClick = onOpenXiaomiAutostart,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Text("Autostart")
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onToggleScrolling,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (config.isScrollingEnabled) "Pause Scrolling" else "Turn Scrolling ON")
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isQuickTileAdded) {
                        OutlinedButton(
                            onClick = onPinQuickSettingsTile,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                            )
                        ) {
                            Text("Add Tile")
                        }
                    }
                }

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !isQuickTileAdded) {
                    Text(
                        text = "Tip: Swipe down from the top and add the \"KeyScroll\" Quick Settings tile for 1-tap On/Off anywhere.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!isBatteryUnrestricted) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Battery is restricted—set KeyScroll to No restrictions so cleanup doesn't stop it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenBatterySettings) {
                                Text("Fix")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollStyleCard(
    config: ScrollConfig,
    showCustomize: Boolean,
    onToggleCustomize: () -> Unit,
    onSelectPreset: (ScrollPreset) -> Unit,
    onDistanceChange: (Int) -> Unit,
    onDurationChange: (Int) -> Unit,
    onInvertButtonsChange: (Boolean) -> Unit,
    onHoldToRepeatChange: (Boolean) -> Unit
) {
    SectionCard(
        title = "Scroll Style",
        icon = Icons.Rounded.SwipeVertical
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(ScrollPreset.REELS_SWIPE, ScrollPreset.READING_SCROLL).forEach { preset ->
                val selected = config.preset == preset
                Surface(
                    onClick = { onSelectPreset(preset) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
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
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onToggleCustomize) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (showCustomize) "Hide fine-tuning" else "Adjust speed & options")
            }
        }

        AnimatedVisibility(visible = showCustomize) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledSlider(
                    label = "Scroll Distance",
                    valueLabel = "${config.distancePercent}%",
                    value = config.distancePercent.toFloat(),
                    valueRange = 15f..74f,
                    onValueChange = { onDistanceChange(it.roundToInt()) }
                )
                LabeledSlider(
                    label = "Swipe Speed (lower = faster)",
                    valueLabel = "${config.durationMs} ms",
                    value = config.durationMs.toFloat(),
                    valueRange = 120f..850f,
                    onValueChange = { onDurationChange(it.roundToInt()) }
                )
                SwitchRow(
                    title = "Swap Up & Down",
                    subtitle = "Reverse which button goes up or down",
                    checked = config.invertButtons,
                    onCheckedChange = onInvertButtonsChange
                )
                SwitchRow(
                    title = "Hold to Keep Scrolling",
                    subtitle = "Keep scrolling while holding a button",
                    checked = config.holdToRepeat,
                    onCheckedChange = onHoldToRepeatChange
                )
            }
        }
    }
}

@Composable
private fun ButtonsAndBluetoothCard(
    config: ScrollConfig,
    isServiceActive: Boolean,
    isTouchExplorationActive: Boolean,
    learningTarget: LearningTarget,
    customDownKeyLabel: String,
    customUpKeyLabel: String,
    onPhoneVolumeButtonsChange: (Boolean) -> Unit,
    onInterceptExternalTouchChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onStartLearning: (LearningTarget) -> Unit,
    onCancelLearning: () -> Unit,
    onClearCustomDown: () -> Unit,
    onClearCustomUp: () -> Unit
) {
    val phoneButtonsActive = config.triggerSource != TriggerSource.EXTERNAL_ONLY

    SectionCard(
        title = "Buttons & Bluetooth",
        icon = Icons.Rounded.Bluetooth
    ) {
        SwitchRow(
            title = "Phone Volume Buttons",
            subtitle = "Turn off if you only want your Bluetooth remote to scroll",
            checked = phoneButtonsActive,
            onCheckedChange = onPhoneVolumeButtonsChange
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SwitchRow(
                title = "Touch-Swipe Bluetooth Ring",
                subtitle = "Intercepts 1-tap swipes from rings like ATG-SJL at Reading & Reels speeds while keeping clicks intact",
                checked = config.interceptExternalTouch,
                onCheckedChange = onInterceptExternalTouchChange
            )

            if (isServiceActive &&
                config.isScrollingEnabled &&
                config.interceptExternalTouch &&
                !isTouchExplorationActive
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Toggle KeyScroll OFF then ON once in Accessibility Settings so Android grants touch-ring permission.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenAccessibilitySettings) {
                            Text("Fix")
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Text(
            text = "Bluetooth Remote",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = if (config.interceptExternalTouch) {
                "Optional: tap Set on Scroll Up Button and hold (~1s) the ring so a full hold scrolls Up."
            } else {
                "Bluetooth clickers and shutters work automatically once paired. Want to assign a specific button?"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (learningTarget != LearningTarget.NONE) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (learningTarget == LearningTarget.SCROLL_DOWN) {
                                "Press your Scroll Down button..."
                            } else {
                                "Press your Scroll Up button..."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Waiting for Bluetooth remote or ring button press",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    TextButton(onClick = onCancelLearning) {
                        Text("Cancel")
                    }
                }
            }
        }

        if (!config.interceptExternalTouch || config.customDownKeyCode != AndroidKeyCodes.NO_KEY) {
            CustomKeyRow(
                label = "Scroll Down Button",
                icon = Icons.Rounded.KeyboardArrowDown,
                keyCode = config.customDownKeyCode,
                keyLabel = customDownKeyLabel,
                isLearning = learningTarget == LearningTarget.SCROLL_DOWN,
                onLearn = { onStartLearning(LearningTarget.SCROLL_DOWN) },
                onClear = onClearCustomDown
            )
        }

        CustomKeyRow(
            label = "Scroll Up Button",
            icon = Icons.Rounded.KeyboardArrowUp,
            keyCode = config.customUpKeyCode,
            keyLabel = customUpKeyLabel,
            isLearning = learningTarget == LearningTarget.SCROLL_UP,
            onLearn = { onStartLearning(LearningTarget.SCROLL_UP) },
            onClear = onClearCustomUp
        )
    }
}

@Composable
private fun CustomKeyRow(
    label: String,
    icon: ImageVector,
    keyCode: Int,
    keyLabel: String,
    isLearning: Boolean,
    onLearn: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = keyLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (keyCode != AndroidKeyCodes.NO_KEY) {
                IconButton(onClick = onClear) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Reset button"
                    )
                }
            }
            OutlinedButton(
                onClick = onLearn,
                enabled = !isLearning,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (isLearning) "Listening..." else "Set")
            }
        }
    }
}

@Composable
private fun PrivacyFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "100% offline • No internet access • Cannot read screen content",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

/** Checks both manufacturer and brand to cover Xiaomi, Redmi, and POCO devices running MIUI/HyperOS. */
private fun isRunningOnXiaomi(): Boolean {
    val maker = (Build.MANUFACTURER ?: "").lowercase()
    val brand = (Build.BRAND ?: "").lowercase()
    return maker.contains("xiaomi") ||
        brand.contains("xiaomi") ||
        brand.contains("redmi") ||
        brand.contains("poco")
}

@Preview(showBackground = true, name = "Lavender Active")
@Composable
private fun KeyScrollActivePreview() {
    KeyScrollTheme {
        MainScreenContent(
            state = KeyScrollUiState(
                isServiceActive = true,
                isQuickTileAdded = true,
                config = ScrollConfig(
                    isScrollingEnabled = true,
                    preset = ScrollPreset.REELS_SWIPE
                ),
                customDownKeyLabel = "Page down"
            ),
            actions = KeyScrollActions(),
            initialShowCustomize = true
        )
    }
}

@Preview(showBackground = true, name = "Setup Needed")
@Composable
private fun KeyScrollSetupPreview() {
    KeyScrollTheme {
        MainScreenContent(
            state = KeyScrollUiState(
                isServiceActive = false,
                config = ScrollConfig()
            ),
            actions = KeyScrollActions()
        )
    }
}

@Preview(
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    name = "Violet Dark"
)
@Composable
private fun KeyScrollPausedDarkPreview() {
    KeyScrollTheme(darkTheme = true) {
        MainScreenContent(
            state = KeyScrollUiState(
                isServiceActive = true,
                isQuickTileAdded = true,
                config = ScrollConfig(
                    isScrollingEnabled = false,
                    preset = ScrollPreset.READING_SCROLL
                ),
                learningTarget = LearningTarget.SCROLL_DOWN
            ),
            actions = KeyScrollActions()
        )
    }
}
