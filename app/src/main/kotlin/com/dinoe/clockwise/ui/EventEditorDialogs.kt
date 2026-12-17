package com.dinoe.clockwise.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dinoe.clockwise.R
import com.dinoe.clockwise.ai.EventRecurrencePlanner
import com.dinoe.clockwise.ai.RecurrenceDraftIssue
import com.dinoe.clockwise.data.Event
import com.dinoe.clockwise.data.EventDraftRules
import com.dinoe.clockwise.data.MAX_OCCURRENCES_PER_SERIES
import com.dinoe.clockwise.data.RecurrenceRule
import com.dinoe.clockwise.data.Tag
import com.dinoe.clockwise.ui.design.Clockwise
import com.dinoe.clockwise.ui.design.ClockwiseBottomSheet
import com.dinoe.clockwise.ui.design.ClockwiseTextField
import com.dinoe.clockwise.ui.design.DangerButton
import com.dinoe.clockwise.ui.design.InkButton
import com.dinoe.clockwise.ui.design.QuietButton
import com.dinoe.clockwise.ui.design.Rule
import java.time.LocalDate
import java.time.LocalTime

/** The picker shows a wider slice of the day than the day view, so it uses a tighter hour. */
private val PickerHourHeight = 64.dp

/** The time picker's preferred slice of the day, and the chrome above and below it. */
private val PickerTimelineHeight = 320.dp
private val PickerChromeHeight = 200.dp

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

/** The picker's timeline: its preferred height, capped so its sheet still fits the window. */
private fun pickerTimelineHeight(sheetMaxHeightDp: Dp): Dp = (sheetMaxHeightDp - PickerChromeHeight)
    .coerceIn(PickerHourHeight, PickerTimelineHeight)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddEventDialog(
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
internal fun EditEventDialog(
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
