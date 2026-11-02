import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/appointment_api.dart';
import '../models/appointment.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../widgets/appointment_list.dart';
import '../widgets/appointment_sheet.dart';
import '../widgets/common.dart';
import '../widgets/time_grid.dart';

enum CalendarView { day, week, month, list }

/// Where to open the screen after booking or moving an appointment: its week, with a message about it.
class AppointmentFocus {
  const AppointmentFocus(this.date, this.message);

  final DateTime date;
  final String message;
}

/// The first day a calendar view shows and how many days it shows.
(DateTime, int) _range(CalendarView view, DateTime date) => switch (view) {
      CalendarView.day => (startOfDay(date), 1),
      CalendarView.week => (startOfWeek(date), 7),
      _ => (startOfWeek(startOfMonth(date)), 42),
    };

/// How far the arrows move a calendar view.
DateTime _move(CalendarView view, DateTime date, int step) => switch (view) {
      CalendarView.day => addDays(date, step),
      CalendarView.week => addDays(date, 7 * step),
      _ => addMonths(date, step),
    };

String _title(CalendarView view, DateTime date) => switch (view) {
      CalendarView.day => formatLongDate(date),
      CalendarView.week => formatWeekRange(startOfWeek(date)),
      _ => DateFormat.yMMMM().format(date),
    };

/// The user's appointments as patient and as doctor, by day, week or month like a calendar, or as a list.
class AppointmentsScreen extends StatefulWidget {
  const AppointmentsScreen({super.key, this.focus});

  final AppointmentFocus? focus;

  @override
  State<AppointmentsScreen> createState() => _AppointmentsScreenState();
}

class _AppointmentsScreenState extends State<AppointmentsScreen> {
  CalendarView _view = CalendarView.week;
  DateTime _date = startOfDay(DateTime.now());
  String? _message;
  List<Appointment>? _appointments;
  Object? _error;
  int _version = 0;
  int _request = 0;

  @override
  void initState() {
    super.initState();
    _applyFocus();
    _load();
  }

  @override
  void didUpdateWidget(AppointmentsScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    // The tab stays open in the background, so a booking made meanwhile arrives here.
    if (widget.focus != oldWidget.focus && widget.focus != null) {
      _applyFocus();
      _reload();
    }
  }

  void _applyFocus() {
    final focus = widget.focus;
    if (focus != null) {
      _view = CalendarView.week;
      _date = startOfDay(focus.date);
      _message = focus.message;
    }
  }

  Future<void> _load() async {
    if (_view == CalendarView.list) return;
    final request = ++_request;
    final (start, days) = _range(_view, _date);
    setState(() {
      _appointments = null;
      _error = null;
    });
    try {
      final loaded = await AppointmentApi.getAllAppointments(start, addDays(start, days));
      if (mounted && request == _request) setState(() => _appointments = loaded);
    } catch (error) {
      if (mounted && request == _request) setState(() => _error = error);
    }
  }

  Future<void> _reload() async {
    setState(() => _version++);
    await _load();
  }

  void _show({CalendarView? view, DateTime? date}) {
    setState(() {
      _view = view ?? _view;
      _date = date ?? _date;
    });
    _load();
  }

  Future<void> _select(Appointment appointment) async {
    if (await showAppointmentSheet(context, appointment) && mounted) {
      setState(() => _message = 'The appointment was cancelled.');
      await _reload();
    }
  }

  List<GridItem> _items(String? userId) => [
        for (final appointment in _appointments ?? const <Appointment>[])
          GridItem(
            key: appointment.id,
            start: appointment.startTime,
            end: appointment.endTime,
            label: _view == CalendarView.month
                ? formatTime(appointment.startTime)
                : '${formatTime(appointment.startTime)} ${appointment.otherParty(userId)}',
            detail: appointment.specializationName,
            color: roleColor(appointment.isPatient(userId)),
            background: roleSoftColor(appointment.isPatient(userId)),
            onTap: () => _select(appointment),
            semanticLabel: '${formatTimeRange(appointment.startTime, appointment.endTime)}, '
                '${appointment.otherParty(userId)}, ${appointment.specializationName}',
          ),
      ];

  @override
  Widget build(BuildContext context) {
    final userId = currentUserId;
    final hasPatients = _appointments?.any((appointment) => !appointment.isPatient(userId)) ?? false;
    final (start, days) = _range(_view, _date);
    return Scaffold(
      appBar: AppBar(
        title: const Text('Appointments'),
        actions: [TextButton.icon(onPressed: () => context.go('/doctors'), icon: const Icon(Icons.add), label: const Text('Book'))],
      ),
      body: PageBody(
        onRefresh: _reload,
        children: [
          SegmentedButton<CalendarView>(
            segments: const [
              ButtonSegment(value: CalendarView.day, label: Text('Day')),
              ButtonSegment(value: CalendarView.week, label: Text('Week')),
              ButtonSegment(value: CalendarView.month, label: Text('Month')),
              ButtonSegment(value: CalendarView.list, label: Text('List')),
            ],
            selected: {_view},
            showSelectedIcon: false,
            onSelectionChanged: (selection) => _show(view: selection.first),
          ),
          if (_message != null)
            Container(
              padding: const EdgeInsets.only(left: 12),
              decoration: BoxDecoration(color: AppColors.accentSoft, borderRadius: BorderRadius.circular(10)),
              child: Row(
                children: [
                  Expanded(child: Text(_message!, style: const TextStyle(color: AppColors.text))),
                  IconButton(tooltip: 'Dismiss', icon: const Icon(Icons.close), onPressed: () => setState(() => _message = null)),
                ],
              ),
            ),
          if (_view == CalendarView.list)
            AppointmentList(version: _version, onSelect: _select)
          else ...[
            Row(
              children: [
                OutlinedButton(onPressed: () => _show(date: startOfDay(DateTime.now())), child: const Text('Today')),
                IconButton(
                  tooltip: 'Previous ${_view.name}',
                  icon: const Icon(Icons.chevron_left),
                  onPressed: () => _show(date: _move(_view, _date, -1)),
                ),
                IconButton(
                  tooltip: 'Next ${_view.name}',
                  icon: const Icon(Icons.chevron_right),
                  onPressed: () => _show(date: _move(_view, _date, 1)),
                ),
                Expanded(
                  child: Text(_title(_view, _date),
                      textAlign: TextAlign.right, style: const TextStyle(fontWeight: FontWeight.w700)),
                ),
              ],
            ),
            if (hasPatients)
              const Wrap(
                spacing: 16,
                children: [_Legend(AppColors.primary, 'You booked'), _Legend(AppColors.doctor, 'Your patients')],
              ),
            ErrorMessage(_error),
            if (_view == CalendarView.month)
              MonthGrid(
                month: startOfMonth(_date),
                items: _items(userId),
                onSelectDay: (day) => _show(view: CalendarView.day, date: day),
              )
            else
              TimeGrid(days: [for (var i = 0; i < days; i++) addDays(start, i)], items: _items(userId)),
            if (_appointments?.isEmpty ?? false)
              EmptyState(
                'No appointments ${_view == CalendarView.day ? 'on this day' : 'this ${_view.name}'}.',
                action: TextButton(onPressed: () => context.go('/doctors'), child: const Text('Find a doctor to book one')),
              ),
            if (_appointments == null && _error == null) const Hint('Loading appointments…'),
          ],
        ],
      ),
    );
  }
}

class _Legend extends StatelessWidget {
  const _Legend(this.color, this.label);

  final Color color;
  final String label;

  @override
  Widget build(BuildContext context) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(width: 12, height: 12, decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(3))),
          const SizedBox(width: 6),
          Text(label, style: const TextStyle(fontSize: 13, color: AppColors.muted)),
        ],
      );
}
