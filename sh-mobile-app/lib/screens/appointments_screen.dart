import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/appointment_api.dart';
import '../auth/current_user.dart';
import '../models/appointment.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../widgets/appointment_list.dart';
import '../widgets/appointment_sheet.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

enum CalendarView { day, week, month, list }

/// Where to open the screen after booking or moving an appointment: its week's list, with a message about it.
class AppointmentFocus {
  const AppointmentFocus(this.date, this.message);

  final DateTime date;
  final String message;
}

/// The selected period, from its first day up to the start of the next period.
(DateTime, DateTime) _range(CalendarView view, DateTime date) => switch (view) {
      CalendarView.day => (startOfDay(date), addDays(startOfDay(date), 1)),
      CalendarView.week => (startOfWeek(date), addDays(startOfWeek(date), 7)),
      _ => (startOfMonth(date), addMonths(date, 1)),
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

/// The user's appointments as a list for a day, week or month, or with search, sorting and date filters.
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
    final (start, end) = _range(_view, _date);
    setState(() {
      _appointments = null;
      _error = null;
    });
    try {
      final loaded = await AppointmentApi.getAllAppointments(start, end);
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
      setState(() => _message = t('The appointment was cancelled.'));
      await _reload();
    }
  }

  @override
  Widget build(BuildContext context) {
    final userId = currentUserId;
    final hasPatients = _appointments?.any((appointment) => !appointment.isPatient(userId)) ?? false;
    return Scaffold(
      appBar: AppBar(
        title: Text(t('Appointments')),
        // Only patients book.
        actions: [
          if (CurrentUser.instance.isPatient)
            TextButton.icon(onPressed: () => context.go('/doctors'), icon: Icon(Icons.add), label: Text(t('Book'))),
        ],
      ),
      body: PageBody(
        onRefresh: _reload,
        children: [
          SegmentedButton<CalendarView>(
            segments: [
              ButtonSegment(value: CalendarView.day, label: Text(t('Day'))),
              ButtonSegment(value: CalendarView.week, label: Text(t('Week'))),
              ButtonSegment(value: CalendarView.month, label: Text(t('Month'))),
              ButtonSegment(value: CalendarView.list, label: Text(t('List'))),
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
                  IconButton(tooltip: t('Dismiss'), icon: Icon(Icons.close), onPressed: () => setState(() => _message = null)),
                ],
              ),
            ),
          if (_view == CalendarView.list)
            AppointmentList(version: _version, onSelect: _select)
          else ...[
            Row(
              children: [
                OutlinedButton(onPressed: () => _show(date: startOfDay(DateTime.now())), child: Text(t('Today'))),
                IconButton(
                  tooltip: t('Previous ${_view.name}'),
                  icon: const Icon(Icons.chevron_left),
                  onPressed: () => _show(date: _move(_view, _date, -1)),
                ),
                IconButton(
                  tooltip: t('Next ${_view.name}'),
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
              Wrap(
                spacing: 16,
                children: [_Legend(AppColors.primary, t('You booked')), _Legend(AppColors.doctor, t('Your patients'))],
              ),
            ErrorMessage(_error),
            for (final appointment in _appointments ?? const <Appointment>[])
              AppointmentRow(
                key: ValueKey(appointment.id),
                appointment: appointment,
                userId: userId,
                showYear: true,
                onTap: () => _select(appointment),
              ),
            if (_appointments?.isEmpty ?? false)
              EmptyState(
                t('No appointments this ${_view.name}.'),
                action: CurrentUser.instance.isPatient
                    ? TextButton(onPressed: () => context.go('/doctors'), child: Text(t('Find a specialist to book one')))
                    : null,
              ),
            if (_appointments == null && _error == null) Hint(t('Loading appointments…')),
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
