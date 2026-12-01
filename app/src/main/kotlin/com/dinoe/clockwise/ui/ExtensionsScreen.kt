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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinoe.clockwise.R
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseCard
import com.dinoe.clockwise.ui.design.ClockwiseScreenHeader

/** The side margin every block on this screen keeps. */
private val ExtensionsGutter = 20.dp

/**
 * The optional capabilities of the app. None of them is connected yet, so the page only records
 * what the reader picks; the note under the card says exactly that instead of pretending.
 */
@Composable
fun ExtensionsScreen(
    onBack: () -> Unit,
    viewModel: ExtensionsViewModel = viewModel(),
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.paper,
        // The header owns the status bar inset; the content scrolls under it on paper.
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = {
            ClockwiseScreenHeader(
                title = stringResource(R.string.extensions_title),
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
            ClockwiseCard(modifier = Modifier.padding(horizontal = ExtensionsGutter, vertical = 8.dp)) {
                Extension.entries.forEachIndexed { index, extension ->
                    if (index > 0) SettingsDivider()
                    ExtensionToggleRow(
                        title = stringResource(extension.titleRes),
                        summary = stringResource(extension.summaryRes),
                        checked = extension in enabled,
                        onCheckedChange = { viewModel.setEnabled(extension, it) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.extensions_not_ready_note),
                style = type.bodySmall,
                color = colors.inkMuted,
                modifier = Modifier.padding(
                    start = ExtensionsGutter,
                    end = ExtensionsGutter,
                    top = 8.dp,
                ),
            )
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun BackAction(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.extensions_back),
            tint = Clockwise.colors.ink,
        )
    }
}

/** One extension: what it will do, and the switch that records whether the reader wants it. */
@Composable
private fun ExtensionToggleRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = type.body,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = summary, style = type.bodySmall, color = colors.inkMuted)
        }
        Spacer(modifier = Modifier.width(12.dp))
        ClockwiseSwitch(checked = checked, onCheckedChange = null)
    }
}

private val Extension.titleRes: Int
    get() = when (this) {
        Extension.CLOUD_SYNC -> R.string.extension_cloud_sync_title
        Extension.DEVICE_SUPPORT -> R.string.extension_device_support_title
    }

private val Extension.summaryRes: Int
    get() = when (this) {
        Extension.CLOUD_SYNC -> R.string.extension_cloud_sync_summary
        Extension.DEVICE_SUPPORT -> R.string.extension_device_support_summary
    }
