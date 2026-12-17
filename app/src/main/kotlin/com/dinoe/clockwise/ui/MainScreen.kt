package com.dinoe.clockwise.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinoe.clockwise.R
import com.dinoe.clockwise.di.AppViewModelProvider
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseMotion
import com.dinoe.clockwise.ui.design.LocalPageArriving
import com.dinoe.clockwise.update.UpdateViewModel
import com.dinoe.clockwise.ui.navigation.EventEditorTarget
import com.dinoe.clockwise.ui.navigation.MainTab
import com.dinoe.clockwise.ui.navigation.NavigationState
import com.dinoe.clockwise.ui.navigation.NavigationStateSaver
import com.dinoe.clockwise.ui.navigation.SettingsPage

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
    updateViewModel: UpdateViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    var navigation by rememberSaveable(stateSaver = NavigationStateSaver) {
        mutableStateOf(NavigationState())
    }

    // The shell is the first thing a started app shows, so this is where the one automatic check of
    // the process lives. Debug builds and auto-check-off installs skip it inside the view model.
    LaunchedEffect(Unit) { updateViewModel.checkOnStartup() }

    LaunchedEffect(openEventId) {
        val id = openEventId ?: return@LaunchedEffect
        navigation = navigation.openEventEditor(id)
        onOpenEventConsumed()
    }

    // Back closes the topmost overlay before the system handles it, so a settings subpage or the
    // event editor pops instead of leaving the tab or the app.
    BackHandler(enabled = navigation.canHandleBack) {
        navigation.pop()?.let { navigation = it }
    }

    val bannerVersion by updateViewModel.bannerVersion.collectAsStateWithLifecycle()

    // The keyboard has one owner: with the IME up the bar leaves the screen and stops reserving its
    // height, and the screen that types (the AI composer) consumes the inset itself.
    val keyboardLayout = decideKeyboardLayout(imeVisible = WindowInsets.isImeVisible)

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = keyboardLayout.tabBarVisible,
                // The bar is out of the way before the keyboard settles, so the screen that types
                // has the room and a finger already on its way to a key is not blocked by it.
                enter = slideInVertically(
                    animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Short),
                    initialOffsetY = { height -> height },
                ) + fadeIn(ClockwiseMotion.tween(ClockwiseMotion.Short)),
                exit = slideOutVertically(
                    animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Short),
                    targetOffsetY = { height -> height },
                ) + fadeOut(ClockwiseMotion.tween(ClockwiseMotion.Short)),
            ) {
                TabBar(
                    selected = navigation.selectedTab,
                    onSelect = { navigation = navigation.selectTab(it) },
                )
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
                        navigation = navigation.openUpdatePage()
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
                        targetState = navigation.selectedTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        transitionSpec = {
                            // The bar order is the reader's map of left and right, so a tab that
                            // sits further right in the bar arrives from the right: the page moves
                            // the way the finger did, and the bar itself never moves.
                            ClockwiseMotion.pagePush(
                                forward = targetState.order > initialState.order,
                            )
                        },
                        label = "mainTabTransition",
                    ) { tab ->
                        // A page replacement moves, it does not fade, so the incoming page has to be
                        // opaque enough to cover the one it replaces as it slides in. Settings paints
                        // no background of its own and the tags page's outer box does not either, so
                        // the paper under every page is set here, once, where the pages swap.
                        //
                        // The page is still travelling in until its own enter transition has finished:
                        // this content's visibility transition sits at PreEnter while the push runs and
                        // at Visible once it has landed, so the two states differing is exactly "not
                        // settled yet" — and nothing inside a travelling page may animate on its own.
                        val arriving = transition.currentState != transition.targetState
                        CompositionLocalProvider(LocalPageArriving provides arriving) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Clockwise.colors.paper),
                            ) {
                                when (tab) {
                                    MainTab.ALARM -> AlarmScreen(
                                        onOpenEvent = { eventId ->
                                            navigation = navigation.openEventEditor(eventId)
                                        },
                                    )

                                    MainTab.AI -> AiScreen(
                                        onOpenSettings = {
                                            navigation = navigation.openAiSettings()
                                        },
                                    )

                                    MainTab.TAGS -> TagsScreen()
                                    MainTab.SETTINGS -> when (navigation.settingsPage) {
                                        null -> SettingsScreen(
                                            onOpenAiSettings = {
                                                navigation = navigation.openAiSettings()
                                            },
                                            onOpenUpdate = {
                                                navigation = navigation.openUpdatePage()
                                            },
                                        )

                                        SettingsPage.AiSettings -> AiSettingsScreen(
                                            onBack = {
                                                navigation = navigation.closeSettingsPage()
                                            },
                                        )

                                        SettingsPage.Update -> UpdateScreen(
                                            onBack = {
                                                navigation = navigation.closeSettingsPage()
                                            },
                                        )
                                    }
                                    MainTab.CALENDAR -> CalendarScreen(
                                        editorTarget = navigation.eventEditor,
                                        onAddEvent = { start, end ->
                                            navigation = navigation.openNewEvent(start, end)
                                        },
                                        onEditEvent = { id ->
                                            navigation = navigation.openEventEditor(id)
                                        },
                                        onEditorDismissed = {
                                            navigation = navigation.closeEventEditor()
                                        },
                                    )
                                }
                            }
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
 *
 * It grows into the space it needs instead of appearing over the page: a strip that popped in would
 * push the calendar down in a single frame, and the reader would lose the place the motion was
 * supposed to keep.
 */
@Composable
private fun UpdateBanner(
    version: String?,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Dismissing clears the version, so the strip remembers its last words: without them it would
    // collapse as an empty row instead of as the message the reader just read.
    var lastVersion by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(version) {
        if (version != null) lastVersion = version
    }
    AnimatedVisibility(
        visible = version != null,
        enter = expandVertically(
            animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Short),
            expandFrom = Alignment.Top,
        ) + fadeIn(ClockwiseMotion.tween(ClockwiseMotion.Quick)),
        // Out quickly: a strip that lingers after it was dismissed would hold the page down for a
        // gesture the reader has already finished.
        exit = shrinkVertically(
            animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Short),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(ClockwiseMotion.tween(ClockwiseMotion.Quick)),
    ) {
        val shownVersion = version ?: lastVersion
        if (shownVersion != null) {
            UpdateBannerRow(version = shownVersion, onOpen = onOpen, onDismiss = onDismiss)
        }
    }
}

/** The strip itself; it keeps the last announced version on screen while the strip leaves. */
@Composable
private fun UpdateBannerRow(
    version: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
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
    val colors = Clockwise.colors
    // The bar answers the tap twice: the ink darkens and the mark grows a little. Both are drawn
    // over the 22 dp icon, so the cell keeps its size and the labels do not shuffle sideways.
    val tint by animateColorAsState(
        targetValue = if (active) colors.ink else colors.inkMuted,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "tabIconTint",
    )
    val scale = animateFloatAsState(
        targetValue = if (active) 1.12f else 1f,
        animationSpec = ClockwiseMotion.snappy(),
        label = "tabIconScale",
    )
    val modifier = Modifier
        .size(22.dp)
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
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
