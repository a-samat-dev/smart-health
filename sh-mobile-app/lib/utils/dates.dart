import 'package:intl/intl.dart';

// Calendar arithmetic in the device's time zone. Weeks start on Monday.

const daysOfWeek = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];

DateTime startOfDay(DateTime date) => DateTime(date.year, date.month, date.day);

// Built from the calendar date rather than by adding hours, so a daylight saving change keeps midnight.
DateTime addDays(DateTime date, int days) => DateTime(date.year, date.month, date.day + days, date.hour, date.minute);

DateTime startOfWeek(DateTime date) => addDays(startOfDay(date), -(date.weekday - 1));

DateTime startOfMonth(DateTime date) => DateTime(date.year, date.month);

DateTime addMonths(DateTime date, int months) => DateTime(date.year, date.month + months);

bool isSameDay(DateTime a, DateTime b) => a.year == b.year && a.month == b.month && a.day == b.day;

/// MONDAY to SUNDAY, the names the API uses for days of the week.
String dayOfWeek(DateTime date) => daysOfWeek[date.weekday - 1];

/// Such as "Monday" for MONDAY, or "Mon" when short, in the app's language.
String formatDayOfWeek(String day, {bool short = false}) {
  // 5 January 2026 was a Monday.
  final date = DateTime(2026, 1, 5 + daysOfWeek.indexOf(day));
  final name = (short ? DateFormat.E() : DateFormat.EEEE()).format(date);
  return name[0].toUpperCase() + name.substring(1);
}

String formatTime(DateTime date) => DateFormat.jm().format(date);

String formatTimeRange(DateTime start, DateTime end) => '${formatTime(start)} – ${formatTime(end)}';

/// Such as "Tuesday, October 28, 2026".
String formatLongDate(DateTime date) => DateFormat.yMMMMEEEEd().format(date);

/// Such as "October 28, 2026".
String formatDate(DateTime date) => DateFormat.yMMMMd().format(date);

/// Such as "Oct 28, 2026 2:30 PM".
String formatDateTime(DateTime date) => DateFormat.yMMMd().add_jm().format(date);

/// Such as "Oct 27 – Nov 2, 2026" for the week that starts on the date.
String formatWeekRange(DateTime weekStart) =>
    '${DateFormat.MMMd().format(weekStart)} – ${DateFormat.yMMMd().format(addDays(weekStart, 6))}';
