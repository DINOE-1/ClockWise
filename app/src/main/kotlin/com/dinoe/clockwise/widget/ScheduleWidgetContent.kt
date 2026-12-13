package com.dinoe.clockwise.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity as actionStartActivityIntent

import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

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

private val RowHeight = 44.dp

/**
 * Wide enough for the longest clock label the app can print in the gutter — `下午11時`, `上午10:00`,
 * `11:00 PM` — the same rule `CalendarScreen.HourGutter` follows. A narrower column ellipsizes the
 * period away on a default zh-TW install, which is where most users start.
 */
private val TimeColumnWidth = 64.dp

/** The gap between the time column and the title, and between the title and a day's count. */
private val TimeGap = 8.dp

/**
 * A tag mark on a row, and the today mark on a day header. Both are oval drawables rather than a
 * filled Box: Glance cannot round a Box, but it does round a shape drawable, on every API.
 */
private val MarkSize = 6.dp
private val MarkGap = 6.dp

/** Air above a day header, and the gap between its weekday and its date. */
private val DayHeaderTopPadding = 14.dp
private val DayHeaderBottomPadding = 6.dp
private val DayLabelGap = 5.dp

/** Inset between today's labels and the capsule drawn behind them. */
private val CapsulePaddingH = 8.dp
private val CapsulePaddingV = 4.dp

private val HairlineHeight = 1.dp

/**
 * How much of a day header's width is not the weekday: the right-aligned count (three mono digits
 * plus the gap before it) and, on today, the mark, its gap and the capsule's two insets.
 */
private val CountReserve = 34.dp
private val TodayMarkReserve = MarkSize + MarkGap
private val CapsuleInset = CapsulePaddingH * 2

/** The size the day labels are set in; the fit estimate is measured against it. */
private const val DayLabelSp = 12f

/**
 * The agenda sheet: a fixed header, a ruled hairline, then the days that hold rows, in a scrolling
 * list.
 *
 * A widget cannot grow past the launcher's cell, so scrolling — not truncation — is how a week
 * stays reachable. The header stays put because it names the span the list covers.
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
        // The vermillion now-line can never double this rule: today's day header always opens the
        // list, so the line lands under that header rather than directly under this one. Stacking
        // two 1dp rules with nothing between them was the only thing worth avoiding.
        Hairline(color = Rule)
        LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
            items(
                items = plan.days,
                itemId = { day -> day.date.toEpochDay() },
            ) { day ->
                // One Column per item: a Glance LazyColumn item stacks its children *centred*
                // rather than top-down, so bare siblings were drawn through the middle of the
                // row's own text. A Column fills its children in order, which is the order this
                // sheet reads in.
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    DayHeader(day = day, localized = localized)
                    day.rows.forEachIndexed { index, row ->
                        // The vermillion rule is the one accent the sheet spends: it separates what
                        // has happened from what has not, on today only. It carries no time text,
                        // because a label beside a line that only moves at event boundaries would
                        // be stale the moment it drew.
                        if (index == day.nowLineIndex) NowLine()
                        EventRow(row = row, localized = localized)
                        Hairline(color = Rule)
                    }
                }
            }
        }
    }
}

/**
 * The fixed header: the span's two ends on the left, the week's total on the right.
 *
 * It wraps its content rather than taking a fixed height, and the range may run to two lines: a
 * fixed height clipped the line at a large system font scale, and the header is the one row that
 * must never hide what the list covers. Glance 1.2 has no `heightIn`, so wrapping is the whole of
 * the instruction.
 */
@Composable
private fun WidgetHeader(plan: WidgetPlan, localized: Context) {
    val rangeLabel = spanLabel(plan, localized)
    val countLabel = localized.resources.getQuantityString(
        R.plurals.widget_count_week,
        plan.totalRowCount,
        plan.totalRowCount,
    )
    val description = localized.getString(R.string.widget_header_description, rangeLabel, countLabel)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .wrapContentHeight()
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = rangeLabel,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = InkMuted, fontSize = 12.sp),
            maxLines = 2,
        )
        Text(
            text = countLabel,
            style = TextStyle(color = InkMuted, fontSize = 12.sp, textAlign = TextAlign.End),
            maxLines = 1,
        )
    }
}

/**
 * A day's name, its date and how much stands on it, opening that day's rows.
 *
 * Today is the only day whose labels sit in a capsule, in the palette's wash: the same treatment the
 * in-app week header gives the selected day, so the eye finds "now" without a second accent. Its
 * weekday is also the only vermillion word inside the list, with a round signal dot beside it. The
 * capsule wraps the labels alone — the right-aligned count stays outside it.
 */
@Composable
private fun DayHeader(day: WidgetDay, localized: Context) {
    val locale = localized.resources.configuration.locales[0]
    val dateLabel = formatDayLabel(day.date, localized)
    val weekday = weekdayLabel(day = day.date, locale = locale, dateLabel = dateLabel)
    val countLabel = day.rows.size.toString()
    val description = localized.getString(
        R.string.widget_header_description,
        "$weekday $dateLabel",
        localized.resources.getQuantityString(
            R.plurals.widget_count_week,
            day.rows.size,
            day.rows.size,
        ),
    )

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = DayHeaderTopPadding, bottom = DayHeaderBottomPadding)
            .clickable(actionStartActivity<MainActivity>())
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = if (day.isToday) {
                GlanceModifier
                    .background(ImageProvider(R.drawable.widget_wash_capsule))
                    .padding(horizontal = CapsulePaddingH, vertical = CapsulePaddingV)
            } else {
                GlanceModifier
            },
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            if (day.isToday) {
                // A shape drawable rounds on every supported API; the same mark in a Box would be a
                // square, which is the thing this dot exists to stop being.
                Image(
                    provider = ImageProvider(R.drawable.widget_signal_dot),
                    contentDescription = null,
                    modifier = GlanceModifier.width(MarkSize).height(MarkSize),
                )
                Spacer(modifier = GlanceModifier.width(MarkGap))
            }
            Text(
                text = weekday,
                style = TextStyle(
                    color = if (day.isToday) Signal else Ink,
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.width(DayLabelGap))
            Text(
                text = dateLabel,
                style = TextStyle(color = InkMuted, fontSize = 12.sp),
                maxLines = 1,
            )
        }
        // The labels never take the row's spare width, or the capsule would stretch with it.
        Spacer(modifier = GlanceModifier.defaultWeight())
        Text(
            text = countLabel,
            style = TextStyle(
                color = InkMuted,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
            ),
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
        Spacer(modifier = GlanceModifier.width(TimeGap))
        if (row.tagColor != null) {
            // One mark is all a 44dp row can carry, and the tag's colour is per event, so it is a
            // neutral oval tinted rather than a coloured shape per tag: Glance rounds a drawable,
            // and a tinted dot is the only way to keep that roundness without one drawable per tag.
            Image(
                provider = ImageProvider(R.drawable.widget_tag_dot),
                contentDescription = null,
                modifier = GlanceModifier.width(MarkSize).height(MarkSize),
                colorFilter = ColorFilter.tint(ColorProvider(Color(row.tagColor))),
            )
            Spacer(modifier = GlanceModifier.width(MarkGap))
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
 * The header's span: the window's two ends, in the app's locale.
 *
 * The window, not the list's first and last day: days with nothing on them are not drawn, so a span
 * taken from [WidgetPlan.days] would shrink to "Thu – Fri" and misdescribe what the widget covers.
 *
 * Two separately formatted dates rather than one range pattern: ICU's range skeleton
 * (`DateTimeFormatter.formatRange`) needs a formatter the widget would have to cache, and both of
 * these are the same date the day headers print, which is what makes the span read as a list.
 */
private fun spanLabel(plan: WidgetPlan, context: Context): String {
    val first = formatDayLabel(plan.windowStart, context)
    val last = formatDayLabel(plan.windowEnd, context)
    return "$first – $last"
}

/**
 * The date as the sheet shows it: the day of the month and its month, in the app's locale.
 *
 * `DateTimeFormatter` is built per composition rather than cached: a widget composes rarely, and a
 * process-wide cache would outlive a language change.
 */
private fun formatDayLabel(date: LocalDate, context: Context): String {
    val locale = context.resources.configuration.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "MMMd")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

/**
 * The day header's weekday name: the locale's short form, or its narrow form when the short one
 * would not fit beside the date and the count.
 *
 * A widget has no text measurer and the launcher's font scale never reaches the composition, so the
 * fit is estimated instead of measured: one em per full-width glyph, roughly half an em per other
 * glyph, against the room the header has left at [DayLabelSp]. The estimate can be a glyph out, and
 * a narrow name is still a label while a clipped short one is not.
 */
@Composable
private fun weekdayLabel(day: LocalDate, locale: Locale, dateLabel: String): String {
    val short = day.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale)
    val roomDp = dayLabelRoomDp()
    if (roomDp.isNaN() || roomDp <= 0f) return short
    val narrow = day.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, locale)
    val budgetEm = roomDp / DayLabelSp
    return if (estimatedEm("$short $dateLabel") <= budgetEm) short else narrow
}

/**
 * The width a day header's labels have, in dp: the widget's own width minus the paper inset, the
 * right-aligned count set aside and — today only — the mark and the capsule's insets. NaN when the
 * launcher has not told the composition its size, which leaves the short weekday in place.
 */
@Composable
private fun dayLabelRoomDp(): Float {
    val width = LocalSize.current.width.value
    if (width.isNaN()) return Float.NaN
    return (width - (WidgetPadding + CountReserve + TodayMarkReserve + CapsuleInset).value)
}

/** Text width in ems, estimated from the glyphs: CJK and other full-width forms take a full em. */
private fun estimatedEm(text: String): Float {
    var em = 0f
    for (ch in text) {
        em += if (isFullWidth(ch)) 1f else 0.55f
    }
    return em
}

private fun isFullWidth(ch: Char): Boolean {
    val code = ch.code
    return code in 0x1100..0x115F ||
        code in 0x2E80..0xA4CF ||
        code in 0xAC00..0xD7A3 ||
        code in 0xF900..0xFAFF ||
        code in 0xFE30..0xFE4F ||
        code in 0xFF00..0xFF60 ||
        code in 0xFFE0..0xFFE6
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
