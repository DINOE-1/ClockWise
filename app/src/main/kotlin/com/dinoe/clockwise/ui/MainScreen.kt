package com.dinoe.clockwise.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinoe.clockwise.R
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.update.UpdateViewModel

/** The five tabs, in bar order. */
internal enum class MainTab(val order: Int) {
    CALENDAR(0),
    ALARM(1),
    AI(2),
    TAGS(3),
    SETTINGS(4),
}

private const val TAB_TRANSITION_MILLIS = 220
private const val TAB_FADE_OUT_MILLIS = 120

/** The tab bar's own exit: quick enough to be out of the way before the keyboard settles. */
private const val TAB_BAR_TRANSITION_MILLIS = 160

/**
 * What a tab label is given back on each side before the policy calls it clipped. The bar gives a
 * label the width of its own cell, so this only covers the gap between the cell the policy is told
 * about (the window's width share) and the one the bar really lays out (minus side system insets).
 */
private const val TAB_LABEL_SIDE_PADDING_DP = 2f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    openEventId: Long? = null,
    onOpenEventConsumed: () -> Unit = {},
    updateViewModel: UpdateViewModel = viewModel(),
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.CALENDAR) }
    var pendingEditEventId by remember { mutableStateOf<Long?>(null) }
    var openAiSettingsRequest by remember { mutableStateOf(false) }

    // The shell is the first thing a started app shows, so this is where the one automatic check of
    // the process lives. Debug builds and auto-check-off installs skip it inside the view model.
    LaunchedEffect(Unit) { updateViewModel.checkOnStartup() }

    LaunchedEffect(openEventId) {
        val id = openEventId ?: return@LaunchedEffect
        pendingEditEventId = id
        selectedTab = MainTab.CALENDAR
        onOpenEventConsumed()
    }

    val bannerVersion by updateViewModel.bannerVersion.collectAsStateWithLifecycle()
    var openUpdateRequest by rememberSaveable { mutableStateOf(false) }

    // The keyboard has one owner: with the IME up the bar leaves the screen and stops reserving its
    // height, and the screen that types (the AI composer) consumes the inset itself.
    val keyboardLayout = decideKeyboardLayout(imeVisible = WindowInsets.isImeVisible)

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = keyboardLayout.tabBarVisible,
                enter = slideInVertically(
                    animationSpec = tween(TAB_BAR_TRANSITION_MILLIS),
                    initialOffsetY = { height -> height },
                ) + fadeIn(tween(TAB_BAR_TRANSITION_MILLIS)),
                exit = slideOutVertically(
                    animationSpec = tween(TAB_BAR_TRANSITION_MILLIS),
                    targetOffsetY = { height -> height },
                ) + fadeOut(tween(TAB_BAR_TRANSITION_MILLIS)),
            ) {
                TabBar(selected = selectedTab, onSelect = { selectedTab = it })
            }
        },
        // Each tab screen owns its own window insets; only the bar is added here.
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        containerColor = Clockwise.colors.paper,
    ) { innerPadding ->
        // The page never runs under a side system bar. A 3-button navigation bar in landscape is a
        // 48 dp strip on the right edge, and the create button — placed by a screen Scaffold that
        // knows nothing about it — used to sit half under that strip, out of thumb reach. The tab
        // bar below handles its own insets, so only the page is inset here.
        val contentModifier = Modifier
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
            .then(
                if (keyboardLayout.shellPadsForTabBar) {
                    Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                } else {
                    Modifier
                },
            )
        Box(modifier = contentModifier) {
            Column(modifier = Modifier.fillMaxSize()) {
                UpdateBanner(
                    version = bannerVersion,
                    onOpen = {
                        updateViewModel.markBannerSeen()
                        openUpdateRequest = true
                        selectedTab = MainTab.SETTINGS
                    },
                    onDismiss = updateViewModel::markBannerSeen,
                )
                // While the banner is on screen it has already cleared the status bar, so the
                // page below starts at the bar's lower edge instead of padding for it twice. The
                // flag follows the announced version, which outlives a check, so the pages keep
                // their inset while a check runs rather than re-measuring around it.
                val bannerClaimsStatusBar = bannerVersion != null
                val screensModifier = if (bannerClaimsStatusBar) {
                    Modifier
                        .weight(1f)
                        .consumeWindowInsets(WindowInsets.statusBars)
                } else {
                    Modifier.weight(1f)
                }
                Box(modifier = screensModifier) {
                    AnimatedContent(
                        targetState = selectedTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        transitionSpec = {
                            // Material's tab change: the incoming page grows in while the outgoing
                            // one fades, so the bar stays put and only the page changes.
                            val enter = fadeIn(tween(TAB_TRANSITION_MILLIS)) +
                                scaleIn(
                                    animationSpec = tween(
                                        durationMillis = TAB_TRANSITION_MILLIS,
                                        easing = FastOutSlowInEasing,
                                    ),
                                    initialScale = 0.96f,
                                )
                            val exit = fadeOut(tween(TAB_FADE_OUT_MILLIS))
                            enter togetherWith exit
                        },
                        label = "mainTabTransition",
                    ) { tab ->
                        when (tab) {
                            MainTab.ALARM -> AlarmScreen(
                                onOpenEvent = { eventId ->
                                    pendingEditEventId = eventId
                                    selectedTab = MainTab.CALENDAR
                                },
                            )

                            MainTab.AI -> AiScreen(
                                onOpenSettings = {
                                    openAiSettingsRequest = true
                                    selectedTab = MainTab.SETTINGS
                                },
                            )

                            MainTab.TAGS -> TagsScreen()
                            MainTab.SETTINGS -> SettingsScreen(
                                openAiSettingsRequest = openAiSettingsRequest,
                                onOpenAiSettingsRequestHandled = {
                                    openAiSettingsRequest = false
                                },
                                openUpdateRequest = openUpdateRequest,
                                onOpenUpdateRequestHandled = { openUpdateRequest = false },
                            )
                            MainTab.CALENDAR -> CalendarScreen(
                                pendingEventId = pendingEditEventId,
                                onPendingEventConsumed = { pendingEditEventId = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A compact strip at the top of the shell announcing a release the reader has not seen yet. It takes
 * no height while no update is available, so the page below it is unaffected on a normal start.
 *
 * The strip is the way to the page: the whole row is the target, and only the dismissal is a second
 * control of its own.
 */
@Composable
private fun UpdateBanner(
    version: String?,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (version == null) return
    val colors = Clockwise.colors
    val type = Clockwise.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.wash)
            // It is the first thing the window shows, so it clears the status bar itself; the page
            // under it then starts below the bar rather than padding for it twice.
            .statusBarsPadding()
            .clickable(onClick = onOpen)
            .padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.update_banner_message, version),
            style = type.bodySmall,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDismiss) {
            Text(
                text = stringResource(R.string.update_banner_dismiss),
                style = type.label,
                color = colors.inkMuted,
            )
        }
    }
}

/**
 * The Material navigation bar: a tonal strip under the page, the current tab carried by a pill
 * behind its icon.
 */
@Composable
private fun TabBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val colors = Clockwise.colors
    // The bar draws edge to edge but lays its cells out inside the side system bars, so a label's
    // real width is the bar's own minus those insets. Measuring that here — instead of taking the
    // display's width from the configuration — keeps a 3-button bar's 48 dp strip in landscape from
    // over-counting every cell and dropping labels that would have fit.
    val sideInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val sideInsetDp = with(density) {
            (sideInsets.getLeft(this, layoutDirection) +
                sideInsets.getRight(this, layoutDirection)).toDp()
        }
        val labelMode = rememberTabLabelMode(
            cellWidthDp = (maxWidth - sideInsetDp).value / MainTab.entries.size,
        )
        NavigationBar(
            containerColor = colors.surfaceLow,
            contentColor = colors.ink,
            tonalElevation = 0.dp,
        ) {
            MainTab.entries.forEach { tab ->
                val active = tab == selected
                NavigationBarItem(
                    selected = active,
                    onClick = { onSelect(tab) },
                    icon = { TabIcon(tab = tab, active = active) },
                    label = if (labelMode == TabLabelMode.Labels) {
                        {
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    } else {
                        null
                    },
                    alwaysShowLabel = labelMode == TabLabelMode.Labels,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.ink,
                        selectedTextColor = colors.ink,
                        indicatorColor = colors.wash,
                        unselectedIconColor = colors.inkMuted,
                        unselectedTextColor = colors.inkMuted,
                    ),
                )
            }
        }
    }
}

/**
 * Measures the five labels that will actually render, against the width one tab cell has, and lets
 * the policy decide whether the bar keeps its words. A label that would not fit whole is dropped
 * rather than clipped: at that text scale the word names nothing, and the icon still names the tab.
 */
@Composable
private fun rememberTabLabelMode(cellWidthDp: Float): TabLabelMode {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelMedium
    val labels = MainTab.entries.map { stringResource(it.labelRes) }
    val widestLabelWidthDp = remember(labels, labelStyle, measurer, density) {
        val widestPx = labels.maxOf { label ->
            measurer.measure(text = label, style = labelStyle).size.width
        }
        with(density) { widestPx.toDp().value }
    }
    return decideTabLabelMode(
        cellWidthDp = cellWidthDp,
        widestLabelWidthDp = widestLabelWidthDp,
        horizontalPaddingDp = TAB_LABEL_SIDE_PADDING_DP,
    )
}

@Composable
private fun TabIcon(tab: MainTab, active: Boolean) {
    val modifier = Modifier.size(22.dp)
    val tint = if (active) Clockwise.colors.ink else Clockwise.colors.inkMuted
    when (tab) {
        MainTab.CALENDAR -> Icon(Icons.Filled.DateRange, null, tint = tint, modifier = modifier)
        MainTab.ALARM -> Icon(Icons.Filled.Notifications, null, tint = tint, modifier = modifier)
        MainTab.AI -> Icon(
            painter = painterResource(R.drawable.ic_ai),
            contentDescription = null,
            tint = tint,
            modifier = modifier,
        )
        MainTab.TAGS -> Icon(Icons.AutoMirrored.Filled.List, null, tint = tint, modifier = modifier)
        MainTab.SETTINGS -> Icon(Icons.Filled.Settings, null, tint = tint, modifier = modifier)
    }
}

private val MainTab.labelRes: Int
    get() = when (this) {
        MainTab.CALENDAR -> R.string.tab_calendar
        MainTab.ALARM -> R.string.tab_alarm
        MainTab.AI -> R.string.tab_ai
        MainTab.TAGS -> R.string.tab_tags
        MainTab.SETTINGS -> R.string.tab_settings
    }
