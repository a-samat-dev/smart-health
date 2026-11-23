import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../api/appointment_api.dart';
import '../models/appointment.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import 'common.dart';
import '../i18n/language.dart';

const _sorts = [
  ('createdAt,desc', 'Newest bookings first'),
  ('createdAt,asc', 'Oldest bookings first'),
  ('startTime,asc', 'Earliest appointments first'),
  ('startTime,desc', 'Latest appointments first'),
];
const _pageSize = 10;
const _searchDelay = Duration(milliseconds: 300);

/// The user's appointments as a list that loads a page at a time, with search by specialization, sorting and
/// a date range. version changes when an appointment was changed elsewhere, to load the list again.
class AppointmentList extends StatefulWidget {
  const AppointmentList({super.key, required this.version, required this.onSelect});

  final int version;
  final ValueChanged<Appointment> onSelect;

  @override
  State<AppointmentList> createState() => _AppointmentListState();
}

class _AppointmentListState extends State<AppointmentList> {
  Timer? _searchTimer;
  String _specialization = '';
  String _sort = _sorts.first.$1;
  DateTime? _from;
  DateTime? _to;
  List<Appointment> _items = const [];
  String? _nextCursor;
  bool _loading = true;
  Object? _error;
  int _request = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void didUpdateWidget(AppointmentList oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.version != widget.version) _load();
  }

  @override
  void dispose() {
    _searchTimer?.cancel();
    super.dispose();
  }

  // The "to" date counts as a whole day: the range ends at the start of the next day.
  Future<AppointmentPage> _fetch(String? cursor) => AppointmentApi.getAppointments(
        specialization: _specialization,
        sort: _sort,
        size: _pageSize,
        from: _from,
        to: _to == null ? null : addDays(_to!, 1),
        cursor: cursor,
      );

  Future<void> _load({bool more = false}) async {
    final request = ++_request;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final page = await _fetch(more ? _nextCursor : null);
      if (!mounted || request != _request) return;
      setState(() {
        _items = more ? [..._items, ...page.items] : page.items;
        _nextCursor = page.nextCursor;
      });
    } catch (error) {
      if (mounted && request == _request) setState(() => _error = error);
    }
    if (mounted && request == _request) setState(() => _loading = false);
  }

  Future<void> _pickDate(bool from) async {
    final picked = await showDatePicker(
      context: context,
      initialDate: (from ? _from : _to) ?? DateTime.now(),
      firstDate: from ? DateTime(2020) : _from ?? DateTime(2020),
      lastDate: from ? _to ?? DateTime(2100) : DateTime(2100),
    );
    if (picked != null) {
      setState(() => from ? _from = picked : _to = picked);
      _load();
    }
  }

  Widget _dateField(String label, DateTime? value, bool from) => InkWell(
        onTap: () => _pickDate(from),
        child: InputDecorator(
          decoration: InputDecoration(
            labelText: label,
            suffixIcon: value == null
                ? const Icon(Icons.calendar_today, size: 18)
                : IconButton(
                    tooltip: t('Clear'),
                    icon: const Icon(Icons.clear, size: 18),
                    onPressed: () {
                      setState(() => from ? _from = null : _to = null);
                      _load();
                    },
                  ),
          ),
          isEmpty: value == null,
          child: Text(value == null ? '' : DateFormat.yMMMd().format(value)),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final userId = currentUserId;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TextField(
          decoration: InputDecoration(
              labelText: t('Specialization'), hintText: t('Search, such as cardio'), prefixIcon: Icon(Icons.search)),
          onChanged: (value) {
            // Searches once the user stops typing, not on every key.
            _searchTimer?.cancel();
            _searchTimer = Timer(_searchDelay, () {
              _specialization = value.trim();
              _load();
            });
          },
        ),
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          initialValue: _sort,
          isExpanded: true,
          decoration: InputDecoration(labelText: t('Sort')),
          items: [for (final (value, label) in _sorts) DropdownMenuItem(value: value, child: Text(t(label)))],
          onChanged: (value) {
            setState(() => _sort = value!);
            _load();
          },
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(child: _dateField(t('From'), _from, true)),
            const SizedBox(width: 12),
            Expanded(child: _dateField(t('To'), _to, false)),
          ],
        ),
        ErrorMessage(_error),
        if (!_loading && _error == null && _items.isEmpty) EmptyState(t('No appointments match.')),
        const SizedBox(height: 8),
        for (final appointment in _items) ...[
          AppointmentRow(appointment: appointment, userId: userId, onTap: () => widget.onSelect(appointment)),
          const SizedBox(height: 8),
        ],
        if (_loading) Hint(t('Loading appointments…')),
        if (_nextCursor != null && !_loading) LoadMoreButton(loading: false, onPressed: () => _load(more: true)),
      ],
    );
  }
}

/// An appointment as a row: its date, the other person, the time and the specialization.
class AppointmentRow extends StatelessWidget {
  const AppointmentRow({super.key, required this.appointment, required this.userId, required this.onTap, this.showYear = false});

  final Appointment appointment;
  final String? userId;
  final VoidCallback onTap;
  final bool showYear;

  @override
  Widget build(BuildContext context) {
    final start = appointment.startTime;
    final asPatient = appointment.isPatient(userId);
    return Material(
      color: Theme.of(context).colorScheme.surface,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(10),
        side: const BorderSide(color: AppColors.border),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Container(
          decoration: BoxDecoration(border: Border(left: BorderSide(color: roleColor(asPatient), width: 4))),
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
          child: Row(
            children: [
              SizedBox(
                width: 48,
                child: Column(
                  children: [
                    Text('${start.day}', style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
                    Text((showYear ? DateFormat.yMMM() : DateFormat.MMM()).format(start).toUpperCase(),
                        textAlign: TextAlign.center, style: const TextStyle(fontSize: 11, color: AppColors.muted)),
                  ],
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(appointment.otherParty(userId), style: const TextStyle(fontWeight: FontWeight.w600)),
                    Text('${DateFormat.EEEE().format(start)}, ${formatTimeRange(start, appointment.endTime)}',
                        style: const TextStyle(fontSize: 13, color: AppColors.muted)),
                    const SizedBox(height: 4),
                    Tag(t(appointment.specializationName)),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right, color: AppColors.muted),
            ],
          ),
        ),
      ),
    );
  }
}
