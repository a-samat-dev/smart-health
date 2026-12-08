import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../api/guardianship_api.dart';
import '../models/appointment.dart';
import '../utils/appointments.dart';
import '../widgets/appointment_list.dart';
import '../widgets/appointment_sheet.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

const _pageSize = 10;

/// The medical history: every visit that has started, latest first, as patient and as doctor. Each opens the
/// visit's details and medical record. With patientId a guardian sees their dependent's history, or with upcoming
/// the dependent's appointments still ahead, which they can reschedule or cancel.
class VisitsScreen extends StatefulWidget {
  const VisitsScreen({super.key, this.patientId, this.upcoming = false});

  final String? patientId;
  final bool upcoming;

  @override
  State<VisitsScreen> createState() => _VisitsScreenState();
}

class _VisitsScreenState extends State<VisitsScreen> {
  // Fixed when the list loads, so the pages after the first one cut the same list.
  DateTime _now = DateTime.now();
  List<Appointment> _items = const [];
  String? _nextCursor;
  bool _loading = true;
  Object? _error;
  String? _patientName;

  @override
  void initState() {
    super.initState();
    _load();
    if (widget.patientId != null) _loadPatientName();
  }

  Future<void> _loadPatientName() async {
    try {
      final found = (await GuardianshipApi.getGuardianships()).where((item) => item.dependent.id == widget.patientId);
      if (mounted && found.isNotEmpty) setState(() => _patientName = found.first.dependent.fullName);
    } catch (_) {
      // The title goes without the name.
    }
  }

  Future<void> _load({String? cursor}) async {
    setState(() {
      _loading = true;
      _error = null;
      if (cursor == null) _now = DateTime.now();
    });
    try {
      final page = widget.upcoming
          ? await AppointmentApi.getAppointments(
              patientId: widget.patientId, from: _now, sort: 'startTime,asc', size: _pageSize, cursor: cursor)
          : await AppointmentApi.getAppointments(
              patientId: widget.patientId, to: _now, sort: 'startTime,desc', size: _pageSize, cursor: cursor);
      if (!mounted) return;
      setState(() {
        _items = cursor == null ? page.items : [..._items, ...page.items];
        _nextCursor = page.nextCursor;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) {
    final userId = currentUserId;
    final name = _patientName ?? '…';
    final title = widget.patientId == null
        ? t('Medical history')
        : widget.upcoming
            ? t('Appointments of {name}', {'name': name})
            : t('Medical history of {name}', {'name': name});
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: PageBody(
        onRefresh: _load,
        children: [
          if (widget.patientId == null)
            Hint(t("Your visits, latest first, with the specialist's recommendations and documents"), padding: EdgeInsets.zero),
          ErrorMessage(_error),
          if (!_loading && _error == null && _items.isEmpty)
            widget.upcoming
                ? EmptyState(t('No upcoming appointments.'))
                : EmptyState(t('You have no visits yet.'), hint: t('After a visit starts, it appears here with its medical record.')),
          for (final appointment in _items)
            AppointmentRow(
              appointment: appointment,
              userId: userId,
              showYear: true,
              onTap: () async {
                if (!widget.upcoming) {
                  context.push('/visits/${appointment.id}');
                } else if (await showAppointmentSheet(context, appointment)) {
                  _load();
                }
              },
            ),
          if (_loading) Hint(t('Loading your visits…')),
          if (_nextCursor != null && !_loading) LoadMoreButton(loading: false, onPressed: () => _load(cursor: _nextCursor)),
        ],
      ),
    );
  }
}
