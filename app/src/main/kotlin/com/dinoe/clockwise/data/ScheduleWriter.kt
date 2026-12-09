package com.dinoe.clockwise.data

import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random

data class AlarmCreation(
    val alarm: Alarm,
    val scheduleResult: ScheduleResult,
) {
    val scheduled: Boolean get() = scheduleResult is ScheduleResult.Scheduled
}

data class EventCreation(
    val events: List<Event>,
    val alarms: List<AlarmCreation>,
)

/**
 * One event creation request; the fields match the [ScheduleWriter.addEvent] parameters. Batching
 * several requests through [ScheduleWriter.addEvents] commits them in one transaction instead of
 * one transaction per event, which matters most for imports of large calendars.
 */
data class EventRequest(
    val title: String,
    val note: String,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val withAlarm: Boolean,
    val tags: List<Tag> = emptyList(),
    val repeat: RecurrenceRule = RecurrenceRule(Event.REPEAT_NONE),
    val reminderMinutes: Int = Event.REMINDER_OFF,
    val endDayOffset: Int = 0,
    val allDay: Boolean = false,
)

/** Per-request result of [ScheduleWriter.addEvents]: the row was committed, or why it was skipped. */
sealed interface EventBatchOutcome {
    data class Created(val creation: EventCreation) : EventBatchOutcome

    data class Skipped(val error: Exception) : EventBatchOutcome
}

data class EventMutation(
    val affectedEvents: Int = 0,
    val alarmsChanged: Int = 0,
    val scheduledAlarms: Int = 0,
    val unscheduledAlarms: Int = 0,
    val deletedAlarms: Int = 0,
) {
    operator fun plus(other: EventMutation): EventMutation = EventMutation(
        affectedEvents = affectedEvents + other.affectedEvents,
        alarmsChanged = alarmsChanged + other.alarmsChanged,
        scheduledAlarms = scheduledAlarms + other.scheduledAlarms,
        unscheduledAlarms = unscheduledAlarms + other.unscheduledAlarms,
        deletedAlarms = deletedAlarms + other.deletedAlarms,
    )
}

enum class ScheduleLimit {
    OCCURRENCES,
    ACTIVE_ALARMS,
}

/** How many of a batch of alarms got a system alarm, and how many were disabled instead. */
data class FinalizeSummary(
    val scheduled: Int,
    val unscheduled: Int,
)

class ScheduleLimitException(
    val kind: ScheduleLimit,
    val requested: Int,
    val maximum: Int,
) : Exception("Schedule limit exceeded: $kind ($requested > $maximum)")

/**
 * A chance to react to a committed schedule change.
 *
 * The only implementation redraws the home-screen widget. It is a port rather than a direct call so
 * this class stays free of Android: the JVM tests construct a writer with no context at all.
 */
interface WidgetRefreshPort {
    fun onScheduleChanged()

    companion object {
        /** For callers that have no widget: tests, and any future caller outside the app graph. */
        val None: WidgetRefreshPort = object : WidgetRefreshPort {
            override fun onScheduleChanged() = Unit
        }
    }
}

/**
 * Single place that turns a validated alarm/event request into Room rows and scheduled alarms.
 * All multi-row persistence is transactional. AlarmManager side effects are applied after the
 * database commit so a rolled-back transaction cannot leave orphaned system alarms.
 *
 * Everything Android arrives through injected interfaces — Room DAOs, a [TransactionRunner] and
 * the two scheduler ports — so the transactional invariants are testable on the JVM.
 */
class ScheduleWriter(
    private val eventDao: EventDao,
    private val alarmDao: AlarmDao,
    private val tagDao: TagDao,
    private val transactions: TransactionRunner,
    private val alarms: AlarmSchedulerPort,
    private val reminders: ReminderSchedulerPort,
    private val widget: WidgetRefreshPort = WidgetRefreshPort.None,
) {
    private suspend fun <R> withTransaction(block: suspend () -> R): R =
        transactions.withTransaction(block)

    suspend fun addAlarm(
        time: Int,
        fireDate: Long? = null,
        eventId: Long? = null,
        name: String = "",
        note: String = "",
        enabled: Boolean = true,
        oneTime: Boolean = false,
        tags: List<Tag> = emptyList(),
        ringtone: String = Alarm.DEFAULT_RINGTONE,
    ): AlarmCreation {
        require(time in 0..86_399) { "Invalid time of day: $time" }
        val selectedTags = tags.take(MAX_TAGS_PER_ITEM)
        val alarm = transactions.withTransaction {
            if (enabled) ensureAlarmCapacity(1)
            val id = alarmDao.insert(
                Alarm(
                    time = time,
                    fireDate = fireDate,
                    eventId = eventId,
                    name = name,
                    note = note,
                    enabled = enabled,
                    oneTime = oneTime,
                    ringtone = ringtone,
                ),
            )
            if (selectedTags.isNotEmpty()) {
                tagDao.insertAlarmTags(selectedTags.map { AlarmTagCrossRef(id, it.id) })
            }
            Alarm(
                id = id,
                time = time,
                fireDate = fireDate,
                eventId = eventId,
                name = name,
                note = note,
                enabled = enabled,
                oneTime = oneTime,
                ringtone = ringtone,
            )
        }
        return finalizeAlarm(alarm)
    }

    /**
     * Creates several plain alarms that share one stack id, so the alarm list shows them as a
     * single expandable card. The fields that are not per-time (name, note, one-time, tags) are
     * shared by every alarm in the stack.
     */
    suspend fun addAlarmStack(
        times: List<Int>,
        name: String = "",
        note: String = "",
        enabled: Boolean = true,
        oneTime: Boolean = false,
        tags: List<Tag> = emptyList(),
        ringtone: String = Alarm.DEFAULT_RINGTONE,
    ): List<AlarmCreation> {
        require(times.size >= 2) { "An alarm stack needs at least two times" }
        require(times.all { it in 0..86_399 }) { "Invalid time of day: $times" }
        val orderedTimes = times.distinct().sorted()
        require(orderedTimes.size == times.size) { "Alarm stack times must be unique" }
        val selectedTags = tags.take(MAX_TAGS_PER_ITEM)
        val stackId = Random.nextLong(1, Long.MAX_VALUE)
        val persisted = transactions.withTransaction {
            if (enabled) ensureAlarmCapacity(orderedTimes.size)
            val drafts = orderedTimes.map { time ->
                Alarm(
                    time = time,
                    name = name,
                    note = note,
                    enabled = enabled,
                    oneTime = oneTime,
                    stackId = stackId,
                    ringtone = ringtone,
                )
            }
            val ids = alarmDao.insertAll(drafts)
            val alarms = drafts.mapIndexed { index, alarm -> alarm.copy(id = ids[index]) }
            if (selectedTags.isNotEmpty()) {
                alarms.forEach { alarm ->
                    tagDao.insertAlarmTags(
                        selectedTags.map { AlarmTagCrossRef(alarm.id, it.id) },
                    )
                }
            }
            alarms
        }
        return persisted.map { alarm -> finalizeAlarm(alarm) }
    }

    suspend fun addEvent(
        title: String,
        note: String,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        withAlarm: Boolean,
        tags: List<Tag>,
        repeat: RecurrenceRule = RecurrenceRule(Event.REPEAT_NONE),
        reminderMinutes: Int = Event.REMINDER_OFF,
        endDayOffset: Int = 0,
        allDay: Boolean = false,
    ): EventCreation {
        val outcome = addEvents(
            listOf(
                EventRequest(
                    title = title,
                    note = note,
                    date = date,
                    start = start,
                    end = end,
                    withAlarm = withAlarm,
                    tags = tags,
                    repeat = repeat,
                    reminderMinutes = reminderMinutes,
                    endDayOffset = endDayOffset,
                    allDay = allDay,
                ),
            ),
        )
        return when (val single = outcome.single()) {
            is EventBatchOutcome.Created -> single.creation
            is EventBatchOutcome.Skipped -> throw single.error
        }
    }

    /**
     * Creates every request in ONE transaction, so importing many events costs one commit
     * instead of one per event, and the widget is told once instead of once per event. The batch
     * keeps the partial-commit rule of the per-event path: a request that fails validation or
     * hits a scheduling limit is skipped, and the requests before it stay committed. Alarm
     * finalization and reminder scheduling run after the commit, in the order the per-event
     * path applied them.
     */
    suspend fun addEvents(requests: List<EventRequest>): List<EventBatchOutcome> {
        if (requests.isEmpty()) return emptyList()
        val outcomes = arrayOfNulls<EventBatchOutcome>(requests.size)
        /** Rows persisted for one request; alarm results are only known after the commit. */
        class PersistedRequest(val events: List<Event>, val alarmDrafts: List<Alarm>)
        val persisted = mutableListOf<Pair<Int, PersistedRequest>>()
        transactions.withTransaction {
            requests.forEachIndexed { index, request ->
                val plan = try {
                    prepareEvent(request)
                } catch (error: Exception) {
                    if (error is IllegalArgumentException || error is ScheduleLimitException) {
                        outcomes[index] = EventBatchOutcome.Skipped(error)
                        null
                    } else {
                        throw error
                    }
                } ?: return@forEachIndexed
                if (plan.alarmRequested) ensureAlarmCapacity(plan.occurrenceCount)
                val occurrences = if (!plan.repeated) {
                    val eventId = eventDao.insert(plan.baseEvent)
                    listOf(plan.baseEvent.copy(id = eventId))
                } else {
                    val sourceId = eventDao.insert(plan.baseEvent)
                    val source = plan.baseEvent.copy(id = sourceId, seriesId = sourceId)
                    eventDao.update(source)
                    val following = plan.followingDates.mapIndexed { occurrenceIndex, occurrenceDate ->
                        plan.baseEvent.copy(
                            date = occurrenceDate.toEpochDay(),
                            seriesId = sourceId,
                            occurrenceIndex = occurrenceIndex + 1,
                        )
                    }
                    val followingIds = eventDao.insertAll(following)
                    listOf(source) + following.mapIndexed { occurrenceIndex, event ->
                        event.copy(id = followingIds[occurrenceIndex])
                    }
                }
                if (plan.selectedTags.isNotEmpty()) {
                    tagDao.insertEventTags(
                        eventTagRefs(occurrences.map { it.id }, plan.selectedTags),
                    )
                }
                val alarmDrafts = if (plan.alarmRequested) {
                    val drafts = occurrences.map { occurrence ->
                        Alarm(
                            time = occurrence.start,
                            fireDate = occurrence.date,
                            eventId = occurrence.id,
                            name = plan.baseEvent.title,
                            note = plan.baseEvent.note,
                        )
                    }
                    val alarmIds = alarmDao.insertAll(drafts)
                    val created = drafts.mapIndexed { draftIndex, alarm ->
                        alarm.copy(id = alarmIds[draftIndex])
                    }
                    if (plan.selectedTags.isNotEmpty()) {
                        tagDao.insertAlarmTags(
                            alarmTagRefs(created.map { it.id }, plan.selectedTags),
                        )
                    }
                    created
                } else {
                    emptyList()
                }
                persisted += index to PersistedRequest(occurrences, alarmDrafts)
            }
        }

        persisted.forEach { (index, rows) ->
            outcomes[index] = EventBatchOutcome.Created(
                EventCreation(
                    events = rows.events,
                    alarms = rows.alarmDrafts.map { alarm -> finalizeAlarm(alarm) },
                ),
            )
            rows.events.forEach { event -> reminders.schedule(event) }
        }
        // Creating an event is the commonest way the agenda changes, and it happens from the
        // calendar editor, the AI proposal path and .ics import alike. The rows are committed, so
        // the widget's copy is stale from here on. One refresh covers the whole batch.
        if (persisted.isNotEmpty()) widget.onScheduleChanged()
        return outcomes.map { outcome -> checkNotNull(outcome) }
    }

    private class EventPlan(
        val baseEvent: Event,
        val followingDates: List<LocalDate>,
        val repeated: Boolean,
        val selectedTags: List<Tag>,
        val alarmRequested: Boolean,
        val occurrenceCount: Int,
    )

    /** Validates and plans one request without touching the database; throws when it is invalid. */
    private fun prepareEvent(request: EventRequest): EventPlan {
        // Last line of defense: every caller validates drafts through EventDraftRules, so a draft
        // that reaches the writer unchecked must not reach the database either.
        val draftIssue = EventDraftRules.issue(
            title = request.title,
            allDay = request.allDay,
            start = request.start,
            end = request.end,
            endDayOffset = request.endDayOffset,
        )
        if (draftIssue != null) {
            throw IllegalArgumentException("Invalid event draft: $draftIssue")
        }
        val alarmRequested = request.withAlarm && !request.allDay
        val effectiveReminder = if (request.allDay) Event.REMINDER_OFF else request.reminderMinutes
        if (!isValidReminder(effectiveReminder)) {
            throw IllegalArgumentException("Invalid reminder: ${request.reminderMinutes}")
        }
        val startSeconds = if (request.allDay) 0 else request.start.toSecondOfDay()
        val endSeconds = if (request.allDay) {
            0
        } else {
            request.end.toSecondOfDay() + request.endDayOffset * Event.SECONDS_PER_DAY
        }
        val selectedTags = request.tags.take(MAX_TAGS_PER_ITEM)
        val repeatPlan = planRecurrence(request.date, request.repeat)
        if (repeatPlan.limitReached) {
            throw ScheduleLimitException(
                kind = ScheduleLimit.OCCURRENCES,
                requested = MAX_OCCURRENCES_PER_SERIES + 1,
                maximum = MAX_OCCURRENCES_PER_SERIES,
            )
        }
        val repeatDays = if (request.repeat.type == Event.REPEAT_WEEKLY) {
            request.repeat.days.sorted().joinToString(",")
        } else {
            ""
        }
        val baseEvent = Event(
            title = request.title,
            note = request.note,
            date = request.date.toEpochDay(),
            start = startSeconds,
            end = endSeconds,
            repeatType = request.repeat.type,
            repeatDays = repeatDays,
            reminderMinutes = effectiveReminder,
            allDay = request.allDay,
        )
        return EventPlan(
            baseEvent = baseEvent,
            followingDates = repeatPlan.dates,
            repeated = request.repeat.type != Event.REPEAT_NONE,
            selectedTags = selectedTags,
            alarmRequested = alarmRequested,
            occurrenceCount = 1 + repeatPlan.dates.size,
        )
    }

    suspend fun updateAlarm(
        alarm: Alarm,
        time: Int,
        fireDate: Long?,
        name: String,
        note: String,
        enabled: Boolean,
        oneTime: Boolean = alarm.oneTime,
        tags: List<Tag>,
        ringtone: String = alarm.ringtone,
    ): AlarmCreation {
        require(time in 0..86_399) { "Invalid time of day: $time" }
        val selectedTags = tags.take(MAX_TAGS_PER_ITEM)
        val updated = transactions.withTransaction {
            if (enabled && !alarm.enabled) ensureAlarmCapacity(1)
            val row = alarm.copy(
                time = time,
                fireDate = fireDate,
                name = name,
                note = note,
                enabled = enabled,
                oneTime = oneTime,
                ringtone = ringtone,
                // Editing the alarm invalidates any pending snooze for the old settings.
                snoozedUntil = null,
            )
            alarmDao.update(row)
            // A stack rings with one shared sound, so the changed ringtone applies to every
            // member. Only the edited row loses its snooze; siblings keep theirs.
            alarm.stackId?.let { stackId -> alarmDao.setStackRingtone(stackId, ringtone) }
            tagDao.clearAlarmTags(alarm.id)
            if (selectedTags.isNotEmpty()) {
                tagDao.insertAlarmTags(selectedTags.map { AlarmTagCrossRef(alarm.id, it.id) })
            }
            row
        }
        return finalizeAlarm(updated)
    }

    /**
     * Changes only the sound, so editing an auto-created alarm's ringtone does not touch its
     * time, name, snooze, or event link. A stack still shares one ringtone.
     */
    suspend fun updateAlarmRingtone(alarm: Alarm, ringtone: String) {
        transactions.withTransaction {
            alarmDao.update(alarm.copy(ringtone = ringtone))
            alarm.stackId?.let { stackId -> alarmDao.setStackRingtone(stackId, ringtone) }
        }
    }

    suspend fun setAlarmEnabled(alarm: Alarm, enabled: Boolean): AlarmCreation {
        val updated = transactions.withTransaction {
            if (enabled && !alarm.enabled) ensureAlarmCapacity(1)
            val row = alarm.copy(enabled = enabled, snoozedUntil = null)
            alarmDao.update(row)
            row
        }
        return finalizeAlarm(updated)
    }

    suspend fun deleteAlarm(alarm: Alarm) {
        deleteAlarms(listOf(alarm))
    }

    suspend fun deleteAlarms(toDelete: List<Alarm>) {
        if (toDelete.isEmpty()) return
        transactions.withTransaction {
            tagDao.clearAlarmTagsByIds(toDelete.map { it.id })
            alarmDao.deleteByIds(toDelete.map { it.id })
        }
        toDelete.forEach { alarms.cancel(it) }
    }

    suspend fun updateEventScoped(
        event: Event,
        scope: EventScope,
        title: String,
        note: String,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        withAlarm: Boolean,
        tags: List<Tag>,
        reminderMinutes: Int? = null,
        endDayOffset: Int = event.endDayOffset,
        allDay: Boolean = event.allDay,
    ): EventMutation {
        require(endDayOffset in 0..Event.MAX_EVENT_DAY_SPAN) {
            "Event end day offset is out of range"
        }
        require(allDay || endDayOffset > 0 || start <= end) {
            "Event end must not be before its start"
        }
        if (reminderMinutes != null) {
            require(isValidReminder(reminderMinutes)) { "Invalid reminder: $reminderMinutes" }
        }
        // Every covered occurrence moves by the same number of days, so the whole series edit is
        // one relative date update.
        val dateShift = if (scope == EventScope.ENTIRE_SERIES) {
            0L
        } else {
            date.toEpochDay() - event.date
        }
        val effects = mutableListOf<SchedulerEffect>()
        return applyMutationMutation(effects) {
            syncEvents(
                targets = scopeTargets(event, scope),
                dateShift = dateShift,
                title = title,
                note = note,
                start = start,
                end = end,
                withAlarm = withAlarm,
                tags = tags,
                reminderMinutes = reminderMinutes,
                endDayOffset = endDayOffset,
                allDay = allDay,
                effects = effects,
            )
        }
    }

    suspend fun deleteEventScoped(
        event: Event,
        scope: EventScope,
        deleteAlarms: Boolean,
    ): EventMutation {
        val effects = mutableListOf<SchedulerEffect>()
        return applyMutationMutation(effects) {
            val targets = scopeTargets(event, scope)
            if (targets.isEmpty()) return@applyMutationMutation EventMutation()
            val ids = targets.map { it.id }
            val linkedAlarms = linkedAlarmsByEventId(ids)
            val linked = targets.mapNotNull { linkedAlarms[it.id] }
            if (deleteAlarms) {
                if (linked.isNotEmpty()) {
                    tagDao.clearAlarmTagsByIds(linked.map { it.id })
                    alarmDao.deleteByIds(linked.map { it.id })
                }
            } else if (linked.isNotEmpty()) {
                // Keep the alarms as standalone alarms rather than orphans pointing at a deleted
                // event.
                alarmDao.detachFromEvents(linked.map { it.id })
            }
            tagDao.clearEventTagsByIds(ids)
            eventDao.deleteByIds(ids)
            targets.forEach { target ->
                effects += SchedulerEffect.CancelReminder(target)
                if (deleteAlarms) {
                    linkedAlarms[target.id]?.let { alarm ->
                        effects += SchedulerEffect.Cancel(alarm)
                    }
                }
            }
            EventMutation(
                affectedEvents = targets.size,
                deletedAlarms = if (deleteAlarms) linked.size else 0,
            )
        }
    }

    /**
     * Cleans alarms whose linked event no longer exists. This is a safety net for databases
     * written by older versions; normal deletes detach or remove their alarms in the same
     * transaction.
     */
    suspend fun repairOrphanedAlarms(): Int {
        val orphaned = alarmDao.getOrphanedEventAlarms()
        if (orphaned.isEmpty()) return 0
        orphaned.forEach { alarm ->
            alarms.cancel(alarm)
            tagDao.clearAlarmTags(alarm.id)
        }
        return transactions.withTransaction {
            alarmDao.deleteOrphanedEventAlarms()
        }
    }

    /**
     * Finalizes a batch of alarms with the single-alarm rule below. Used after a full-table
     * replace (backup import) so the disable-on-failure rule cannot drift between callers.
     */
    suspend fun finalizeAll(alarms: List<Alarm>): FinalizeSummary {
        var scheduled = 0
        var unscheduled = 0
        alarms.filter { it.enabled }.forEach { alarm ->
            if (finalizeAlarm(alarm).scheduled) scheduled++ else unscheduled++
        }
        // Backup import writes events around this class and only re-finalizes alarms afterwards,
        // so this call is what tells the widget the schedule it was showing may be gone.
        widget.onScheduleChanged()
        return FinalizeSummary(scheduled = scheduled, unscheduled = unscheduled)
    }

    /**
     * Persists a snooze for a ringing alarm before the ringing service goes away, so a process
     * restart or reboot restores the snoozed firing time. Returns null when the row no longer
     * exists, leaving the caller free to schedule a snooze without a row.
     */
    suspend fun persistSnooze(
        alarmId: Long,
        minutes: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): ScheduleResult? {
        val alarm = alarmDao.getById(alarmId) ?: return null
        val snoozed = alarm.copy(
            enabled = true,
            snoozedUntil = nowMillis + minutes * 60_000L,
        )
        alarmDao.update(snoozed)
        val result = alarms.scheduleSnooze(snoozed, minutes, nowMillis)
        if (result !is ScheduleResult.Scheduled) {
            // Do not leave an enabled row whose snooze has no system alarm behind it.
            alarmDao.update(snoozed.copy(enabled = false, snoozedUntil = null))
        }
        return result
    }

    private suspend fun finalizeAlarm(alarm: Alarm): AlarmCreation {
        if (!alarm.enabled) {
            alarms.cancel(alarm)
            return AlarmCreation(alarm, ScheduleResult.Disabled)
        }
        val result = alarms.schedule(alarm)
        if (result is ScheduleResult.Scheduled) {
            return AlarmCreation(alarm, result)
        }
        // Do not leave an enabled row that has no corresponding system alarm.
        val disabled = alarm.copy(enabled = false, snoozedUntil = null)
        alarms.cancel(disabled)
        alarmDao.update(disabled)
        return AlarmCreation(disabled, result)
    }

    private suspend fun ensureAlarmCapacity(additional: Int) {
        val current = alarmDao.countEnabled()
        if (current + additional > MAX_ACTIVE_ALARMS) {
            throw ScheduleLimitException(
                kind = ScheduleLimit.ACTIVE_ALARMS,
                requested = current + additional,
                maximum = MAX_ACTIVE_ALARMS,
            )
        }
    }

    private suspend fun scopeTargets(event: Event, scope: EventScope): List<Event> {
        if (event.seriesId == 0L || scope == EventScope.THIS_EVENT) {
            return listOf(event)
        }
        val series = eventDao.getBySeries(event.seriesId)
        return when (scope) {
            EventScope.THIS_EVENT -> listOf(event)
            EventScope.THIS_AND_SUBSEQUENT ->
                series.filter { it.occurrenceIndex >= event.occurrenceIndex }

            EventScope.ENTIRE_SERIES -> series
        }.sortedBy { it.occurrenceIndex }
    }

    /** First alarm linked to each of [eventIds]; the same single alarm the per-event lookup used. */
    private suspend fun linkedAlarmsByEventId(eventIds: List<Long>): Map<Long, Alarm> {
        if (eventIds.isEmpty()) return emptyMap()
        return alarmDao.getByEventIds(eventIds)
            .groupBy { it.eventId }
            .mapNotNull { (eventId, alarms) -> eventId?.let { it to alarms.first() } }
            .toMap()
    }

    /**
     * Applies one edit to every occurrence in [targets]. The rows are written with a few bulk
     * statements, and the scheduler effects stay in occurrence order so results stay deterministic.
     */
    private suspend fun syncEvents(
        targets: List<Event>,
        dateShift: Long,
        title: String,
        note: String,
        start: LocalTime,
        end: LocalTime,
        withAlarm: Boolean,
        tags: List<Tag>,
        reminderMinutes: Int?,
        endDayOffset: Int,
        allDay: Boolean,
        effects: MutableList<SchedulerEffect>,
    ): EventMutation {
        if (targets.isEmpty()) return EventMutation()
        val selectedTags = tags.take(MAX_TAGS_PER_ITEM)
        val alarmRequested = withAlarm && !allDay
        val startSeconds = if (allDay) 0 else start.toSecondOfDay()
        val endSeconds = if (allDay) {
            0
        } else {
            end.toSecondOfDay() + endDayOffset * Event.SECONDS_PER_DAY
        }
        val targetIds = targets.map { it.id }
        val linkedAlarms = linkedAlarmsByEventId(targetIds)

        if (alarmRequested) {
            val newlyEnabled = targets.count { linkedAlarms[it.id]?.enabled != true }
            if (newlyEnabled > 0) ensureAlarmCapacity(newlyEnabled)
        }

        // One statement per distinct reminder value; normally a single statement per series.
        targets.groupBy { updatedReminder(it, reminderMinutes, allDay) }
            .forEach { (reminder, group) ->
                eventDao.updateEventFields(
                    ids = group.map { it.id },
                    title = title,
                    note = note,
                    start = startSeconds,
                    end = endSeconds,
                    reminderMinutes = reminder,
                    allDay = allDay,
                    dateShift = dateShift,
                )
            }

        tagDao.clearEventTagsByIds(targetIds)
        if (selectedTags.isNotEmpty()) {
            tagDao.insertEventTags(eventTagRefs(targetIds, selectedTags))
        }

        val syncedAlarms = mutableMapOf<Long, Alarm>()
        val createdAlarms = mutableMapOf<Long, Alarm>()
        val removedAlarms = mutableMapOf<Long, Alarm>()
        if (alarmRequested) {
            val withAlarmTargets = targets.filter { linkedAlarms[it.id] != null }
            if (withAlarmTargets.isNotEmpty()) {
                alarmDao.syncEventAlarms(
                    eventIds = withAlarmTargets.map { it.id },
                    time = startSeconds,
                    name = title,
                    note = note,
                )
                withAlarmTargets.forEach { target ->
                    syncedAlarms[target.id] = linkedAlarms.getValue(target.id).copy(
                        time = startSeconds,
                        fireDate = target.date + dateShift,
                        name = title,
                        note = note,
                        enabled = true,
                        snoozedUntil = null,
                    )
                }
            }
            val missingTargets = targets.filter { linkedAlarms[it.id] == null }
            if (missingTargets.isNotEmpty()) {
                val drafts = missingTargets.map { target ->
                    Alarm(
                        time = startSeconds,
                        fireDate = target.date + dateShift,
                        eventId = target.id,
                        name = title,
                        note = note,
                    )
                }
                val alarmIds = alarmDao.insertAll(drafts)
                drafts.forEachIndexed { index, draft ->
                    createdAlarms[draft.eventId ?: 0L] = draft.copy(id = alarmIds[index])
                }
            }
            if (syncedAlarms.isNotEmpty()) {
                tagDao.clearAlarmTagsByIds(syncedAlarms.values.map { it.id })
            }
            if (selectedTags.isNotEmpty()) {
                val alarmIds = syncedAlarms.values.map { it.id } +
                    createdAlarms.values.map { it.id }
                tagDao.insertAlarmTags(alarmTagRefs(alarmIds, selectedTags))
            }
        } else {
            val removed = targets.mapNotNull { linkedAlarms[it.id] }
            if (removed.isNotEmpty()) {
                tagDao.clearAlarmTagsByIds(removed.map { it.id })
                alarmDao.deleteByIds(removed.map { it.id })
                removed.forEach { alarm -> alarm.eventId?.let { removedAlarms[it] = alarm } }
            }
        }

        targets.forEach { target ->
            effects += SchedulerEffect.CancelReminder(target)
            val reminder = updatedReminder(target, reminderMinutes, allDay)
            if (reminder != Event.REMINDER_OFF) {
                effects += SchedulerEffect.ScheduleReminder(
                    target.copy(
                        title = title,
                        note = note,
                        date = target.date + dateShift,
                        start = startSeconds,
                        end = endSeconds,
                        reminderMinutes = reminder,
                        allDay = allDay,
                    ),
                )
            }
            (syncedAlarms[target.id] ?: createdAlarms[target.id])?.let { alarm ->
                effects += SchedulerEffect.Schedule(alarm)
            }
            removedAlarms[target.id]?.let { alarm -> effects += SchedulerEffect.Cancel(alarm) }
        }

        return EventMutation(
            affectedEvents = targets.size,
            alarmsChanged = syncedAlarms.size + createdAlarms.size,
            deletedAlarms = removedAlarms.size,
        )
    }

    private suspend fun applyMutationMutation(
        effects: MutableList<SchedulerEffect>,
        block: suspend () -> EventMutation,
    ): EventMutation {
        val mutation = transactions.withTransaction { block() }
        var scheduled = 0
        var unscheduled = 0
        effects.forEach { effect ->
            when (effect) {
                is SchedulerEffect.Cancel -> alarms.cancel(effect.alarm)
                is SchedulerEffect.Schedule -> {
                    val result = alarms.schedule(effect.alarm)
                    if (result is ScheduleResult.Scheduled) {
                        scheduled++
                    } else {
                        unscheduled++
                        alarmDao.update(effect.alarm.copy(enabled = false, snoozedUntil = null))
                    }
                }

                is SchedulerEffect.ScheduleReminder -> reminders.schedule(effect.event)
                is SchedulerEffect.CancelReminder -> reminders.cancel(effect.event.id)
            }
        }
        val result = mutation.copy(
            scheduledAlarms = mutation.scheduledAlarms + scheduled,
            unscheduledAlarms = mutation.unscheduledAlarms + unscheduled,
        )
        // The rows are committed and the schedulers have run, so the widget's view is now stale.
        if (mutation.affectedEvents > 0 || mutation.alarmsChanged > 0 || mutation.deletedAlarms > 0) {
            widget.onScheduleChanged()
        }
        return result
    }

    private fun updatedReminder(event: Event, reminderMinutes: Int?, allDay: Boolean): Int =
        if (allDay) Event.REMINDER_OFF else reminderMinutes ?: event.reminderMinutes

    private fun eventTagRefs(eventIds: List<Long>, tags: List<Tag>): List<EventTagCrossRef> =
        eventIds.flatMap { eventId -> tags.map { EventTagCrossRef(eventId, it.id) } }

    private fun alarmTagRefs(alarmIds: List<Long>, tags: List<Tag>): List<AlarmTagCrossRef> =
        alarmIds.flatMap { alarmId -> tags.map { AlarmTagCrossRef(alarmId, it.id) } }

    private fun isValidReminder(reminderMinutes: Int): Boolean =
        Event.isValidReminderMinutes(reminderMinutes)

    private sealed interface SchedulerEffect {
        data class Schedule(val alarm: Alarm) : SchedulerEffect

        data class Cancel(val alarm: Alarm) : SchedulerEffect

        data class ScheduleReminder(val event: Event) : SchedulerEffect

        data class CancelReminder(val event: Event) : SchedulerEffect
    }
}
