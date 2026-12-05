package io.github.haruo2177.darken.ui.main

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.haruo2177.darken.R
import io.github.haruo2177.darken.ui.theme.DarkenTheme

@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val openAccessibilitySettings = {
        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    MainScreenContent(
        uiState = uiState,
        onToggle = viewModel::onToggle,
        onBrightnessChange = viewModel::onBrightnessChange,
        onOpenSettingsFromGuide = {
            viewModel.onGuideSettingsOpened()
            openAccessibilitySettings()
        },
        onDismissGuide = viewModel::onGuideDismissed,
    )
}

@Composable
fun MainScreenContent(
    uiState: MainUiState,
    onToggle: (Boolean) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onOpenSettingsFromGuide: () -> Unit,
    onDismissGuide: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium
            )

            // 保存した値を読み込むまでは、スイッチとスライダーを出さない
            if (!uiState.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.dim_switch_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.dim_switch_description),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        // オンにしてから暗くなるまでの間。出し入れでほかの部品が動かないよう、
                        // 場所は常に取っておき、出さないときは見えなくする（読み上げもしない）
                        Text(
                            text = stringResource(R.string.dim_connecting),
                            modifier = if (uiState.connecting) {
                                Modifier
                            } else {
                                Modifier
                                    .alpha(0f)
                                    .clearAndSetSemantics {}
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = uiState.dimEnabled,
                        onCheckedChange = onToggle
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.brightness_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.brightness_value, uiState.brightnessPercent),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    // 左ほど暗い（端末の明るさバーと同じ向き）
                    // 端は押しづらく、戻るジェスチャーともぶつかるので、外側の余白に足して画面端から 52dp 離す
                    // つまみは暗さの刻み（5%）ごとに止まる
                    Slider(
                        value = uiState.brightness,
                        onValueChange = onBrightnessChange,
                        modifier = Modifier.padding(horizontal = 28.dp),
                        valueRange = MainUiState.MIN_BRIGHTNESS..MainUiState.MAX_BRIGHTNESS,
                        steps = MainUiState.BRIGHTNESS_SLIDER_STEPS
                    )
                }
            }

            Text(
                text = stringResource(
                    if (uiState.canTurnOnAutomatically) {
                        R.string.setup_status_ready
                    } else {
                        R.string.setup_status_not_ready
                    }
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    if (uiState.showPermissionGuide) {
        AlertDialog(
            onDismissRequest = onDismissGuide,
            title = {
                Text(
                    text = stringResource(
                        if (uiState.permissionGuideForOff) {
                            R.string.permission_guide_off_title
                        } else {
                            R.string.permission_guide_title
                        }
                    )
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (uiState.permissionGuideForOff) {
                            R.string.permission_guide_off_message
                        } else {
                            R.string.permission_guide_message
                        }
                    )
                )
            },
            // 設定から戻ったときに閉じるので、ここでは閉じない
            confirmButton = {
                TextButton(onClick = onOpenSettingsFromGuide) {
                    Text(text = stringResource(R.string.permission_guide_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissGuide) {
                    Text(text = stringResource(R.string.permission_guide_cancel))
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenStoppedPreview() {
    DarkenTheme {
        MainScreenContent(
            uiState = MainUiState(isLoading = false),
            onToggle = {},
            onBrightnessChange = {},
            onOpenSettingsFromGuide = {},
            onDismissGuide = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenEnabledPreview() {
    DarkenTheme {
        MainScreenContent(
            uiState = MainUiState(
                isLoading = false,
                dimEnabled = true,
                brightness = 0.3f,
                canTurnOnAutomatically = true,
            ),
            onToggle = {},
            onBrightnessChange = {},
            onOpenSettingsFromGuide = {},
            onDismissGuide = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenGuidePreview() {
    DarkenTheme {
        MainScreenContent(
            uiState = MainUiState(isLoading = false, showPermissionGuide = true),
            onToggle = {},
            onBrightnessChange = {},
            onOpenSettingsFromGuide = {},
            onDismissGuide = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenConnectingPreview() {
    DarkenTheme {
        MainScreenContent(
            uiState = MainUiState(isLoading = false, dimEnabled = true, connecting = true),
            onToggle = {},
            onBrightnessChange = {},
            onOpenSettingsFromGuide = {},
            onDismissGuide = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenOffGuidePreview() {
    DarkenTheme {
        MainScreenContent(
            uiState = MainUiState(
                isLoading = false,
                dimEnabled = true,
                connecting = true,
                showPermissionGuide = true,
                permissionGuideForOff = true,
            ),
            onToggle = {},
            onBrightnessChange = {},
            onOpenSettingsFromGuide = {},
            onDismissGuide = {},
        )
    }
}
