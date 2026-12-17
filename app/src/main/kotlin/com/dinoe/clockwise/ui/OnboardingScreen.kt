package com.dinoe.clockwise.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dinoe.clockwise.R
import com.dinoe.clockwise.di.appGraph
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseCard
import com.dinoe.clockwise.ui.design.ClockwiseColors
import com.dinoe.clockwise.ui.design.ClockwiseMotion
import com.dinoe.clockwise.ui.design.EnamelLight
import com.dinoe.clockwise.ui.design.GraphiteNight
import com.dinoe.clockwise.ui.design.GruvboxDial
import com.dinoe.clockwise.ui.design.InkButton
import com.dinoe.clockwise.ui.design.QuietButton
import com.dinoe.clockwise.ui.design.SectionLabel
import com.dinoe.clockwise.ui.design.clockwiseAppear
import kotlinx.coroutines.launch

private const val PREFERENCES_NAME = "onboarding"
private const val COMPLETED_KEY = "completed"

class OnboardingPreferences(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    val shouldShow: Boolean
        get() = !preferences.getBoolean(COMPLETED_KEY, false)

    fun markCompleted() {
        preferences.edit().putBoolean(COMPLETED_KEY, true).apply()
    }
}

private enum class OnboardingIllustration {
    CALENDAR_MONTH,
    CALENDAR_DAY,
    ALARMS,
    AI,
    TAGS,
    SETTINGS,
}

private data class OnboardingTutorialPage(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val illustration: OnboardingIllustration,
)

private val tutorialPages = listOf(
    OnboardingTutorialPage(
        R.string.onboarding_calendar_month_title,
        R.string.onboarding_calendar_month_body,
        OnboardingIllustration.CALENDAR_MONTH,
    ),
    OnboardingTutorialPage(
        R.string.onboarding_calendar_day_title,
        R.string.onboarding_calendar_day_body,
        OnboardingIllustration.CALENDAR_DAY,
    ),
    OnboardingTutorialPage(
        R.string.onboarding_alarm_title,
        R.string.onb_alarm_body,
        OnboardingIllustration.ALARMS,
    ),
    OnboardingTutorialPage(
        R.string.onboarding_ai_title,
        R.string.onboarding_ai_body,
        OnboardingIllustration.AI,
    ),
    OnboardingTutorialPage(
        R.string.onboarding_tags_title,
        R.string.onboarding_tags_body,
        OnboardingIllustration.TAGS,
    ),
    OnboardingTutorialPage(
        R.string.onboarding_settings_title,
        R.string.onboarding_settings_body,
        OnboardingIllustration.SETTINGS,
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val graph = context.appGraph
    val themePreferences = graph.themePreferences
    val languagePreferences = graph.languagePreferences
    val themeMode by themePreferences.mode.collectAsStateWithLifecycle(
        initialValue = ThemeMode.SYSTEM,
    )
    var language by remember { mutableStateOf(languagePreferences.language) }
    val pageCount = tutorialPages.size + 1
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val currentPage = pagerState.currentPage
    val isLastPage = currentPage == pageCount - 1

    val goToPage: (Int) -> Unit = { target ->
        scope.launch { pagerState.animateScrollToPage(target.coerceIn(0, pageCount - 1)) }
    }

    BackHandler(enabled = currentPage > 0) { goToPage(currentPage - 1) }

    // The paper stays full-bleed; the pages keep a readable measure on a wide window instead of
    // stretching the illustrations across a tablet.
    ReadableContentColumn(modifier = Modifier.background(Clockwise.colors.paper)) {
        ManualHeader(
            pageNumber = currentPage + 1,
            pageCount = pageCount,
            onSkip = onFinish,
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            // The page beside the visible one is composed before the reader sees it; only the
            // current page is allowed to play an entrance, so it is not spent off screen.
            val isCurrentPage = page == pagerState.currentPage
            if (page == 0) {
                SetupPage(
                    themeMode = themeMode,
                    language = language,
                    onThemeSelected = { mode ->
                        scope.launch { themePreferences.setMode(mode) }
                    },
                    onLanguageSelected = { selected ->
                        if (selected != language) {
                            languagePreferences.setLanguage(selected)
                            language = selected
                            activity?.recreate()
                        }
                    },
                    active = isCurrentPage,
                )
            } else {
                TutorialPage(
                    page = tutorialPages[page - 1],
                    showSwipeHint = page < pageCount - 1,
                    active = isCurrentPage,
                )
            }
        }
        ManualFooter(
            isLastPage = isLastPage,
            showBack = currentPage > 0,
            onBack = { goToPage(currentPage - 1) },
            onNext = { if (isLastPage) onFinish() else goToPage(currentPage + 1) },
        )
    }
}

/**
 * The entrance a page plays when it becomes the page on screen.
 *
 * A pager composes the page beside the visible one before the reader ever sees it, so an entrance
 * that started at composition would be over by the time the page arrived, and would play again for
 * a page that was disposed and composed anew. The modifier is therefore only present while the page
 * is current: off screen the content is drawn plainly, and the stagger runs from the moment the
 * swipe passes the halfway point. Dropping it on the way out is also what lets the entrance replay
 * when the reader returns to this page later.
 */
@Composable
private fun Modifier.pageEntrance(active: Boolean, delayMillis: Int = 0): Modifier =
    if (active) clockwiseAppear(delayMillis = delayMillis) else this

/** Running head: the page progress as an ink bar, and the way out. */
@Composable
private fun ManualHeader(
    pageNumber: Int,
    pageCount: Int,
    onSkip: () -> Unit,
) {
    val colors = Clockwise.colors
    // A page read is progress made: the bar travels to the new fraction, so swiping and tapping
    // "next" are the same movement on the same instrument.
    val progressFraction by animateFloatAsState(
        targetValue = pageNumber.toFloat() / pageCount,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Medium),
        label = "manualProgress",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(MaterialTheme.shapes.extraLarge),
            color = colors.ink,
            trackColor = colors.surfaceHigh,
            strokeCap = StrokeCap.Round,
        )
        Spacer(modifier = Modifier.width(8.dp))
        TextButton(
            onClick = onSkip,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_skip),
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
private fun ManualFooter(
    isLastPage: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val colors = Clockwise.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.paper)
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            QuietButton(
                text = stringResource(R.string.onboarding_back),
                onClick = onBack,
            )
        }
        // The pill is the same in both states, so it is drawn once behind the swap: two pills
        // fading through each other in the same place would dim the page's one action to half ink,
        // and it is the verb, not the button, that changes.
        Box(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(colors.ink, MaterialTheme.shapes.extraLarge),
            )
            AnimatedContent(
                targetState = isLastPage,
                transitionSpec = { ClockwiseMotion.fadeThrough(ClockwiseMotion.Short) },
                label = "footerAction",
            ) { last ->
                InkButton(
                    text = stringResource(
                        if (last) R.string.onboarding_start else R.string.onboarding_next,
                    ),
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SetupPage(
    themeMode: ThemeMode,
    language: AppLanguage,
    onThemeSelected: (ThemeMode) -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    active: Boolean,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
    ) {
        // The page arrives in the order it is read: heading, then the sentence, then the looks to
        // pick from, and only once it is the page on screen.
        Text(
            text = stringResource(R.string.onboarding_setup_title),
            style = type.headline,
            color = colors.ink,
            modifier = Modifier.pageEntrance(active),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onb_setup_body),
            style = type.body,
            color = colors.inkMuted,
            modifier = Modifier.pageEntrance(active, delayMillis = 60),
        )

        SectionLabel(text = stringResource(R.string.settings_section_appearance))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pageEntrance(active, delayMillis = 120),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PaletteSwatch(
                label = stringResource(R.string.onb_palette_enamel),
                palettes = listOf(EnamelLight),
                selected = themeMode == ThemeMode.LIGHT,
                onSelect = { onThemeSelected(ThemeMode.LIGHT) },
                modifier = Modifier.weight(1f),
            )
            PaletteSwatch(
                label = stringResource(R.string.onb_palette_graphite),
                palettes = listOf(GraphiteNight),
                selected = themeMode == ThemeMode.DARK,
                onSelect = { onThemeSelected(ThemeMode.DARK) },
                modifier = Modifier.weight(1f),
            )
            PaletteSwatch(
                label = stringResource(R.string.onb_palette_gruvbox),
                palettes = listOf(GruvboxDial),
                selected = themeMode == ThemeMode.GRUVBOX,
                onSelect = { onThemeSelected(ThemeMode.GRUVBOX) },
                modifier = Modifier.weight(1f),
            )
            PaletteSwatch(
                label = stringResource(R.string.theme_system),
                palettes = listOf(EnamelLight, GraphiteNight),
                selected = themeMode == ThemeMode.SYSTEM,
                onSelect = { onThemeSelected(ThemeMode.SYSTEM) },
                modifier = Modifier.weight(1f),
            )
        }

        SectionLabel(text = stringResource(R.string.settings_section_language))
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanguageOption(
                label = stringResource(R.string.language_system),
                selected = language == AppLanguage.SYSTEM,
                onSelect = { onLanguageSelected(AppLanguage.SYSTEM) },
            )
            LanguageOption(
                label = stringResource(R.string.language_traditional_chinese),
                selected = language == AppLanguage.TRADITIONAL_CHINESE,
                onSelect = { onLanguageSelected(AppLanguage.TRADITIONAL_CHINESE) },
            )
            LanguageOption(
                label = stringResource(R.string.language_simplified_chinese),
                selected = language == AppLanguage.SIMPLIFIED_CHINESE,
                onSelect = { onLanguageSelected(AppLanguage.SIMPLIFIED_CHINESE) },
            )
            LanguageOption(
                label = stringResource(R.string.language_english),
                selected = language == AppLanguage.ENGLISH,
                onSelect = { onLanguageSelected(AppLanguage.ENGLISH) },
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.onboarding_setup_hint),
            style = type.bodySmall,
            color = colors.inkMuted,
        )
    }
}

/** One look on a card: a rounded miniature of its page, its name beneath. */
@Composable
private fun PaletteSwatch(
    label: String,
    palettes: List<ClockwiseColors>,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    // The chosen look is painted the way a settings option is: the card's wash and the name under
    // it arrive on one quick tween. The unselected colour is the card's own default, named here so
    // the tween has a colour to start from.
    val cardColor by animateColorAsState(
        targetValue = if (selected) colors.wash else colors.surfaceLow,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "paletteCard",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.ink else colors.inkMuted,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "paletteLabel",
    )
    Column(
        modifier = modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onSelect,
        ),
    ) {
        ClockwiseCard(color = cardColor) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                palettes.forEach { palette ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(palette.paper),
                    ) {
                        // A miniature page: one heading, two lines of text, one signal dot.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.62f)
                                        .height(4.dp)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                        .background(palette.ink),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.44f)
                                        .height(3.dp)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                        .background(palette.inkMuted),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.54f)
                                        .height(3.dp)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                        .background(palette.inkMuted),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.signal),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = type.label,
            color = labelColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A language on a rounded row; the picked one sits on `wash` with a radio button. */
@Composable
private fun LanguageOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    // Picking a language repaints its row and its name on one quick tween, so the choice reads as
    // made rather than as the page reloading around it.
    val rowColor by animateColorAsState(
        targetValue = if (selected) colors.wash else colors.surfaceLow,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "languageRowWash",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.ink else colors.inkMuted,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "languageRowLabel",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(rowColor)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.ink,
                unselectedColor = colors.inkFaint,
            ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = type.body,
            color = labelColor,
        )
    }
}

@Composable
private fun TutorialPage(
    page: OnboardingTutorialPage,
    showSwipeHint: Boolean,
    active: Boolean,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    // Canvas illustrations need the whole card; list illustrations hug their content so the
    // card never opens onto empty paper.
    val fillsCard = page.illustration.let {
        it == OnboardingIllustration.CALENDAR_MONTH ||
            it == OnboardingIllustration.CALENDAR_DAY ||
            it == OnboardingIllustration.AI
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The words may grow with the type size, but never past half the page: past that they
        // scroll inside their own half, so the illustration and the footer keep their places.
        val textMaxHeight = maxHeight / 2
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = textMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                // A page is read top to bottom, so it arrives in that order: the heading, the
                // sentence, then the illustration card below, and only once the swipe has made this
                // the current page.
                Text(
                    text = stringResource(page.titleRes),
                    style = type.headline,
                    color = colors.ink,
                    modifier = Modifier.pageEntrance(active),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(page.bodyRes),
                    style = type.body,
                    color = colors.inkMuted,
                    modifier = Modifier.pageEntrance(active, delayMillis = 60),
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            ClockwiseCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillsCard) Modifier.weight(1f) else Modifier)
                    .pageEntrance(active, delayMillis = 120)
                    .clearAndSetSemantics {},
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fillsCard) Modifier.fillMaxHeight() else Modifier)
                        .padding(16.dp),
                ) {
                    when (page.illustration) {
                        OnboardingIllustration.CALENDAR_MONTH -> CalendarMonthIllustration()
                        OnboardingIllustration.CALENDAR_DAY -> CalendarDayIllustration()
                        OnboardingIllustration.ALARMS -> AlarmIllustration()
                        OnboardingIllustration.AI -> AiIllustration()
                        OnboardingIllustration.TAGS -> TagsIllustration()
                        OnboardingIllustration.SETTINGS -> SettingsIllustration()
                    }
                }
            }
            if (showSwipeHint) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.onboarding_swipe_hint),
                    style = type.monoMeta,
                    color = colors.inkMuted,
                )
            }
        }
    }
}
