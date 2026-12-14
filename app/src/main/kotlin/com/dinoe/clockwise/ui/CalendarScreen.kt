package com.dinoe.clockwise.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dinoe.clockwise.R
import com.dinoe.clockwise.ai.EventRecurrencePlanner
import com.dinoe.clockwise.ai.RecurrenceDraftIssue
import com.dinoe.clockwise.data.Event
import com.dinoe.clockwise.data.MAX_OCCURRENCES_PER_SERIES
import com.dinoe.clockwise.data.EventDraftRules
import com.dinoe.clockwise.data.RecurrenceRule
import com.dinoe.clockwise.data.Tag
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseMotion
import com.dinoe.clockwise.ui.design.ClockwiseAddFab
import com.dinoe.clockwise.ui.design.ClockwiseAddFabContentClearance
import com.dinoe.clockwise.ui.design.ClockwiseTextField
import com.dinoe.clockwise.ui.design.ClockwiseBottomSheet
import com.dinoe.clockwise.ui.design.ClockwiseScreenHeader
import com.dinoe.clockwise.ui.design.DangerButton
import com.dinoe.clockwise.ui.design.EmptyNotice
import com.dinoe.clockwise.ui.design.InkButton
import com.dinoe.clockwise.ui.design.QuietButton
import com.dinoe.clockwise.ui.design.Rule
import com.dinoe.clockwise.ui.design.SectionLabel
import com.dinoe.clockwise.ui.design.TimetableRow
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.FormatStyle
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Hour-label gutter: wide enough for "下午11時" and "11 PM" alike, plus its trailing margin. */
private val HourGutter = 64.dp

/** The picker shows a wider slice of the day than the day view, so it uses a tighter hour. */
private val PickerHourHeight = 64.dp

/** The page margin the timeline panel keeps on the right, matching every other block. */
private val TimelineEndMargin = 20.dp

/** The round selection behind the chosen day's numeral, and the height a grid row needs. */
private val SelectedDayMarkSize = 36.dp

/** A day never draws smaller than this, whatever the month grid's height allows. */
private val DayCellHeight = 48.dp

/** The weekday header's own air, above and below the labels. */
private val WeekdayHeaderTopPadding = 12.dp
private val WeekdayHeaderBottomPadding = 6.dp

/** The room the selected day's list keeps under the grid, in dp; below this the week takes over. */
private const val SelectedDayFloorDp = 96f

/**
 * The now dot's breath: a full rise and fall takes 1.6 s, so each direction is half of that. Slow
 * enough to read as a live mark rather than as a warning, which is what the day's own clock wants —
 * one signal colour that has something to say.
 */
private const val NowPulseHalfCycleMillis = 800
private const val NowPulseMaxScale = 1.35f
private const val NowPulseMinAlpha = 0.55f

/** The draft block's answer to a finger: a size it can feel, and an outline inside its own ink. */
private const val DraftHeldScale = 1.02f
private val DraftHeldOutlineWidth = 2.dp

/**
 * The screen header's real chrome, mirroring `ClockwiseScreenHeader`: 20 dp before the title, 6 dp
 * after the actions, and one 48 dp control per action with 2 dp between them. The title can only
 * know how much width it has by subtracting what the header spends on the rest.
 */
private val HeaderTitleStartPadding = 20.dp
private val HeaderTitleEndPadding = 6.dp
private val HeaderActionSize = 48.dp
private val HeaderActionSpacing = 2.dp

/** The control row's own margin and the gap between its two controls. */
private val ControlRowPadding = 16.dp
private val ControlRowGap = 12.dp

/**
 * The outlined pill's own chrome, mirroring `QuietButton`: 20 dp of padding each side and a 1 dp
 * border, never narrower than Material's minimum button width.
 */
private val QuietPillHorizontalPadding = 20.dp
private val QuietPillBorder = 1.dp

/** The time picker's preferred slice of the day, and the chrome above and below it. */
private val PickerTimelineHeight = 320.dp
private val PickerChromeHeight = 200.dp

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.factory),
    pendingEventId: Long? = null,
    onPendingEventConsumed: () -> Unit = {},
) {
    val eventsByDay by viewModel.eventsByDay.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val eventTagMap by viewModel.eventTagMap.collectAsStateWithLifecycle()
    val snapInterval by viewModel.snapInterval.collectAsStateWithLifecycle()
    val timePickerStyle by viewModel.timePickerStyle.collectAsStateWithLifecycle()
    val displayedMonth by viewModel.displayedMonth.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val selectedDayEvents = remember(eventsByDay, selectedDate) {
        eventsByDay[selectedDate.toEpochDay()].orEmpty()
    }
    val viewMode = viewModel.viewMode
    val errorMessage = writeErrorText(viewModel.writeError)
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val permissionScope = rememberCoroutineScope()
    val reminderPermissionDenied = stringResource(R.string.reminder_permission_denied)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            permissionScope.launch {
                snackbarHostState.showSnackbar(reminderPermissionDenied)
            }
        }
    }
    val ensureReminderPermission: (Int) -> Unit = { reminderMinutes ->
        if (reminderMinutes > 0 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(errorMessage) {
        val message = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeError()
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var addDialogInitialTimes by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var eventToDelete by remember { mutableStateOf<Event?>(null) }
    var eventToEdit by remember { mutableStateOf<Event?>(null) }

    LaunchedEffect(pendingEventId) {
        val id = pendingEventId ?: return@LaunchedEffect
        val event = viewModel.getEventOnce(id)
        onPendingEventConsumed()
        if (event == null) return@LaunchedEffect
        viewModel.selectDate(LocalDate.ofEpochDay(event.date))
        eventToEdit = event
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Clockwise.colors.paper,
        // The header owns the status bar inset; the tab rail owns the bottom one.
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        // The app's single create verb: the form opens pre-filled, so adding an event needs a
        // title and nothing else. Choosing a time on the day stays available inside the form.
        floatingActionButton = {
            ClockwiseAddFab(
                contentDescription = stringResource(R.string.add_event),
                onClick = {
                    addDialogInitialTimes = defaultDraftTimes(snapInterval)
                    showAddDialog = true
                },
            )
        },
    ) { innerPadding ->
        // The window, not the readable column below it, decides whether this is a landscape split:
        // a wide, short window is landscape even when its content is held to 720 dp.
        BoxWithConstraints(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            val landscape = maxWidth > maxHeight
            val contentWidth = constrainedContentWidthDp(maxWidth.value).dp
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .widthIn(max = contentWidth)
                        .fillMaxHeight(),
                ) {
                    CalendarHeader(
                        displayedMonth = displayedMonth,
                        selectedDate = selectedDate,
                        viewMode = viewMode,
                        onViewModeChange = { viewModel.viewMode = it },
                        onPrevious = {
                            if (viewMode == ViewMode.WEEK) {
                                viewModel.showWeek(-1)
                            } else {
                                viewModel.showMonth(displayedMonth.minusMonths(1))
                            }
                        },
                        onNext = {
                            if (viewMode == ViewMode.WEEK) {
                                viewModel.showWeek(1)
                            } else {
                                viewModel.showMonth(displayedMonth.plusMonths(1))
                            }
                        },
                        onToday = viewModel::selectToday,
                    )
                    // The three views are siblings of one question — how much of the calendar the
                    // reader wants to see — so the switch fades through rather than sliding: the
                    // control that chose it did not move, and a page that arrived from a side would
                    // claim a direction the segmented switch never pointed in.
                    //
                    // The weight stays here, on the container: it is the space between the header and
                    // the tab bar that the chosen view fills, and each branch asks for all of it. The
                    // clip keeps a taller outgoing view from drawing over what is below it.
                    AnimatedContent(
                        targetState = viewMode,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds(),
                        transitionSpec = { ClockwiseMotion.fadeThrough() },
                        label = "calendarViewMode",
                    ) { mode ->
                        when (mode) {
                            ViewMode.MONTH -> MonthView(
                                displayedMonth = displayedMonth,
                                selectedDate = selectedDate,
                                eventsByDay = eventsByDay,
                                eventTags = eventTagMap,
                                landscape = landscape,
                                onDaySelected = viewModel::selectDate,
                                onEditRequested = { eventToEdit = it },
                                onDeleteRequested = { eventToDelete = it },
                                modifier = Modifier.fillMaxSize(),
                            )

                            ViewMode.WEEK -> WeekView(
                                selectedDate = selectedDate,
                                eventsByDay = eventsByDay,
                                eventTags = eventTagMap,
                                onDayOpened = { date ->
                                    viewModel.selectDate(date)
                                    viewModel.viewMode = ViewMode.DAY
                                },
                                onEditRequested = { eventToEdit = it },
                                onDeleteRequested = { eventToDelete = it },
                                modifier = Modifier.fillMaxSize(),
                            )

                            ViewMode.DAY -> DayTimelineView(
                                date = selectedDate,
                                events = selectedDayEvents,
                                eventTags = eventTagMap,
                                snapMinutes = snapInterval,
                                onEditRequested = { eventToEdit = it },
                                onDeleteRequested = { eventToDelete = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEventDialog(
            date = selectedDate,
            allTags = allTags,
            timePickerStyle = timePickerStyle,
            snapMinutes = snapInterval,
            dayEvents = selectedDayEvents,
            eventTags = eventTagMap,
            initialStartSeconds = addDialogInitialTimes?.first,
            initialEndSeconds = addDialogInitialTimes?.second,
            onDismiss = {
                showAddDialog = false
                addDialogInitialTimes = null
            },
            onSave = { title, note, start, end, endDayOffset, allDay, withAlarm,
                reminderMinutes, tags, repeat ->
                viewModel.addEvent(
                    title = title,
                    note = note,
                    date = selectedDate,
                    start = start,
                    end = end,
                    withAlarm = withAlarm,
                    tags = tags,
                    repeat = repeat,
                    reminderMinutes = reminderMinutes,
                    endDayOffset = endDayOffset,
                    allDay = allDay,
                )
                ensureReminderPermission(reminderMinutes)
                showAddDialog = false
                addDialogInitialTimes = null
            },
        )
    }

    eventToEdit?.let { event ->
        EditEventDialog(
            event = event,
            allTags = allTags,
            timePickerStyle = timePickerStyle,
            initialTags = eventTagMap[event.id].orEmpty(),
            initialWithAlarm = alarms.any { it.eventId == event.id },
            onDismiss = { eventToEdit = null },
            // Deleting from the editor goes through the same sheet the long press opens, so the
            // series scope and the linked alarm are still the reader's to choose.
            onDeleteRequested = {
                eventToEdit = null
                eventToDelete = event
            },
            onSave = { title, note, date, start, end, endDayOffset, allDay, withAlarm,
                reminderMinutes, tags, scope ->
                viewModel.updateEventScoped(
                    event = event,
                    scope = scope,
                    title = title,
                    note = note,
                    date = date,
                    start = start,
                    end = end,
                    withAlarm = withAlarm,
                    tags = tags,
                    reminderMinutes = reminderMinutes,
                    endDayOffset = endDayOffset,
                    allDay = allDay,
                )
                ensureReminderPermission(reminderMinutes)
                eventToEdit = null
            },
        )
    }

    eventToDelete?.let { event ->
        val isSeries = event.seriesId != 0L
        // Series siblings can lie outside the loaded calendar range, so they are read once here.
        var seriesMembers by remember(event.id) { mutableStateOf<List<Event>?>(null) }
        LaunchedEffect(event.id) {
            if (isSeries) seriesMembers = viewModel.getSeriesEvents(event.seriesId)
        }
        val members = seriesMembers.orEmpty()
        val isReady = !isSeries || seriesMembers != null
        var scope by remember(event.id) { mutableStateOf(EventSeriesScope.THIS_EVENT) }
        val affectedEvents = when (scope) {
            EventSeriesScope.THIS_AND_SUBSEQUENT ->
                members.filter { it.occurrenceIndex >= event.occurrenceIndex }

            EventSeriesScope.ENTIRE_SERIES -> members
            EventSeriesScope.THIS_EVENT -> listOf(event)
        }
        val hasLinkedAlarm = affectedEvents.any { candidate ->
            alarms.any { it.eventId == candidate.id }
        }
        var deleteAlarmToo by remember(event.id) { mutableStateOf(true) }
        if (isReady) {
            val colors = Clockwise.colors
            val type = Clockwise.type
            ClockwiseBottomSheet(onDismiss = { eventToDelete = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.delete_event),
                        style = type.title,
                        color = colors.ink,
                    )
                    Text(
                        text = if (isSeries && scope != EventSeriesScope.THIS_EVENT) {
                            stringResource(
                                R.string.delete_series_confirmation,
                                event.title,
                                affectedEvents.size,
                            )
                        } else {
                            stringResource(R.string.delete_event_confirmation, event.title)
                        },
                        style = type.body,
                        color = colors.inkMuted,
                    )
                    if (isSeries) {
                        ScopeSelector(scope = scope, onScopeChange = { scope = it })
                    }
                    if (hasLinkedAlarm) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = deleteAlarmToo,
                                onCheckedChange = { deleteAlarmToo = it },
                            )
                            Text(
                                text = stringResource(R.string.delete_event_with_alarm),
                                style = type.body,
                                color = colors.ink,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuietButton(
                            text = stringResource(R.string.cancel),
                            onClick = { eventToDelete = null },
                        )
                        DangerButton(
                            text = stringResource(R.string.delete),
                            onClick = {
                                viewModel.deleteEventScoped(
                                    event = event,
                                    scope = if (isSeries) {
                                        scope
                                    } else {
                                        EventSeriesScope.THIS_EVENT
                                    },
                                    deleteAlarm = deleteAlarmToo && hasLinkedAlarm,
                                )
                                eventToDelete = null
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The visible range is the hero: the month in the month view, the week's dates in the week view,
 * set in the display face with its navigation on the same line. Beneath them the control row: the
 * 月 / 週 / 日 segmented switch and, while the window has room for it, today. Creating an event is
 * the screen's floating action button, so the header and the control row carry no add action.
 *
 * Both choices are measured against the strings this locale will actually print. The title steps
 * down one type size before it is allowed to ellipsize, and "today" leaves the control row for the
 * header the moment the three segment labels would otherwise be crushed.
 */
@Composable
private fun CalendarHeader(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    viewMode: ViewMode,
    onViewModeChange: (ViewMode) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val isWeek = viewMode == ViewMode.WEEK
    val layoutDirection = LocalLayoutDirection.current
    // Neither title repeats the year: the overline's selected day already carries it.
    val monthFormatter = rememberDatePatternFormatter("MMMM")
    val weekDayFormatter = rememberDatePatternFormatter("MMMd")
    val dayFormatter = rememberDatePatternFormatter("yMMMdEEEE")
    val title = if (isWeek) {
        val week = weekRange(selectedDate.toEpochDay())
        val start = LocalDate.ofEpochDay(week.first).format(weekDayFormatter)
        val end = LocalDate.ofEpochDay(week.last).format(weekDayFormatter)
        "$start – $end"
    } else {
        displayedMonth.format(monthFormatter)
    }

    // The period the title states, as one number both modes can compare: the next arrow always
    // asks for a later period than the one on screen, whatever the view is counting in.
    val periodKey = if (isWeek) {
        weekRange(selectedDate.toEpochDay()).first
    } else {
        displayedMonth.atDay(1).toEpochDay()
    }

    // The title's two candidate sizes. A date range is longer than a month name, so the week
    // already states itself one size down, and its own step is the next declared one below.
    val normalTitleStyle = if (isWeek) type.headline else type.display
    val reducedTitleStyle = if (isWeek) MaterialTheme.typography.titleLarge else type.headline
    val normalTitleWidthDp = rememberTextWidthDp(title, normalTitleStyle)
    val reducedTitleWidthDp = rememberTextWidthDp(title, reducedTitleStyle)

    // The control row's budget, in the style the segments and the pill actually print.
    val segmentStyle = MaterialTheme.typography.labelLarge
    val segmentContentPaddingDp = SegmentedButtonDefaults.ContentPadding
        .calculateLeftPadding(layoutDirection).value
    val segmentLabelWidthsDp = listOf(
        rememberTextWidthDp(stringResource(R.string.view_mode_month), segmentStyle),
        rememberTextWidthDp(stringResource(R.string.view_mode_week), segmentStyle),
        rememberTextWidthDp(stringResource(R.string.view_mode_day), segmentStyle),
    )
    val todayLabel = stringResource(R.string.today)
    val todayLabelWidthDp = rememberTextWidthDp(todayLabel, segmentStyle)
    val todayWidthDp = max(
        ButtonDefaults.MinWidth.value,
        todayLabelWidthDp + 2f * (QuietPillHorizontalPadding + QuietPillBorder).value,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val arrangement = decideControlRowArrangement(
            // The segments and "today" share what the row's margin and the single gap between
            // them leave; the policy subtracts the gaps between the controls itself. The add
            // action is the screen's floating button, so the row reserves no trailing square and
            // leaves no empty slot for one.
            availableWidthDp = (
                maxWidth - ControlRowPadding * 2 - ControlRowGap
                ).value,
            segmentLabelWidthsDp = segmentLabelWidthsDp,
            todayWidthDp = todayWidthDp,
            segmentHorizontalPaddingDp = segmentContentPaddingDp,
            spacingDp = ControlRowGap.value,
        )
        val headerActionCount = if (arrangement == ControlRowArrangement.TodayInHeader) 3 else 2
        val titleAvailableWidthDp = (
            maxWidth - HeaderTitleStartPadding - HeaderTitleEndPadding -
                HeaderActionSize * headerActionCount -
                HeaderActionSpacing * (headerActionCount - 1)
            ).value
        val titleStyle = when (
            decideTitleScale(titleAvailableWidthDp, normalTitleWidthDp, reducedTitleWidthDp)
        ) {
            TitleScaleStep.Normal -> normalTitleStyle
            TitleScaleStep.Reduced -> reducedTitleStyle
        }
        Column {
            ClockwiseScreenHeader(
                title = title,
                overline = selectedDate.format(dayFormatter),
                titleStyle = titleStyle,
                titleContent = {
                    // The title is the period the arrows move through, so it travels the way the
                    // arrow was pressed: a later period arrives from the right, an earlier one from
                    // the left. The overline above it is the selected day, which no arrow changes,
                    // so it stays where it is — and the title keeps the default title's two-line
                    // contract below, so a long month name still wraps instead of truncating and the
                    // header's height never changes because the swap dropped a line.
                    AnimatedContent(
                        targetState = periodKey to title,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            ClockwiseMotion.slideThrough(
                                forward = targetState.first > initialState.first,
                            )
                        },
                        label = "calendarTitle",
                    ) { state ->
                        Text(
                            text = state.second,
                            style = titleStyle,
                            color = colors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    // "today" out of the control row leaves the segments the room their labels
                    // need; it is not lost, it moves within thumb reach of the same header.
                    if (arrangement == ControlRowArrangement.TodayInHeader) {
                        IconButton(onClick = onToday) {
                            Icon(
                                imageVector = Icons.Filled.DateRange,
                                contentDescription = todayLabel,
                                tint = colors.ink,
                            )
                        }
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(
                                if (isWeek) R.string.prev_week else R.string.prev_month,
                            ),
                            tint = colors.ink,
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(
                                if (isWeek) R.string.next_week else R.string.next_month,
                            ),
                            tint = colors.ink,
                        )
                    }
                },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ControlRowPadding,
                        top = 4.dp,
                        end = ControlRowPadding,
                        bottom = 8.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(ControlRowGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    SegmentedButton(
                        selected = viewMode == ViewMode.MONTH,
                        onClick = { onViewModeChange(ViewMode.MONTH) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    ) {
                        Text(stringResource(R.string.view_mode_month))
                    }
                    SegmentedButton(
                        selected = isWeek,
                        onClick = { onViewModeChange(ViewMode.WEEK) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    ) {
                        Text(stringResource(R.string.view_mode_week))
                    }
                    SegmentedButton(
                        selected = viewMode == ViewMode.DAY,
                        onClick = { onViewModeChange(ViewMode.DAY) },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    ) {
                        Text(stringResource(R.string.view_mode_day))
                    }
                }
                if (arrangement == ControlRowArrangement.SingleLine) {
                    QuietButton(
                        text = todayLabel,
                        onClick = onToday,
                    )
                }
            }
        }
    }
}

/** The width a string takes at [style] under the current font scale and density, in dp. */
@Composable
private fun rememberTextWidthDp(text: String, style: TextStyle): Float {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, style, measurer, density) {
        with(density) { measurer.measure(text, style).size.width.toDp().value }
    }
}

/** The month grid: full-size days, scrolling only when the window has less to give. */
@Composable
private fun MonthView(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    eventsByDay: Map<Long, List<Event>>,
    eventTags: Map<Long, List<Tag>>,
    landscape: Boolean,
    onDaySelected: (LocalDate) -> Unit,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val gridRange = monthGridRange(displayedMonth)
    val weekRows = ((gridRange.last - gridRange.first + 1) / 7).toInt()
    val dayEvents = eventsByDay[selectedDate.toEpochDay()].orEmpty()
    val weekdayHeaderHeight = rememberWeekdayHeaderHeight()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // The header and the control row are above this view, so the whole of maxHeight is the
        // grid, the weekday header and the selected day's list together.
        val metrics = decideMonthGridMetrics(
            availableHeightDp = maxHeight.value,
            chromeHeightDp = 0f,
            weekdayHeaderHeightDp = weekdayHeaderHeight.value,
            weekRows = weekRows,
            selectedDayFloorDp = SelectedDayFloorDp,
        )
        // The month stays the month the reader chose, at the full-size day a thumb can hit: when
        // that grid would eat the list under it, the grid scrolls and the two share the height.
        val rowHeightDp = maxOf(metrics.cellHeightDp, DayCellHeight.value)
        val gridHeightDp = weekRows * rowHeightDp + weekdayHeaderHeight.value
        val gridScrolls = gridHeightDp > maxHeight.value - SelectedDayFloorDp
        // A viewport that ends mid-row draws half a numeral and half a tap target — what a short
        // window (3-button navigation, landscape, split screen) leaves when the grid takes whatever
        // height remains. The scrolling grid is given whole rows instead, and the remainder goes to
        // the day list below it.
        val rowFit = fitWholeGridRows(
            availableHeightDp = maxHeight.value - weekdayHeaderHeight.value - SelectedDayFloorDp,
            rowHeightDp = rowHeightDp,
            weekRows = weekRows,
        )
        if (landscape) {
            // Landscape phones have too little height for square cells plus the day list. Split the
            // month and the selected day into panes instead of squeezing both into one column.
            Row(modifier = Modifier.fillMaxSize()) {
                // The grid is measured against the pane it sits in, not the whole window: seven
                // full-size days are what the margin has to leave room for.
                BoxWithConstraints(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                    val gridPadding = monthGridHorizontalPaddingDp(maxWidth.value).dp
                    // The pane, not the window, is what this grid has, and the day list is a pane
                    // of its own: no floor is reserved under the grid here, so a short landscape
                    // window still shows whole weeks instead of two and a clipped third.
                    val paneFit = fitWholeGridRows(
                        availableHeightDp = maxHeight.value - weekdayHeaderHeight.value,
                        rowHeightDp = rowHeightDp,
                        weekRows = weekRows,
                    )
                    Column(modifier = Modifier.fillMaxSize()) {
                        WeekdayHeader(horizontalPadding = gridPadding)
                        MonthGridPages(
                            displayedMonth = displayedMonth,
                            selectedDate = selectedDate,
                            today = today,
                            eventsByDay = eventsByDay,
                            // A rotated phone keeps the full-size day: the pane scrolls instead.
                            cellHeight = rowHeightDp.dp,
                            horizontalPadding = gridPadding,
                            scrollable = paneFit.visibleRows < weekRows,
                            onDaySelected = onDaySelected,
                            modifier = if (paneFit.visibleRows < weekRows) {
                                Modifier.height(paneFit.viewportHeightDp.dp)
                            } else {
                                Modifier
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                SelectedDayEvents(
                    date = selectedDate,
                    events = dayEvents,
                    eventTags = eventTags,
                    onEditRequested = onEditRequested,
                    onDeleteRequested = onDeleteRequested,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            val gridPadding = monthGridHorizontalPaddingDp(maxWidth.value).dp
            Column(modifier = Modifier.fillMaxSize()) {
                WeekdayHeader(horizontalPadding = gridPadding)
                MonthGridPages(
                    displayedMonth = displayedMonth,
                    selectedDate = selectedDate,
                    today = today,
                    eventsByDay = eventsByDay,
                    cellHeight = rowHeightDp.dp,
                    horizontalPadding = gridPadding,
                    scrollable = gridScrolls,
                    onDaySelected = onDaySelected,
                    // A scrolling grid takes whole rows of the screen and the weekday header stays
                    // above it, where it names the columns on every row; the list keeps the rest.
                    modifier = if (gridScrolls) Modifier.height(rowFit.viewportHeightDp.dp) else Modifier,
                )
                SelectedDayEvents(
                    date = selectedDate,
                    events = dayEvents,
                    eventTags = eventTags,
                    onEditRequested = onEditRequested,
                    onDeleteRequested = onDeleteRequested,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * The grid, keyed on the month it shows.
 *
 * The arrow that changes the month sits to the left or the right of the title, so the page slides
 * the way the arrow was pressed: the reader's gesture and the grid's movement name the same
 * direction, and the month they left is off the side they came from rather than gone in a frame.
 *
 * Only the grid travels. The weekday header above it names the columns and never moves, and the
 * height still comes from the metrics the layout policies already chose — a month that needs five
 * rows and one that needs six animate their container instead of snapping the day list under them.
 */
@Composable
private fun MonthGridPages(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    eventsByDay: Map<Long, List<Event>>,
    cellHeight: Dp,
    horizontalPadding: Dp,
    scrollable: Boolean,
    onDaySelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = displayedMonth,
        modifier = modifier,
        transitionSpec = {
            // A later month is what the right arrow asked for, so it arrives from the right.
            ClockwiseMotion.slideThrough(forward = targetState > initialState)
        },
        label = "monthGridPage",
    ) { month ->
        // Each page lays out its own month: the page leaving is still the month it was, even while
        // the page arriving is already drawing the next one's rows.
        val range = monthGridRange(month)
        MonthGrid(
            gridStart = LocalDate.ofEpochDay(range.first),
            displayedMonth = month,
            selectedDate = selectedDate,
            today = today,
            eventsByDay = eventsByDay,
            weekRows = ((range.last - range.first + 1) / 7).toInt(),
            cellHeight = cellHeight,
            horizontalPadding = horizontalPadding,
            scrollable = scrollable,
            onDaySelected = onDaySelected,
        )
    }
}

/**
 * The weekday header's real height: the air above and below it plus the line this locale's labels
 * take, so the grid's height budget spends nothing on a guess.
 */
@Composable
private fun rememberWeekdayHeaderHeight(): Dp {
    val style = Clockwise.type.label
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val weekdayLabels = rememberWeekdayLabels()
    return remember(style, measurer, density, weekdayLabels) {
        val labelHeightPx = measurer.measure(weekdayLabels.joinToString(" "), style).size.height
        with(density) {
            (labelHeightPx +
                (WeekdayHeaderTopPadding + WeekdayHeaderBottomPadding).roundToPx()).toDp()
        }
    }
}

@Composable
private fun WeekdayHeader(horizontalPadding: Dp) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val weekdayLabels = rememberWeekdayLabels()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = WeekdayHeaderTopPadding,
                bottom = WeekdayHeaderBottomPadding,
            ),
    ) {
        weekdayLabels.forEach { label ->
            Text(
                text = label,
                style = type.label,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthGrid(
    gridStart: LocalDate,
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    eventsByDay: Map<Long, List<Event>>,
    weekRows: Int,
    cellHeight: Dp,
    horizontalPadding: Dp,
    scrollable: Boolean,
    onDaySelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // A scrolling grid opens on the selected week: the reader's day is where the reader left it,
    // and on a short window the weeks above it would otherwise hide it below the fold.
    val density = LocalDensity.current
    val selectedRow = ((selectedDate.toEpochDay() - gridStart.toEpochDay()) / 7)
        .toInt()
        .coerceIn(0, (weekRows - 1).coerceAtLeast(0))
    LaunchedEffect(selectedRow, scrollable, cellHeight) {
        if (scrollable) {
            with(density) {
                scrollState.animateScrollTo((cellHeight * selectedRow).roundToPx())
            }
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // A grid whose rows will not all fit scrolls rather than shrinking a day below the
            // floor: a rotated phone and a window too short for six full rows both reach every
            // week this way, and the weekday header above it names the columns throughout.
            .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
            .padding(horizontal = horizontalPadding),
    ) {
        for (row in 0 until weekRows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (column in 0 until 7) {
                    val date = gridStart.plusDays((row * 7 + column).toLong())
                    DayCell(
                        date = date,
                        inDisplayedMonth = YearMonth.from(date) == displayedMonth,
                        isSelected = date == selectedDate,
                        isToday = date == today,
                        hasEvent = eventsByDay.containsKey(date.toEpochDay()),
                        onClick = { onDaySelected(date) },
                        cellHeight = cellHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDayEvents(
    date: LocalDate,
    events: List<Event>,
    eventTags: Map<Long, List<Tag>>,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dayFormatter = rememberDatePatternFormatter("MMMdEEEE")
    val timeGutter = rememberEventTimeGutter(events)
    val emptyDay = events.isEmpty()
    Column(modifier = modifier.fillMaxWidth()) {
        // On an empty day the header above already names the date; repeating it here would only
        // spend height the notice needs at the largest text scale.
        if (!emptyDay) {
            // The count lives inside the label row, so the row is what crossfades when the number
            // changes: a count that swapped in a frame read as the list being rebuilt rather than
            // as one more event arriving on the day already open.
            AnimatedContent(
                targetState = events.size,
                transitionSpec = { ClockwiseMotion.fadeThrough() },
                label = "selectedDayCount",
            ) { count ->
                SectionLabel(
                    text = date.format(dayFormatter),
                    meta = pluralStringResource(R.plurals.day_event_count, count, count),
                )
            }
        }
        if (emptyDay) {
            // The notice is the whole content of this pane — a sentence, no action: the screen's
            // floating button is the one way to add an event. It is centered while it fits, and on
            // a pane shorter than the notice it starts at the top and scrolls instead: centering
            // content taller than its viewport clips both ends, which is what a compressed window
            // (a 3-button bar plus a short landscape pane) used to show. The bottom inset keeps the
            // floating button off the sentence.
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(bottom = ClockwiseAddFabContentClearance),
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmptyNotice(
                        title = stringResource(R.string.empty_day),
                        body = stringResource(R.string.cal_empty_day_body),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // The floating button sits over the last row's corner, so the list ends above it.
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = ClockwiseAddFabContentClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(events, key = { it.id }) { event ->
                    EventRow(
                        event = event,
                        tags = eventTags[event.id].orEmpty(),
                        timeGutter = timeGutter,
                        // A row that is still on both days slides to where it now sits, so a day
                        // change reads as the list re-sorting itself rather than as one list being
                        // replaced by another.
                        modifier = Modifier.animateItem(),
                        onClick = { onEditRequested(event) },
                        onDeleteRequested = { onDeleteRequested(event) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inDisplayedMonth: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    hasEvent: Boolean,
    onClick: () -> Unit,
    cellHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    // The numeral's tone follows the selection instead of being repainted with it: a colour that
    // swaps in one frame reads as a redraw, and this is the cell the reader is looking at because
    // they tapped it.
    val numberColor by animateColorAsState(
        targetValue = when {
            isToday -> colors.signal
            isSelected -> colors.ink
            !inDisplayedMonth -> colors.inkFaint
            else -> colors.ink
        },
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "dayCellNumeral",
    )
    // The mark grows under the numeral rather than the cell growing around it: the cell's height is
    // what the month grid measured, so it keeps it and only the wash moves.
    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = ClockwiseMotion.snappy(),
        label = "dayCellSelection",
    )
    val eventDotScale by animateFloatAsState(
        targetValue = if (hasEvent) 1f else 0f,
        animationSpec = ClockwiseMotion.snappy(),
        label = "dayCellEventDot",
    )
    val markerSize = 4.dp
    val fullDateFormatter = rememberLocalizedDateFormatter(FormatStyle.FULL)
    val selectedLabel = stringResource(R.string.day_cell_selected)
    val todayLabel = stringResource(R.string.today)
    val outsideMonthLabel = stringResource(R.string.day_cell_outside_month)
    val eventsLabel = stringResource(
        if (hasEvent) R.string.day_cell_has_events else R.string.empty_day,
    )
    val description = remember(
        date,
        isSelected,
        isToday,
        inDisplayedMonth,
        hasEvent,
        fullDateFormatter,
        selectedLabel,
        todayLabel,
        outsideMonthLabel,
        eventsLabel,
    ) {
        buildString {
            append(fullDateFormatter.format(date))
            if (isToday) append(", ").append(todayLabel)
            if (isSelected) append(", ").append(selectedLabel)
            if (!inDisplayedMonth) append(", ").append(outsideMonthLabel)
            append(", ").append(eventsLabel)
        }
    }
    Box(
        modifier = modifier
            // The grid sets the row's height, and it never asks for one below the touch floor:
            // one height, so nothing later can silently overrule it.
            .height(cellHeight.coerceAtLeast(TouchFloorDp.dp))
            .padding(2.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            // One tap selects the day. Adding an event is the screen's floating button, so the
            // cell has no second gesture of its own.
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(SelectedDayMarkSize),
                contentAlignment = Alignment.Center,
            ) {
                // Drawn behind the numeral and scaled on its own layer: the day's number never moves
                // while the mark it sits on arrives.
                Box(
                    modifier = Modifier
                        .size(SelectedDayMarkSize)
                        .graphicsLayer {
                            scaleX = selectionScale
                            scaleY = selectionScale
                        }
                        .clip(CircleShape)
                        .background(colors.wash),
                )
                Text(
                    text = date.dayOfMonth.toString(),
                    color = numberColor,
                    style = type.monoSmall,
                    maxLines = 1,
                )
            }
            // The dot keeps its slot whether or not the day has events: a marker that appeared with
            // its own height would move every numeral in the row each time a day gained an event.
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(markerSize),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(markerSize)
                        .graphicsLayer {
                            scaleX = eventDotScale
                            scaleY = eventDotScale
                        }
                        .clip(CircleShape)
                        .background(colors.ink),
                )
            }
        }
    }
}

@Composable
private fun DayTimelineView(
    date: LocalDate,
    events: List<Event>,
    eventTags: Map<Long, List<Tag>>,
    snapMinutes: Int,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val allDayEvents = events.filter { it.allDay }
    val timedEvents = events.filterNot { it.allDay }

    LaunchedEffect(date) {
        val targetSeconds = timedEvents
            .mapNotNull { timelineInstance(it, date.toEpochDay()) }
            .minOfOrNull { it.start }
            ?: if (date == LocalDate.now()) LocalTime.now().toSecondOfDay() else 8 * 3_600
        val targetPx = with(density) { (HourHeight * (targetSeconds / 3_600f)).roundToPx() }
        val initialOffset = (targetPx - with(density) { 48.dp.roundToPx() }).coerceAtLeast(0)
        scrollState.scrollTo(initialOffset)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (allDayEvents.isNotEmpty()) {
            AllDayEventStrip(
                events = allDayEvents,
                onEditRequested = onEditRequested,
                onDeleteRequested = onDeleteRequested,
            )
        }
        TimelineContent(
            date = date,
            events = timedEvents,
            eventTags = eventTags,
            snapMinutes = snapMinutes,
            draftTimes = null,
            onDraftTimesChange = {},
            scrollState = scrollState,
            onEditRequested = onEditRequested,
            onDeleteRequested = onDeleteRequested,
            modifier = Modifier.weight(1f),
        )
    }
}

/** All-day entries are rounded pills above the hour grid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AllDayEventStrip(
    events: List<Event>,
    onEditRequested: (Event) -> Unit,
    onDeleteRequested: (Event) -> Unit,
) {
    val colors = Clockwise.colors
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AllDayPill(
            text = stringResource(R.string.event_all_day),
            container = colors.surfaceLow,
            textColor = colors.inkMuted,
        )
        events.forEach { event ->
            AllDayPill(
                text = event.title,
                container = colors.surfaceLow,
                textColor = colors.ink,
                onClick = { onEditRequested(event) },
                onLongClick = { onDeleteRequested(event) },
            )
        }
    }
}

/**
 * An all-day entry. A pill that does something takes the touch floor even though its label is
 * small; a pill that only states something stays at its drawn size.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AllDayPill(
    text: String,
    container: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    dense: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val interactive = if (onClick != null || onLongClick != null) {
        Modifier
            .heightIn(min = TouchFloorDp.dp)
            .combinedClickable(
                onClick = onClick ?: {},
                onLongClick = onLongClick?.let { longClick ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        longClick()
                    }
                },
            )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(container)
            .then(interactive)
            .padding(
                horizontal = if (dense) 8.dp else 12.dp,
                vertical = if (dense) 4.dp else 6.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Clockwise.type.label,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TimeRangePickerDialog(
    date: LocalDate,
    events: List<Event>,
    eventTags: Map<Long, List<Tag>>,
    snapMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
    initialTimes: Pair<Int, Int>? = null,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val dayFormatter = rememberDatePatternFormatter("MMMdEEEE")
    val sheetMaxHeight = rememberSheetMaxHeightDp()
    // Opening the picker from the form lands on the times the form already holds, not on the
    // clock's idea of a sensible default.
    var draftTimes by remember {
        mutableStateOf(initialTimes ?: defaultDraftTimes(snapMinutes))
    }

    LaunchedEffect(Unit) {
        val draftTop = with(density) { (PickerHourHeight * (draftTimes.first / 3_600f)).roundToPx() }
        val targetOffset = (draftTop - with(density) { 96.dp.roundToPx() }).coerceAtLeast(0)
        scrollState.scrollTo(targetOffset)
    }

    ClockwiseBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                text = date.format(dayFormatter),
                style = type.monoMeta,
                color = colors.inkMuted,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.select_time),
                style = type.title,
                color = colors.ink,
            )
            Spacer(modifier = Modifier.height(12.dp))
            TimelineContent(
                date = date,
                events = events,
                eventTags = eventTags,
                snapMinutes = snapMinutes,
                draftTimes = draftTimes,
                onDraftTimesChange = { draftTimes = it },
                scrollState = scrollState,
                hourHeight = PickerHourHeight,
                // The preferred slice of the day, or what the window leaves once the sheet's own
                // header and action row have taken their height.
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pickerTimelineHeight(sheetMaxHeight)),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuietButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                )
                InkButton(
                    text = stringResource(R.string.cal_picker_next),
                    onClick = { onConfirm(draftTimes.first, draftTimes.second) },
                )
            }
        }
    }
}

@Composable
private fun TimelineContent(
    date: LocalDate,
    events: List<Event>,
    eventTags: Map<Long, List<Tag>>,
    snapMinutes: Int,
    draftTimes: Pair<Int, Int>?,
    onDraftTimesChange: (Pair<Int, Int>) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    hourHeight: Dp = HourHeight,
    onEditRequested: ((Event) -> Unit)? = null,
    onDeleteRequested: ((Event) -> Unit)? = null,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val slots = remember(events, date) {
        layoutTimelineEvents(
            events.mapNotNull { timelineInstance(it, date.toEpochDay()) },
        )
    }
    val touchSpans = remember(slots, hourHeight) {
        timelineTouchSpans(slots, hourHeight, TimelineMinBlockHeight)
    }
    val hourFormatter = rememberHourLabelFormatter()
    // The gutter has to hold the locale's longest hour label: "10 AM" and "下午11時" are the same
    // idea but not the same width, and a clipped hour label tells the reader nothing.
    val gutterWidth = HourGutter
    // While a block is being dragged the timeline must not scroll under it: the parent scroll
    // would otherwise claim the vertical drag and the block would stay put while the paper moved.
    var blockDragActive by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier = modifier) {
        val panelWidth = maxWidth - gutterWidth - TimelineEndMargin
        val viewportHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, enabled = !blockDragActive),
        ) {
            Column(modifier = Modifier.width(gutterWidth)) {
                for (hour in 0..23) {
                    Box(
                        modifier = Modifier.height(hourHeight),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        Text(
                            text = hourFormatter.format(
                                LocalTime.ofSecondOfDay(hour * 3_600L),
                            ),
                            style = type.monoMicro,
                            color = colors.inkMuted,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 20.dp, end = 4.dp, top = 2.dp),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(panelWidth)
                    .height(hourHeight * 24),
            ) {
                for (hour in 1..23) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = hourHeight * hour)
                            .height(1.dp)
                            .background(colors.rule),
                    )
                }

                slots.forEach { slot ->
                    val instance = slot.instance
                    val event = instance.event
                    val drawnTop = hourHeight * (instance.start / 3_600f)
                    val blockHeight =
                        (hourHeight * ((instance.end - instance.start) / 3_600f))
                            .coerceAtLeast(TimelineMinBlockHeight)
                    // The card keeps its drawn bounds; the finger gets the touch floor around it.
                    val touch = touchSpans[instance]
                        ?: TouchSpan(drawnTop.value, (drawnTop + blockHeight).value)
                    val touchTop = touch.startDp.dp
                    val touchHeight = (touch.endDp - touch.startDp).dp
                    val laneWidth = panelWidth / slot.laneCount
                    TimelineEventBlock(
                        event = event,
                        startSeconds = instance.start,
                        endSeconds = instance.end,
                        tags = eventTags[event.id].orEmpty(),
                        // Only the draft block is draggable: an event block reports nothing, so
                        // the timeline keeps the scroll gesture that crosses it.
                        onClick = onEditRequested?.let { request -> { request(event) } },
                        onLongClick = onDeleteRequested?.let { request -> { request(event) } },
                        touchInsetTop = (drawnTop - touchTop).coerceAtLeast(0.dp),
                        touchInsetBottom =
                            (touchTop + touchHeight - (drawnTop + blockHeight))
                                .coerceAtLeast(0.dp),
                        modifier = Modifier
                            .offset(
                                x = laneWidth * slot.lane + 1.dp,
                                y = touchTop,
                            )
                            .width(laneWidth - 2.dp)
                            .height(touchHeight),
                    )
                }

                draftTimes?.let { (draftStart, draftEnd) ->
                    val draftTop = hourHeight * (draftStart / 3_600f)
                    val draftHeight = (hourHeight * ((draftEnd - draftStart) / 3_600f))
                        .coerceAtLeast(TimelineMinBlockHeight)
                    DraftEventBlock(
                        startSeconds = draftStart,
                        endSeconds = draftEnd,
                        snapMinutes = snapMinutes,
                        hourHeight = hourHeight,
                        scrollState = scrollState,
                        viewportHeightPx = viewportHeightPx,
                        onTimesChange = onDraftTimesChange,
                        onPointerDownChange = { blockDragActive = it },
                        modifier = Modifier
                            .offset(x = 2.dp, y = draftTop)
                            .width(panelWidth - 4.dp)
                            .height(draftHeight),
                    )
                }

                if (date == LocalDate.now()) {
                    val nowSeconds = LocalTime.now().toSecondOfDay()
                    // The dot breathes while this day is on screen: it is the one mark on the axis
                    // that is true of the clock rather than of something the reader drew, and a
                    // still dot reads as another printed rule. It pulses on its own layer, so the
                    // 2 dp line stays where it was drawn and nothing under the day re-measures.
                    val breath = rememberInfiniteTransition(label = "nowLine")
                    val breathScale by breath.animateFloat(
                        initialValue = 1f,
                        targetValue = NowPulseMaxScale,
                        animationSpec = infiniteRepeatable(
                            animation = ClockwiseMotion.tween<Float>(
                                durationMillis = NowPulseHalfCycleMillis,
                            ),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "nowLineScale",
                    )
                    val breathAlpha by breath.animateFloat(
                        initialValue = 1f,
                        targetValue = NowPulseMinAlpha,
                        animationSpec = infiniteRepeatable(
                            animation = ClockwiseMotion.tween<Float>(
                                durationMillis = NowPulseHalfCycleMillis,
                            ),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "nowLineAlpha",
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = hourHeight * (nowSeconds / 3_600f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(x = (-3).dp)
                                .size(6.dp)
                                .graphicsLayer {
                                    scaleX = breathScale
                                    scaleY = breathScale
                                    alpha = breathAlpha
                                }
                                .clip(CircleShape)
                                .background(colors.signal),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .background(colors.signal),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftEventBlock(
    startSeconds: Int,
    endSeconds: Int,
    snapMinutes: Int,
    hourHeight: Dp,
    scrollState: ScrollState,
    viewportHeightPx: Float,
    onTimesChange: (Pair<Int, Int>) -> Unit,
    onPointerDownChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    // The draft is the one block the reader is moving, so it is the one block allowed to say so.
    // It answers the finger that is on it, not the drag's effect: the pointer-down state that stops
    // the timeline scrolling already knows when the finger arrived, so the held look rides on it and
    // returns to rest in the same finally that hands the scroll back.
    var held by remember { mutableStateOf(false) }
    val heldScale by animateFloatAsState(
        targetValue = if (held) DraftHeldScale else 1f,
        animationSpec = ClockwiseMotion.gentle(),
        label = "draftHeldScale",
    )
    val heldOutline by animateFloatAsState(
        targetValue = if (held) 1f else 0f,
        animationSpec = ClockwiseMotion.tween(ClockwiseMotion.Quick),
        label = "draftHeldOutline",
    )
    val latestStart = rememberUpdatedState(startSeconds)
    val latestEnd = rememberUpdatedState(endSeconds)
    val latestSnap = rememberUpdatedState(snapMinutes)
    val latestChange = rememberUpdatedState(onTimesChange)
    val clockFormatter = rememberClockFormatter()

    Box(
        modifier = modifier
            // Both halves of the held state are paint: a layer scale and a stroke inside the block's
            // own bounds. The span the drag maths divides and the size the caller measured stay
            // exactly what they were, so lifting the finger leaves nothing to settle.
            .graphicsLayer {
                scaleX = heldScale
                scaleY = heldScale
            }
            .clip(MaterialTheme.shapes.small)
            .background(colors.ink)
            // Paper inside the ink: the only tone in the palette that reads against this fill, and
            // it is drawn on the card rather than around it, so the outline cannot grow the block.
            .border(
                width = DraftHeldOutlineWidth,
                color = colors.paper.copy(alpha = heldOutline),
                shape = MaterialTheme.shapes.small,
            )
            .pointerInput(Unit) { detectTapGestures { } }
            // Stop the timeline scrolling from the moment the finger lands on the draft, so the
            // drag moves the block instead of sliding the paper under it.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    held = true
                    onPointerDownChange(true)
                    try {
                        do {
                            val pointer = awaitPointerEvent()
                        } while (pointer.changes.any { it.pressed })
                    } finally {
                        onPointerDownChange(false)
                        held = false
                    }
                }
            }
            .pointerInput(Unit) {
                coroutineScope {
                    var mode = TimelineDragMode.MOVE
                    var originStart = 0
                    var originEnd = 0
                    var accumulated = 0f
                    var pointerViewportY = 0f
                    val resizeZone = 20.dp.toPx()
                    val pxPerSecond = hourHeight.toPx() / 3_600f
                    val autoScrollMargin = 56.dp.toPx()
                    val maxScrollPerFrame = 16.dp.toPx()

                    fun blockTopInViewport(): Float =
                        hourHeight.toPx() * (latestStart.value / 3_600f) - scrollState.value

                    fun updateTimes() {
                        val deltaSeconds = (accumulated / pxPerSecond).roundToInt()
                        latestChange.value(
                            resolveDrag(
                                mode,
                                originStart,
                                originEnd,
                                deltaSeconds,
                                latestSnap.value,
                            ),
                        )
                    }

                    var scrollJob: Job? = null
                    detectDragGestures(
                        onDragStart = { position ->
                            originStart = latestStart.value
                            originEnd = latestEnd.value
                            accumulated = 0f
                            pointerViewportY = blockTopInViewport() + position.y
                            mode = when {
                                position.y <= resizeZone -> TimelineDragMode.RESIZE_START
                                position.y >= size.height - resizeZone ->
                                    TimelineDragMode.RESIZE_END

                                else -> TimelineDragMode.MOVE
                            }
                            scrollJob?.cancel()
                            scrollJob = launch {
                                while (true) {
                                    val scrollDelta = autoScrollDelta(
                                        pointerY = pointerViewportY,
                                        viewportHeight = viewportHeightPx,
                                        margin = autoScrollMargin,
                                        maxStep = maxScrollPerFrame,
                                    )
                                    if (scrollDelta != 0f) {
                                        val consumed = scrollState.dispatchRawDelta(scrollDelta)
                                        if (consumed != 0f) {
                                            accumulated += consumed
                                            updateTimes()
                                        }
                                    }
                                    withFrameNanos { }
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            accumulated += dragAmount.y
                            pointerViewportY = blockTopInViewport() + change.position.y
                            updateTimes()
                        },
                        onDragEnd = {
                            scrollJob?.cancel()
                            scrollJob = null
                        },
                        onDragCancel = {
                            scrollJob?.cancel()
                            scrollJob = null
                        },
                    )
                }
            },
    ) {
        Text(
            text = "${clockFormatter.format(LocalTime.ofSecondOfDay(startSeconds.toLong()))} – " +
                clockFormatter.format(LocalTime.ofSecondOfDay(endSeconds.toLong())),
            style = type.monoSmall,
            color = colors.paper,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, end = 28.dp, top = 8.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = 6.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(colors.paper),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = 6.dp, y = (-6).dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(colors.paper),
        )
    }
}

/**
 * The width of the time column in the day list, measured from the labels that day actually shows.
 * A clock's width is a locale question — the Chinese 12-hour clock prefixes two full-width
 * characters — and a fixed column either clipped it or left the name floating far to the right.
 */
@Composable
private fun rememberEventTimeGutter(events: List<Event>): Dp {
    val style = Clockwise.type.monoSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = events.flatMap { listOfNotNull(eventStartLabel(it), eventEndLabel(it)) }
    return remember(labels, style, measurer, density) {
        val width = labels.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0
        with(density) { (width + 2.dp.roundToPx()).toDp() }
    }
}

@Composable
private fun eventStartLabel(event: Event): String {
    return if (event.allDay) {
        stringResource(R.string.event_all_day)
    } else {
        rememberClockFormatter().formatPaddedHour(LocalTime.ofSecondOfDay(event.start.toLong()))
    }
}

@Composable
private fun EventRow(
    event: Event,
    tags: List<Tag>,
    timeGutter: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDeleteRequested: () -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val endLabel = eventEndLabel(event)
    val gutterLabel = eventStartLabel(event)
    TimetableRow(
        modifier = modifier,
        gutterWidth = timeGutter,
        onClick = onClick,
        onLongClick = onDeleteRequested,
        gutter = {
            Column {
                Text(
                    text = gutterLabel,
                    style = type.monoSmall,
                    color = if (event.allDay) colors.inkMuted else colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (endLabel != null) {
                    Text(
                        text = endLabel,
                        style = type.monoSmall,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = event.title,
                style = type.title,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (event.isRecurring) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.series_row_label),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (event.note.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = event.note,
                style = type.bodySmall,
                color = colors.inkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            TagPills(tags = tags)
        }
    }
}

@Composable
internal fun eventTimeRangeLabel(event: Event): String? {
    if (event.allDay || !event.hasEndTime) return null
    val clockFormatter = rememberClockFormatter()
    val start = clockFormatter.format(LocalTime.ofSecondOfDay(event.start.toLong()))
    val end = clockFormatter.format(LocalTime.ofSecondOfDay(event.endTimeOfDay.toLong()))
    return when (event.endDayOffset) {
        0 -> "$start – $end"
        1 -> stringResource(R.string.event_time_range_next_day, start, end)
        else -> stringResource(
            R.string.event_time_range_days_later,
            start,
            event.endDayOffset,
            end,
        )
    }
}

/**
 * The end of an event alone: the list's time column already states the start, and the two lines
 * stack there without a dash so the digits stay on the same columns.
 */
@Composable
private fun eventEndLabel(event: Event): String? {
    if (event.allDay || !event.hasEndTime) return null
    val end = rememberClockFormatter()
        .formatPaddedHour(LocalTime.ofSecondOfDay(event.endTimeOfDay.toLong()))
    return when (event.endDayOffset) {
        0 -> end
        1 -> stringResource(R.string.event_end_time_next_day, end)
        else -> stringResource(R.string.event_end_time_days_later, event.endDayOffset, end)
    }
}

internal enum class TimeField { START, END }

/** A selectable pill: wash-filled when chosen, transparent when not. */
@Composable
private fun SegmentedChoice(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle? = null,
) {
    val colors = Clockwise.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(if (active) colors.wash else Color.Transparent)
            .selectable(
                selected = active,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = textStyle ?: Clockwise.type.label,
            color = if (active) colors.ink else colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The picker's timeline: its preferred height, capped so its sheet still fits the window. */
private fun pickerTimelineHeight(sheetMaxHeightDp: Dp): Dp = (sheetMaxHeightDp - PickerChromeHeight)
    .coerceIn(PickerHourHeight, PickerTimelineHeight)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEventDialog(
    date: LocalDate,
    allTags: List<Tag>,
    timePickerStyle: TimePickerStyle,
    snapMinutes: Int,
    dayEvents: List<Event>,
    eventTags: Map<Long, List<Tag>>,
    initialStartSeconds: Int? = null,
    initialEndSeconds: Int? = null,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        note: String,
        start: LocalTime,
        end: LocalTime,
        endDayOffset: Int,
        allDay: Boolean,
        withAlarm: Boolean,
        reminderMinutes: Int,
        tags: List<Tag>,
        repeat: RecurrenceRule,
    ) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    val (defaultStart, defaultEnd) = remember { defaultTimeRange() }
    val startInit = initialStartSeconds ?: defaultStart
    val endInit = initialEndSeconds ?: defaultEnd
    var title by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var startSeconds by rememberSaveable { mutableIntStateOf(startInit) }
    var endSeconds by rememberSaveable { mutableIntStateOf(endInit) }
    var hasEndTime by rememberSaveable { mutableStateOf(true) }
    var allDay by rememberSaveable { mutableStateOf(false) }
    var endDateEpochDay by rememberSaveable {
        mutableLongStateOf(
            date.plusDays(if (endInit <= startInit) 1 else 0).toEpochDay(),
        )
    }
    var timeField by remember { mutableStateOf<TimeField?>(null) }
    var showDayPicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var withAlarm by rememberSaveable { mutableStateOf(false) }
    var reminderMinutes by rememberSaveable { mutableIntStateOf(Event.REMINDER_OFF) }
    var selectedTagIds by rememberSaveable { mutableStateOf(longArrayOf()) }
    var repeatType by rememberSaveable { mutableIntStateOf(Event.REPEAT_NONE) }
    var repeatDayIds by rememberSaveable {
        mutableStateOf(longArrayOf(date.dayOfWeek.value.toLong()))
    }
    var repeatUntilEpochDay by rememberSaveable {
        mutableLongStateOf(date.plusDays(90).toEpochDay())
    }
    var showRepeatDatePicker by remember { mutableStateOf(false) }

    val selectedTags = allTags.filter { it.id in selectedTagIds }
    val onTagToggle: (Tag) -> Unit = { tag ->
        selectedTagIds = toggleTagSelection(selectedTagIds, tag.id)
    }
    val repeatDays = repeatDayIds.map { it.toInt() }.toSet()
    val repeatRule = RecurrenceRule(
        type = repeatType,
        days = repeatDays,
        untilEpochDay = repeatUntilEpochDay,
    )
    val (repeatPlan, recurrenceIssue) = remember(
        date.toEpochDay(),
        repeatType,
        repeatDayIds.toList(),
        repeatUntilEpochDay,
    ) {
        val plan = EventRecurrencePlanner.planOrNull(
            date = date,
            type = repeatType,
            days = repeatDays,
            untilEpochDay = repeatUntilEpochDay,
        )
        plan to EventRecurrencePlanner.issue(
            date = date,
            type = repeatType,
            days = repeatDays,
            untilEpochDay = repeatUntilEpochDay,
            requireWeekdayMatch = false,
            planned = plan,
        )
    }
    val endDayOffset = (endDateEpochDay - date.toEpochDay()).toInt().coerceAtLeast(0)
    // Validate exactly what the confirm button will submit.
    val submitStart = LocalTime.ofSecondOfDay(startSeconds.toLong())
    val submitEnd = if (hasEndTime && !allDay) {
        LocalTime.ofSecondOfDay(endSeconds.toLong())
    } else {
        submitStart
    }
    val draftIssue = EventDraftRules.issue(
        title = title,
        allDay = allDay,
        start = submitStart,
        end = submitEnd,
        endDayOffset = if (allDay || !hasEndTime) 0 else endDayOffset,
    )
    val isValid = draftIssue == null && recurrenceIssue == null
    val occurrenceCount = repeatPlan?.totalOccurrences ?: 1
    val dayFormatter = rememberDatePatternFormatter("MMMdEEEE")
    val untilDateFormatter = rememberLocalizedDateFormatter()
    val weekdayLabels = rememberWeekdayLabels()

    val sheetMaxHeight = rememberSheetMaxHeightDp()

    ClockwiseBottomSheet(onDismiss = onDismiss) {
        // Bounded height so the weighted field area resolves and the actions never leave the sheet.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .heightIn(max = sheetMaxHeight),
        ) {
            Column {
                Column(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = date.format(dayFormatter),
                        style = type.monoMeta,
                        color = colors.inkMuted,
                    )
                    Text(
                        text = stringResource(R.string.add_event),
                        style = type.title,
                        color = colors.ink,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ClockwiseTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = stringResource(R.string.event_title_label),
                        singleLine = true,
                    )
                    ClockwiseTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = stringResource(R.string.event_note_label),
                    )
                    TagPicker(
                        allTags = allTags,
                        selectedTags = selectedTags,
                        onToggle = onTagToggle,
                    )
                    EventTimingSection(
                        allDay = allDay,
                        onAllDayChange = { allDay = it },
                        startSeconds = startSeconds,
                        endSeconds = endSeconds,
                        hasEndTime = hasEndTime,
                        onHasEndTimeChange = { hasEndTime = it },
                        onTimeFieldClick = { timeField = it },
                        endDateEpochDay = endDateEpochDay,
                        onEndDateClick = { showEndDatePicker = true },
                        draftIssue = draftIssue,
                        dayFormatter = dayFormatter,
                    )
                    // Choosing on the day is a shortcut now, not the entrance fee: it opens on the
                    // times the form already holds and writes the drawn range back into them.
                    if (!allDay) {
                        QuietButton(
                            text = stringResource(R.string.select_time),
                            onClick = { showDayPicker = true },
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.repeat_rule_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            SegmentedChoice(
                                text = stringResource(R.string.repeat_none),
                                active = repeatType == Event.REPEAT_NONE,
                                onClick = { repeatType = Event.REPEAT_NONE },
                                modifier = Modifier.weight(1f),
                            )
                            SegmentedChoice(
                                text = stringResource(R.string.repeat_daily),
                                active = repeatType == Event.REPEAT_DAILY,
                                onClick = { repeatType = Event.REPEAT_DAILY },
                                modifier = Modifier.weight(1f),
                            )
                            SegmentedChoice(
                                text = stringResource(R.string.repeat_weekly),
                                active = repeatType == Event.REPEAT_WEEKLY,
                                onClick = { repeatType = Event.REPEAT_WEEKLY },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (repeatType == Event.REPEAT_WEEKLY) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                weekdayLabels.forEachIndexed { index, label ->
                                    val day = (index + 1).toLong()
                                    SegmentedChoice(
                                        text = label,
                                        active = day in repeatDayIds,
                                        onClick = {
                                            repeatDayIds = if (day in repeatDayIds) {
                                                repeatDayIds.filter { it != day }.toLongArray()
                                            } else {
                                                repeatDayIds + day
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.repeat_weekday_pick_hint),
                                style = type.bodySmall,
                                color = colors.inkMuted,
                            )
                        }
                        if (repeatType != Event.REPEAT_NONE) {
                            OutlinedButton(
                                onClick = { showRepeatDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.repeat_until_label),
                                        style = type.monoMicro,
                                        color = colors.inkMuted,
                                    )
                                    Text(
                                        text = LocalDate.ofEpochDay(repeatUntilEpochDay)
                                            .format(untilDateFormatter),
                                        style = type.monoSmall,
                                        color = colors.ink,
                                    )
                                }
                            }
                            when (recurrenceIssue) {
                                RecurrenceDraftIssue.UNTIL_INVALID -> Text(
                                    text = stringResource(R.string.repeat_until_invalid),
                                    color = colors.signal,
                                    style = type.bodySmall,
                                )

                                RecurrenceDraftIssue.TOO_MANY_OCCURRENCES -> Text(
                                    text = stringResource(
                                        R.string.recurrence_too_large,
                                        MAX_OCCURRENCES_PER_SERIES,
                                    ),
                                    color = colors.signal,
                                    style = type.bodySmall,
                                )

                                else -> Text(
                                    text = stringResource(
                                        R.string.series_size_info,
                                        occurrenceCount,
                                    ),
                                    style = type.bodySmall,
                                    color = colors.inkMuted,
                                )
                            }
                        }
                    }
                    EventAlarmSection(
                        allDay = allDay,
                        reminderMinutes = reminderMinutes,
                        onReminderChange = { reminderMinutes = it },
                        withAlarm = withAlarm,
                        onWithAlarmChange = { withAlarm = it },
                    )
                }
                Rule()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuietButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                    )
                    InkButton(
                        text = stringResource(R.string.add_event),
                        onClick = {
                            val startTime = LocalTime.ofSecondOfDay(startSeconds.toLong())
                            onSave(
                                title.trim(),
                                note.trim(),
                                startTime,
                                if (hasEndTime && !allDay) {
                                    LocalTime.ofSecondOfDay(endSeconds.toLong())
                                } else {
                                    startTime
                                },
                                if (allDay || !hasEndTime) 0 else endDayOffset,
                                allDay,
                                withAlarm && !allDay,
                                if (allDay) Event.REMINDER_OFF else reminderMinutes,
                                selectedTags,
                                repeatRule,
                            )
                        },
                        enabled = isValid,
                    )
                }
            }
        }
    }

    if (showRepeatDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = repeatUntilEpochDay * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showRepeatDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            repeatUntilEpochDay = millis / 86_400_000L
                        }
                        showRepeatDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepeatDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showEndDatePicker) {
        val endDatePickerState = rememberDatePickerState(
            initialSelectedDateMillis = endDateEpochDay * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endDatePickerState.selectedDateMillis?.let { millis ->
                            val picked = millis / 86_400_000L
                            if (picked >= date.toEpochDay()) {
                                endDateEpochDay = picked.coerceAtMost(
                                    date.toEpochDay() + Event.MAX_EVENT_DAY_SPAN,
                                )
                            }
                        }
                        showEndDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = endDatePickerState)
        }
    }

    timeField?.let { field ->
        TimePickerDialog(
            initialSecondsOfDay = if (field == TimeField.START) startSeconds else endSeconds,
            style = timePickerStyle,
            onDismiss = { timeField = null },
            onConfirm = { picked ->
                if (field == TimeField.START) startSeconds = picked else endSeconds = picked
                timeField = null
            },
        )
    }

    if (showDayPicker) {
        TimeRangePickerDialog(
            date = date,
            events = dayEvents,
            eventTags = eventTags,
            snapMinutes = snapMinutes,
            // The picker needs a range to draw: an end that was never set still opens one step in.
            initialTimes = startSeconds to
                endSeconds.coerceAtLeast(startSeconds + MinEventDurationSeconds),
            onDismiss = { showDayPicker = false },
            onConfirm = { start, end ->
                startSeconds = start
                endSeconds = end
                showDayPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditEventDialog(
    event: Event,
    allTags: List<Tag>,
    timePickerStyle: TimePickerStyle,
    initialTags: List<Tag>,
    initialWithAlarm: Boolean,
    onDismiss: () -> Unit,
    onDeleteRequested: () -> Unit,
    onSave: (
        title: String,
        note: String,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        endDayOffset: Int,
        allDay: Boolean,
        withAlarm: Boolean,
        reminderMinutes: Int,
        tags: List<Tag>,
        scope: EventSeriesScope,
    ) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    var title by rememberSaveable(event.id) { mutableStateOf(event.title) }
    var note by rememberSaveable(event.id) { mutableStateOf(event.note) }
    var dateEpochDay by rememberSaveable(event.id) { mutableLongStateOf(event.date) }
    var startSeconds by rememberSaveable(event.id) { mutableIntStateOf(event.start) }
    var endSeconds by rememberSaveable(event.id) { mutableIntStateOf(event.endTimeOfDay) }
    var endDateEpochDay by rememberSaveable(event.id) {
        mutableLongStateOf(event.endDateEpochDay)
    }
    var hasEndTime by rememberSaveable(event.id) { mutableStateOf(event.hasEndTime) }
    var allDay by rememberSaveable(event.id) { mutableStateOf(event.allDay) }
    var withAlarm by rememberSaveable(event.id) { mutableStateOf(initialWithAlarm) }
    var reminderMinutes by rememberSaveable(event.id) {
        mutableIntStateOf(event.reminderMinutes)
    }
    var selectedTagIds by rememberSaveable(event.id) {
        mutableStateOf(initialTags.map { it.id }.toLongArray())
    }
    var scope by rememberSaveable(event.id) {
        mutableStateOf(EventSeriesScope.THIS_EVENT)
    }
    var timeField by remember { mutableStateOf<TimeField?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val isSeries = event.seriesId != 0L
    val selectedTags = allTags.filter { it.id in selectedTagIds }
    val onTagToggle: (Tag) -> Unit = { tag ->
        selectedTagIds = toggleTagSelection(selectedTagIds, tag.id)
    }
    val endDayOffset = (endDateEpochDay - dateEpochDay).toInt().coerceAtLeast(0)
    // Validate exactly what the confirm button will submit.
    val submitStart = LocalTime.ofSecondOfDay(startSeconds.toLong())
    val submitEnd = if (hasEndTime && !allDay) {
        LocalTime.ofSecondOfDay(endSeconds.toLong())
    } else {
        submitStart
    }
    val draftIssue = EventDraftRules.issue(
        title = title,
        allDay = allDay,
        start = submitStart,
        end = submitEnd,
        endDayOffset = if (allDay || !hasEndTime) 0 else endDayOffset,
    )
    val isValid = draftIssue == null
    val dayFormatter = rememberDatePatternFormatter("MMMdEEEE")

    val sheetMaxHeight = rememberSheetMaxHeightDp()

    ClockwiseBottomSheet(onDismiss = onDismiss) {
        // Bounded height so the weighted field area resolves and the actions never leave the sheet.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .heightIn(max = sheetMaxHeight),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.edit_event),
                    style = type.title,
                    color = colors.ink,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        enabled = scope != EventSeriesScope.ENTIRE_SERIES,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.event_date_label),
                                style = type.monoMicro,
                                color = colors.inkMuted,
                            )
                            Text(
                                text = LocalDate.ofEpochDay(dateEpochDay).format(dayFormatter),
                                style = type.monoSmall,
                                color = colors.ink,
                            )
                        }
                    }
                    ClockwiseTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = stringResource(R.string.event_title_label),
                        singleLine = true,
                    )
                    EventTimingSection(
                        allDay = allDay,
                        onAllDayChange = { allDay = it },
                        startSeconds = startSeconds,
                        endSeconds = endSeconds,
                        hasEndTime = hasEndTime,
                        onHasEndTimeChange = { hasEndTime = it },
                        onTimeFieldClick = { timeField = it },
                        endDateEpochDay = endDateEpochDay,
                        onEndDateClick = { showEndDatePicker = true },
                        draftIssue = draftIssue,
                        dayFormatter = dayFormatter,
                    )
                    ClockwiseTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = stringResource(R.string.event_note_label),
                    )
                    TagPicker(
                        allTags = allTags,
                        selectedTags = selectedTags,
                        onToggle = onTagToggle,
                    )
                    EventAlarmSection(
                        allDay = allDay,
                        reminderMinutes = reminderMinutes,
                        onReminderChange = { reminderMinutes = it },
                        withAlarm = withAlarm,
                        onWithAlarmChange = { withAlarm = it },
                    )
                    if (isSeries) {
                        Rule()
                        Text(
                            text = stringResource(R.string.apply_scope_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                        )
                        ScopeSelector(scope = scope, onScopeChange = { scope = it })
                        when (scope) {
                            EventSeriesScope.ENTIRE_SERIES -> Text(
                                text = stringResource(R.string.scope_all_series_helper),
                                style = type.bodySmall,
                                color = colors.inkMuted,
                            )

                            EventSeriesScope.THIS_AND_SUBSEQUENT ->
                                if (dateEpochDay != event.date) {
                                    Text(
                                        text = stringResource(
                                            R.string.scope_subsequent_date_helper,
                                        ),
                                        style = type.bodySmall,
                                        color = colors.inkMuted,
                                    )
                                }

                            EventSeriesScope.THIS_EVENT -> Unit
                        }
                    }
                }
                Rule()
                // Delete is a verb the editor owns, not a gesture to be discovered. It wraps onto
                // its own line rather than clipping when the three pills outgrow the sheet.
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DangerButton(
                        text = stringResource(R.string.delete),
                        onClick = onDeleteRequested,
                    )
                    QuietButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                    )
                    InkButton(
                        text = stringResource(R.string.save),
                        onClick = {
                            val startTime = LocalTime.ofSecondOfDay(startSeconds.toLong())
                            onSave(
                                title.trim(),
                                note.trim(),
                                LocalDate.ofEpochDay(dateEpochDay),
                                startTime,
                                if (hasEndTime && !allDay) {
                                    LocalTime.ofSecondOfDay(endSeconds.toLong())
                                } else {
                                    startTime
                                },
                                if (allDay || !hasEndTime) 0 else endDayOffset,
                                allDay,
                                withAlarm && !allDay,
                                if (allDay) Event.REMINDER_OFF else reminderMinutes,
                                selectedTags,
                                scope,
                            )
                        },
                        enabled = isValid,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateEpochDay * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = millis / 86_400_000L
                            dateEpochDay = picked
                            endDateEpochDay = endDateEpochDay.coerceIn(
                                picked,
                                picked + Event.MAX_EVENT_DAY_SPAN,
                            )
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showEndDatePicker) {
        val endDatePickerState = rememberDatePickerState(
            initialSelectedDateMillis = endDateEpochDay * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        endDatePickerState.selectedDateMillis?.let { millis ->
                            val picked = millis / 86_400_000L
                            if (picked >= dateEpochDay) {
                                endDateEpochDay = picked.coerceAtMost(
                                    dateEpochDay + Event.MAX_EVENT_DAY_SPAN,
                                )
                            }
                        }
                        showEndDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            DatePicker(state = endDatePickerState)
        }
    }

    timeField?.let { field ->
        TimePickerDialog(
            initialSecondsOfDay = if (field == TimeField.START) startSeconds else endSeconds,
            style = timePickerStyle,
            onDismiss = { timeField = null },
            onConfirm = { picked ->
                if (field == TimeField.START) startSeconds = picked else endSeconds = picked
                timeField = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderPicker(
    reminderMinutes: Int,
    onReminderChange: (Int) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    var showCustomDialog by rememberSaveable { mutableStateOf(false) }
    val isCustom = reminderMinutes > 0 && reminderMinutes !in Event.REMINDER_MINUTE_OPTIONS
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.event_reminder_label),
            style = MaterialTheme.typography.titleSmall,
            color = colors.ink,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SegmentedChoice(
                text = stringResource(R.string.reminder_off),
                active = reminderMinutes == Event.REMINDER_OFF,
                onClick = { onReminderChange(Event.REMINDER_OFF) },
            )
            Event.REMINDER_MINUTE_OPTIONS.forEach { minutes ->
                SegmentedChoice(
                    text = stringResource(R.string.reminder_minutes_before, minutes),
                    active = reminderMinutes == minutes,
                    onClick = { onReminderChange(minutes) },
                )
            }
            SegmentedChoice(
                text = if (isCustom) {
                    stringResource(R.string.reminder_minutes_before, reminderMinutes)
                } else {
                    stringResource(R.string.reminder_custom)
                },
                active = isCustom,
                onClick = { showCustomDialog = true },
            )
        }
        if (reminderMinutes > 0) {
            Text(
                text = stringResource(R.string.event_reminder_helper),
                style = type.bodySmall,
                color = colors.inkMuted,
            )
        }
    }
    if (showCustomDialog) {
        ReminderCustomDialog(
            initialMinutes = reminderMinutes.takeIf { isCustom },
            onDismiss = { showCustomDialog = false },
            onConfirm = { minutes ->
                onReminderChange(minutes)
                showCustomDialog = false
            },
        )
    }
}

@Composable
private fun ReminderCustomDialog(
    initialMinutes: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    var text by rememberSaveable { mutableStateOf(initialMinutes?.toString().orEmpty()) }
    val minutes = text.toIntOrNull()
    val valid = minutes != null &&
        minutes in Event.MIN_REMINDER_MINUTES..Event.MAX_REMINDER_MINUTES
    ClockwiseBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.reminder_custom_title),
                style = type.title,
                color = colors.ink,
            )
            ClockwiseTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it in '0'..'9' }.take(5) },
                label = stringResource(R.string.reminder_custom_minutes_label),
                supportingText = if (text.isNotEmpty() && !valid) {
                    stringResource(
                        R.string.reminder_custom_invalid,
                        Event.MIN_REMINDER_MINUTES,
                        Event.MAX_REMINDER_MINUTES,
                    )
                } else {
                    stringResource(
                        R.string.reminder_custom_helper,
                        Event.MIN_REMINDER_MINUTES,
                        Event.MAX_REMINDER_MINUTES,
                    )
                },
                isError = text.isNotEmpty() && !valid,
                singleLine = true,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuietButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                )
                InkButton(
                    text = stringResource(R.string.ok),
                    onClick = { minutes?.let(onConfirm) },
                    enabled = valid,
                )
            }
        }
    }
}

@Composable
private fun ScopeSelector(
    scope: EventSeriesScope,
    onScopeChange: (EventSeriesScope) -> Unit,
) {
    val colors = Clockwise.colors
    val type = Clockwise.type
    Column {
        EventSeriesScope.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onScopeChange(option) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = scope == option,
                    onClick = { onScopeChange(option) },
                )
                Text(
                    text = stringResource(option.labelRes()),
                    style = type.body,
                    color = colors.ink,
                )
            }
        }
    }
}

private fun EventSeriesScope.labelRes(): Int = when (this) {
    EventSeriesScope.THIS_EVENT -> R.string.scope_this_event
    EventSeriesScope.THIS_AND_SUBSEQUENT -> R.string.scope_this_and_subsequent
    EventSeriesScope.ENTIRE_SERIES -> R.string.scope_entire_series
}

