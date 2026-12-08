package com.dinoe.clockwise.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityIntent

import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.wrapContentHeight
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider as DayNightColorProvider
import com.dinoe.clockwise.MainActivity
import com.dinoe.clockwise.R
import com.dinoe.clockwise.ui.formatPaddedHour
import com.dinoe.clockwise.ui.withAppLocale
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/*
 * Colours are the app's printed-timetable palette, copied from ui/design/ClockwiseColors.kt
 * (EnamelLight for day, GraphiteNight for night). They follow the system light/dark setting only:
 * the widget deliberately ignores the app's ThemeMode, including Gruvbox, so it always reads as the
 * same printed sheet on the launcher. Paper comes from the background drawable, not from here.
 */
private val Ink = DayNightColorProvider(day = Color(0xFF101B17), night = Color(0xFFE7ECE8))
private val InkMuted = DayNightColorProvider(day = Color(0xFF4E5C56), night = Color(0xFF9BA6A1))
private val Rule = DayNightColorProvider(day = Color(0xFFD6DDD7), night = Color(0xFF333B37))

/** Vermillion, reserved for the current moment. */
private val Signal = DayNightColorProvider(day = Color(0xFFC13B21), night = Color(0xFFFF7357))

/** Inner paper inset on all four sides. */
private val WidgetPadding = 12.dp

/**
 * The header's date/count line, with the hairline ruled beneath it by the caller.
 *
 * It wraps its content rather than taking a fixed height: a fixed 20dp clipped the line at a large
 * system font scale, and the header is the one row that must never hide the day it names.
 * Glance 1.2 has no `heightIn`, so wrapping is the whole of the instruction.
 */

private val RowHeight = 48.dp

/**
 * Wide enough for the longest clock label the app can print in the gutter — `下午11時`, `上午10:00`,
 * `11:00 PM` — the same rule `CalendarScreen.HourGutter` follows. A narrower column ellipsizes the
 * period away on a default zh-TW install, which is where most users start.
 */
private val TimeColumnWidth = 64.dp
private val DotSize = 6.dp
private val DotGap = 6.dp
private val HairlineHeight = 1.dp

/**
 * The agenda sheet: a fixed header, a ruled hairline, then the plan's rows in a scrolling list.
 *
 * A widget cannot grow past the launcher's cell, so scrolling — not truncation — is how a long day
 * stays reachable. The header stays put because it names the day the list belongs to.
 *
 * Everything that needs a locale or the device's clock setting is resolved here from the plan's
 * locale-free facts: the planner decided *what* to show, this decides how it reads.
 */
@Composable
internal fun ScheduleWidgetContent(plan: WidgetPlan) {
    val context = LocalContext.current
    // The app's own language beats the device's: a user who set the app to English expects the
    // widget to speak English too, even if the system is in another language.
    val localized = context.withAppLocale()

    when (plan.emptyState) {
        EmptyStateKind.NO_DATA -> EmptyMessage(localized.getString(R.string.widget_no_data))
        EmptyStateKind.NO_EVENTS -> EmptyMessage(localized.getString(R.string.widget_no_events))
        EmptyStateKind.NONE -> AgendaSheet(plan = plan, localized = localized)
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .padding(WidgetPadding)
            .clickable(actionStartActivity<MainActivity>())
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TextStyle(color = InkMuted, fontSize = 13.sp),
            maxLines = 2,
        )
    }
}

@Composable
private fun AgendaSheet(plan: WidgetPlan, localized: Context) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .padding(WidgetPadding)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        WidgetHeader(plan = plan, localized = localized)
        // The list's first item may open with the vermillion now-line; in that case that line is
        // the rule under the header, and drawing this one too would double it.
        if (plan.nowLineIndex != 0) Hairline(color = Rule)
        LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
            itemsIndexed(
                items = plan.rows,
                itemId = { _, row -> row.eventId },
            ) { index, row ->
                // One Column per item: a Glance LazyColumn item stacks its children *centred*
                // rather than top-down, so the now-line and the hairline emitted as bare siblings
                // were drawn through the middle of the row's own text. A Column fills its children
                // in order, which is the order this sheet reads in: the vermillion rule where the
                // day has got to, the row, the rule under it.
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    // The vermillion rule is the one accent the sheet spends: it separates what
                    // has happened from what has not. It carries no time text, because text
                    // beside a line that only moves at event boundaries would be stale the
                    // moment it drew.
                    //
                    // When the line opens the list it *replaces* the header's hairline instead of
                    // stacking on it: two 1dp rules with nothing between read as one fat rule.
                    val opensWithNowLine = index == 0 && plan.nowLineIndex == 0
                    if (index == plan.nowLineIndex) NowLine()
                    EventRow(row = row, localized = localized)
                    if (!opensWithNowLine) Hairline(color = Rule)
                }
            }
        }
    }
}

@Composable
private fun WidgetHeader(plan: WidgetPlan, localized: Context) {
    val dateLabel = formatDateLabel(plan.targetDate, localized)
    val countLabel = if (plan.showTomorrowLabel) {
        localized.resources.getQuantityString(
            R.plurals.widget_count_tomorrow,
            plan.rows.size,
            plan.rows.size,
        )
    } else {
        localized.resources.getQuantityString(
            R.plurals.widget_count_today,
            plan.rows.size,
            plan.rows.size,
        )
    }
    val description = localized.getString(R.string.widget_header_description, dateLabel, countLabel)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .wrapContentHeight()
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = dateLabel,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = InkMuted, fontSize = 12.sp),
            maxLines = 1,
        )
        Text(
            text = countLabel,
            style = TextStyle(color = InkMuted, fontSize = 12.sp, textAlign = TextAlign.End),
            maxLines = 1,
        )
    }
}

@Composable
private fun EventRow(row: WidgetRow, localized: Context) {
    val time = if (row.allDay) {
        localized.getString(R.string.widget_all_day)
    } else {
        formatClockTime(row.startSecondOfDay, localized)
    }
    val description = localized.getString(R.string.widget_row_description, time, row.title)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(RowHeight)
            .clickable(actionStartActivityIntent(intentForEvent(row.eventId, localized)))
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = time,
            modifier = GlanceModifier.width(TimeColumnWidth),
            style = TextStyle(
                // A past row is dimmed by colour alone: no strikethrough, no second weight.
                color = if (row.isPast) InkMuted else Ink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        if (row.tagColor != null) {
            // One dot is all a 48dp row can carry. Glance has no rounded Box; the launcher rounds
            // an app-widget background only, so a square dot is honest rather than fake-round.
            Box(
                modifier = GlanceModifier
                    .width(DotSize)
                    .height(DotSize)
                    .background(Color(row.tagColor)),
            ) {}
            Spacer(modifier = GlanceModifier.width(DotGap))
        }
        Text(
            text = row.title,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                color = if (row.isPast) InkMuted else Ink,
                fontSize = 14.sp,
            ),
            maxLines = 1,
        )
    }
}

/** The one vermillion accent: where the day has got to. */
@Composable
private fun NowLine() {
    Hairline(color = Signal)
}

/** Glance has no HorizontalDivider, so a hairline is a one-dp filled Box. */
@Composable
private fun Hairline(color: ColorProvider) {
    Box(modifier = GlanceModifier.fillMaxWidth().height(HairlineHeight).background(color)) {}
}

/**
 * The date as the header shows it: the weekday and the day of the month, in the app's locale.
 *
 * `DateTimeFormatter` is built per composition rather than cached: a widget composes rarely, and a
 * process-wide cache would outlive a language change.
 */
private fun formatDateLabel(date: LocalDate, context: Context): String {
    val locale = context.resources.configuration.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "MMMdEEEE")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/**
 * A row's start as the device's clock setting wants it: 24-hour or 12-hour, locale-aware, and with
 * a two-digit hour so the monospace column keeps its digits — and its colons — in one line.
 */
private fun formatClockTime(secondOfDay: Int, context: Context): String {
    val locale = context.resources.configuration.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return DateTimeFormatter.ofPattern(pattern, locale)
        .formatPaddedHour(LocalTime.ofSecondOfDay(secondOfDay.toLong()))
}
