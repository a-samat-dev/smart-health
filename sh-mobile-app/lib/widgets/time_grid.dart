import 'dart:async';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../theme.dart';
import '../utils/dates.dart';
import '../i18n/language.dart';

const _defaultFirstHour = 8;
const _defaultLastHour = 18;
const _hourHeight = 64.0;
const _gutterWidth = 44.0;
const _headerHeight = 52.0;
const _minColumnWidth = 88.0;

/// Something placed in a TimeGrid or a MonthGrid by its start and end, such as an appointment or a slot.
class GridItem {
  const GridItem({
    required this.key,
    required this.start,
    required this.end,
    required this.label,
    this.detail,
    required this.color,
    required this.background,
    this.onTap,
    this.semanticLabel,
  });

  final String key;
  final DateTime start;
  final DateTime end;
  final String label;
  final String? detail;
  final Color color;
  final Color background;

  /// Null makes the item inert, such as a booked slot.
  final VoidCallback? onTap;
  final String? semanticLabel;
}

int _minutesOfDay(DateTime date) => date.hour * 60 + date.minute;

/// Days side by side, with time running down, like a calendar's day and week views. A week scrolls sideways
/// on a phone. dayNote(day) may return a short text for a day, such as "Day off".
class TimeGrid extends StatefulWidget {
  const TimeGrid({super.key, required this.days, required this.items, this.dayNote});

  final List<DateTime> days;
  final List<GridItem> items;
  final String? Function(DateTime day)? dayNote;

  @override
  State<TimeGrid> createState() => _TimeGridState();
}

class _TimeGridState extends State<TimeGrid> {
  DateTime _now = DateTime.now();
  late final Timer _timer;

  @override
  void initState() {
    super.initState();
    // Ticks every minute, so the line that marks the current time moves.
    _timer = Timer.periodic(const Duration(minutes: 1), (_) => setState(() => _now = DateTime.now()));
  }

  @override
  void dispose() {
    _timer.cancel();
    super.dispose();
  }

  /// The hours to show: 08:00 to 18:00, widened to fit every item.
  (int, int) _hourRange() {
    var first = _defaultFirstHour;
    var last = _defaultLastHour;
    for (final item in widget.items) {
      first = min(first, item.start.hour);
      // An item that ends at midnight ends at hour 24 of its own day.
      last = max(last, isSameDay(item.start, item.end) ? (_minutesOfDay(item.end) / 60).ceil() : 24);
    }
    return (first, last);
  }

  @override
  Widget build(BuildContext context) {
    final (firstHour, lastHour) = _hourRange();
    final bodyHeight = (lastHour - firstHour) * _hourHeight;
    double top(int minutes) => (minutes - firstHour * 60) / 60 * _hourHeight;

    return LayoutBuilder(builder: (context, constraints) {
      final columnWidth = max(_minColumnWidth, (constraints.maxWidth - _gutterWidth) / widget.days.length);
      final width = _gutterWidth + columnWidth * widget.days.length;

      final grid = SizedBox(
        width: width,
        height: _headerHeight + bodyHeight,
        child: Column(
          children: [
            SizedBox(
              height: _headerHeight,
              child: Row(
                children: [
                  const SizedBox(width: _gutterWidth),
                  for (final day in widget.days) SizedBox(width: columnWidth, child: _dayHeader(day)),
                ],
              ),
            ),
            SizedBox(
              height: bodyHeight,
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  SizedBox(
                    width: _gutterWidth,
                    child: Stack(
                      children: [
                        for (var hour = firstHour; hour < lastHour; hour++)
                          Positioned(
                            top: top(hour * 60),
                            left: 0,
                            right: 6,
                            child: Text(DateFormat.j().format(DateTime(2000, 1, 1, hour)),
                                textAlign: TextAlign.right, style: const TextStyle(fontSize: 11, color: AppColors.muted)),
                          ),
                      ],
                    ),
                  ),
                  for (final day in widget.days)
                    _column(day, columnWidth, bodyHeight, firstHour, lastHour, top),
                ],
              ),
            ),
          ],
        ),
      );
      return width > constraints.maxWidth ? SingleChildScrollView(scrollDirection: Axis.horizontal, child: grid) : grid;
    });
  }

  Widget _dayHeader(DateTime day) {
    final isToday = isSameDay(day, _now);
    final note = widget.dayNote?.call(day);
    return Column(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Text(DateFormat.E().format(day), style: TextStyle(fontSize: 12, color: isToday ? AppColors.primary : AppColors.muted)),
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 6),
          decoration: isToday ? BoxDecoration(color: AppColors.primary, borderRadius: BorderRadius.circular(999)) : null,
          child: Text('${day.day}',
              style: TextStyle(
                  fontWeight: FontWeight.w700, color: isToday ? Colors.white : Theme.of(context).colorScheme.onSurface)),
        ),
        if (note != null) Text(note, style: const TextStyle(fontSize: 10, color: AppColors.muted)),
      ],
    );
  }

  Widget _column(DateTime day, double width, double height, int firstHour, int lastHour, double Function(int) top) {
    final isOff = widget.dayNote?.call(day) != null;
    final showNow = isSameDay(day, _now) && _minutesOfDay(_now) >= firstHour * 60 && _minutesOfDay(_now) < lastHour * 60;
    return Container(
      width: width,
      height: height,
      decoration: BoxDecoration(
        color: isOff ? Theme.of(context).colorScheme.surfaceContainerHighest : Theme.of(context).colorScheme.surface,
        border: const Border(left: BorderSide(color: AppColors.border)),
      ),
      child: Stack(
        children: [
          for (var hour = firstHour; hour < lastHour; hour++)
            Positioned(top: top(hour * 60), left: 0, right: 0, child: const Divider(height: 1)),
          for (final item in widget.items.where((item) => isSameDay(item.start, day)))
            Positioned(
              top: top(_minutesOfDay(item.start)) + 1,
              left: 2,
              right: 2,
              height: max(20, ((isSameDay(item.start, item.end) ? _minutesOfDay(item.end) : 24 * 60) - _minutesOfDay(item.start)) /
                      60 *
                      _hourHeight -
                  2),
              child: _GridTile(item: item),
            ),
          if (showNow)
            Positioned(
              top: top(_minutesOfDay(_now)),
              left: 0,
              right: 0,
              child: Container(height: 2, color: AppColors.now),
            ),
        ],
      ),
    );
  }
}

class _GridTile extends StatelessWidget {
  const _GridTile({required this.item});

  final GridItem item;

  @override
  Widget build(BuildContext context) => Semantics(
        button: item.onTap != null,
        label: item.semanticLabel,
        excludeSemantics: item.semanticLabel != null,
        child: Material(
          color: item.background,
          borderRadius: BorderRadius.circular(6),
          child: InkWell(
            borderRadius: BorderRadius.circular(6),
            onTap: item.onTap,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(6),
                border: Border(left: BorderSide(color: item.color, width: 3)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(item.label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: item.color)),
                  if (item.detail != null)
                    Flexible(
                      child: Text(item.detail!,
                          maxLines: 2, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11, color: AppColors.text)),
                    ),
                ],
              ),
            ),
          ),
        ),
      );
}

/// A month as six weeks of days, with up to two items a day. Tapping a day opens it.
class MonthGrid extends StatelessWidget {
  const MonthGrid({super.key, required this.month, required this.items, required this.onSelectDay});

  final DateTime month;
  final List<GridItem> items;
  final ValueChanged<DateTime> onSelectDay;

  static const _itemsPerDay = 2;

  @override
  Widget build(BuildContext context) {
    final firstDay = startOfWeek(month);
    final days = List.generate(42, (index) => addDays(firstDay, index));
    final today = DateTime.now();
    return Column(
      children: [
        Row(
          children: [
            for (final day in days.take(7))
              Expanded(
                child: Center(
                  child: Text(DateFormat.E().format(day), style: const TextStyle(fontSize: 12, color: AppColors.muted)),
                ),
              ),
          ],
        ),
        const SizedBox(height: 4),
        for (var week = 0; week < 6; week++)
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              for (final day in days.skip(week * 7).take(7))
                Expanded(child: _day(context, day, isSameDay(day, today), day.month != month.month)),
            ],
          ),
      ],
    );
  }

  Widget _day(BuildContext context, DateTime day, bool isToday, bool isOutside) {
    final colors = Theme.of(context).colorScheme;
    final dayItems = items.where((item) => isSameDay(item.start, day)).toList();
    return Semantics(
      button: true,
      label: '${DateFormat.yMMMMEEEEd().format(day)}, ${dayItems.length} appointments',
      child: InkWell(
        onTap: () => onSelectDay(day),
        child: Container(
          height: 76,
          padding: const EdgeInsets.all(2),
          decoration: BoxDecoration(
            color: isOutside ? colors.surfaceContainerHighest : colors.surface,
            border: Border.all(color: AppColors.border, width: 0.5),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Center(
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 5),
                  decoration: isToday ? BoxDecoration(color: AppColors.primary, borderRadius: BorderRadius.circular(999)) : null,
                  child: Text('${day.day}',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                        color: isToday ? Colors.white : isOutside ? AppColors.muted : colors.onSurface,
                      )),
                ),
              ),
              for (final item in dayItems.take(_itemsPerDay))
                Container(
                  margin: const EdgeInsets.only(top: 2),
                  padding: const EdgeInsets.symmetric(horizontal: 2),
                  decoration: BoxDecoration(color: item.background, borderRadius: BorderRadius.circular(3)),
                  child: Text(item.label,
                      maxLines: 1, overflow: TextOverflow.clip, style: TextStyle(fontSize: 10, color: item.color)),
                ),
              if (dayItems.length > _itemsPerDay)
                Text(t('+{count} more', {'count': dayItems.length - _itemsPerDay}),
                    textAlign: TextAlign.center, style: const TextStyle(fontSize: 10, color: AppColors.muted)),
            ],
          ),
        ),
      ),
    );
  }
}
