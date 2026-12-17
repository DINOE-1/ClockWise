package com.dinoe.clockwise.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinoe.clockwise.R
import com.dinoe.clockwise.di.AppViewModelProvider
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseScreenHeader
import com.dinoe.clockwise.ui.design.InkButton
import com.dinoe.clockwise.ui.design.QuietButton
import com.dinoe.clockwise.update.UpdateAction
import com.dinoe.clockwise.update.UpdatePageState
import com.dinoe.clockwise.update.UpdateStatus
import com.dinoe.clockwise.update.UpdateViewModel

/** The side margin every block on this screen keeps. */
private val UpdateGutter = 20.dp

/** The last percent a download reports; above it the system installer owns the screen. */
private const val FULL_PROGRESS = 100

/**
 * The update page: which build is installed, whether a newer one is published, and the one action
 * that follows from that. Opening the page never starts a check; its button does.
 */
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    viewModel: UpdateViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val state by viewModel.pageState.collectAsStateWithLifecycle()
    val autoCheck by viewModel.autoCheck.collectAsStateWithLifecycle()
    val includeBeta by viewModel.includeBeta.collectAsStateWithLifecycle()

    // The unknown-sources setting is answered outside the app, so a waiting install continues on the
    // next resume. The first resume is the page appearing, which answers nothing.
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeCount by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeCount++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(resumeCount) {
        if (resumeCount > 1) viewModel.onResumed()
    }

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.paper,
        // The header owns the status bar inset; the content scrolls under it on paper.
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            ClockwiseScreenHeader(
                title = stringResource(R.string.update_title),
                leading = { BackAction(onBack) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSectionHeader(stringResource(R.string.update_current_version))
            SettingsCard(modifier = Modifier.padding(horizontal = UpdateGutter)) {
                Text(
                    text = viewModel.currentVersion,
                    style = type.monoMedium,
                    color = colors.ink,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            SettingsCard(modifier = Modifier.padding(horizontal = UpdateGutter, vertical = 8.dp)) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = updateStatusText(state),
                        style = type.body,
                        color = if (state.status.isFailure) colors.signal else colors.ink,
                    )
                    if (state.status == UpdateStatus.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { state.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.ink,
                            trackColor = colors.surfaceHigh,
                        )
                    }
                    when (state.action) {
                        UpdateAction.CHECK -> InkButton(
                            text = stringResource(
                                if (state.status == UpdateStatus.CHECK_FAILED) {
                                    R.string.update_retry
                                } else {
                                    R.string.update_check_button
                                },
                            ),
                            onClick = viewModel::checkNow,
                        )

                        UpdateAction.DOWNLOAD_INSTALL -> InkButton(
                            text = stringResource(
                                if (state.status == UpdateStatus.DOWNLOAD_FAILED ||
                                    state.status == UpdateStatus.VERIFY_FAILED
                                ) {
                                    R.string.update_retry
                                } else {
                                    R.string.update_download_install
                                },
                            ),
                            onClick = viewModel::downloadAndInstall,
                        )

                        UpdateAction.OPEN_RELEASE_PAGE -> QuietButton(
                            text = stringResource(R.string.update_open_release_page),
                            onClick = viewModel::openReleasePage,
                        )

                        UpdateAction.NONE -> Unit
                    }
                }
            }

            // A development build never checks, so the two choices below would decide nothing. They
            // are left out rather than shown dead.
            if (updateSettingsVisible(state)) {
                SettingsSectionHeader(stringResource(R.string.update_title))
                SettingsCard(modifier = Modifier.padding(horizontal = UpdateGutter)) {
                    ToggleRow(
                        label = stringResource(R.string.update_auto_check_label),
                        helper = stringResource(R.string.update_auto_check_helper),
                        checked = autoCheck,
                        onCheckedChange = viewModel::setAutoCheck,
                    )
                    SettingsDivider()
                    ToggleRow(
                        label = stringResource(R.string.update_beta_label),
                        helper = stringResource(R.string.update_beta_helper),
                        checked = includeBeta,
                        onCheckedChange = viewModel::setIncludeBeta,
                    )
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

/** The status line, all of it decided by [UpdatePageState]; this only picks the words. */
@Composable
fun updateStatusText(state: UpdatePageState): String = when (state.status) {
    UpdateStatus.IDLE -> stringResource(R.string.update_idle_status)
    UpdateStatus.UP_TO_DATE -> stringResource(R.string.update_up_to_date)
    UpdateStatus.AVAILABLE ->
        stringResource(R.string.update_available, state.version.orEmpty())

    UpdateStatus.CHECKING -> stringResource(R.string.update_checking)
    // The download reaches its last percent right before the system installer takes over, which is
    // when the confirmation dialog is on screen.
    UpdateStatus.DOWNLOADING -> if (state.progressPercent >= FULL_PROGRESS) {
        stringResource(R.string.update_confirm_in_system)
    } else {
        stringResource(
            R.string.update_downloading,
            state.version.orEmpty(),
            state.progressPercent,
        )
    }

    UpdateStatus.CHECK_FAILED -> stringResource(R.string.update_check_failed)
    UpdateStatus.DOWNLOAD_FAILED -> stringResource(R.string.update_download_failed)
    UpdateStatus.VERIFY_FAILED -> stringResource(R.string.update_verify_failed)
    UpdateStatus.INSTALL_FAILED -> stringResource(R.string.update_install_failed)

    UpdateStatus.DEV_BUILD -> stringResource(R.string.update_dev_build)
}

/**
 * Whether the page offers the two update settings. A development build never checks and never
 * installs a release, so both choices would be stored without ever being read.
 */
fun updateSettingsVisible(state: UpdatePageState): Boolean =
    state.status != UpdateStatus.DEV_BUILD

@Composable
private fun BackAction(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.update_back),
            tint = Clockwise.colors.ink,
        )
    }
}

/** A setting with its helper text: the label and the switch toggle together. */
@Composable
private fun ToggleRow(
    label: String,
    helper: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = label, style = type.body, color = colors.ink)
            Text(text = helper, style = type.bodySmall, color = colors.inkMuted)
        }
        Spacer(modifier = Modifier.width(12.dp))
        ClockwiseSwitch(checked = checked, onCheckedChange = null)
    }
}
