import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../models/appointment.dart';
import '../utils/appointments.dart';
import '../widgets/appointment_list.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

const _pageSize = 10;

/// The medical history: every visit that has started, latest first, as patient and as doctor. Each opens the
/// visit's details and medical record.
class VisitsScreen extends StatefulWidget {
  const VisitsScreen({super.key});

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

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load({String? cursor}) async {
    setState(() {
      _loading = true;
      _error = null;
      if (cursor == null) _now = DateTime.now();
    });
    try {
      final page = await AppointmentApi.getAppointments(to: _now, sort: 'startTime,desc', size: _pageSize, cursor: cursor);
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
    return Scaffold(
      appBar: AppBar(title: Text(t('Medical history'))),
      body: PageBody(
        onRefresh: _load,
        children: [
          Hint(t("Your visits, latest first, with the doctor's recommendations and documents"), padding: EdgeInsets.zero),
          ErrorMessage(_error),
          if (!_loading && _error == null && _items.isEmpty)
            EmptyState(t('You have no visits yet.'), hint: t('After a visit starts, it appears here with its medical record.')),
          for (final appointment in _items)
            AppointmentRow(
              appointment: appointment,
              userId: userId,
              showYear: true,
              onTap: () => context.push('/visits/${appointment.id}'),
            ),
          if (_loading) Hint(t('Loading your visits…')),
          if (_nextCursor != null && !_loading) LoadMoreButton(loading: false, onPressed: () => _load(cursor: _nextCursor)),
        ],
      ),
    );
  }
}
