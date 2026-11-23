import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:timezone/timezone.dart' as tz;

import '../api/appointment_api.dart';
import '../api/notification_api.dart';
import '../models/appointment.dart';
import '../models/clinic.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../utils/time_zones.dart';
import 'common.dart';
import 'notification_appointment.dart';
import 'search_picker.dart';
import '../i18n/language.dart';

Future<bool> showReminderForm(BuildContext context, {AppNotification? notification, String scope = 'ONE'}) async =>
    await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => _ReminderForm(notification: notification, scope: scope),
    ) ??
    false;

class _ReminderForm extends StatefulWidget {
  const _ReminderForm({this.notification, required this.scope});
  final AppNotification? notification;
  final String scope;

  @override
  State<_ReminderForm> createState() => _ReminderFormState();
}

class _ReminderFormState extends State<_ReminderForm> {
  final _form = GlobalKey<FormState>();
  late final _title = TextEditingController(text: widget.notification?.title);
  late final _message = TextEditingController(text: widget.notification?.message);
  late String _zone;
  late DateTime _date;
  late TimeOfDay _time;
  late DateTime _until;
  int _everyDays = 0;
  Appointment? _appointment;
  bool _saving = false;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _zone = widget.notification?.timeZone ?? deviceTimeZone;
    final initial = tz.TZDateTime.from(
      widget.notification?.scheduledAt ?? DateTime.now().add(const Duration(hours: 1)),
      tz.getLocation(_zone),
    );
    _date = DateTime(initial.year, initial.month, initial.day);
    _time = TimeOfDay(hour: initial.hour, minute: initial.minute);
    _until = addDays(_date, 7);
  }

  @override
  void dispose() {
    _title.dispose();
    _message.dispose();
    super.dispose();
  }

  Future<void> _pickDate({bool end = false}) async {
    final picked = await showDatePicker(
      context: context,
      initialDate: end ? _until : _date,
      firstDate: DateTime(2020),
      lastDate: DateTime(2100),
    );
    if (picked != null && mounted) setState(() => end ? _until = picked : _date = picked);
  }

  Future<void> _pickTime() async {
    final picked = await showTimePicker(context: context, initialTime: _time);
    if (picked != null && mounted) setState(() => _time = picked);
  }

  Future<void> _pickAppointment() async {
    final appointment = await showModalBottomSheet<Appointment>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => const _AppointmentPicker(),
    );
    if (appointment != null && mounted) setState(() => _appointment = appointment);
  }

  Future<void> _save() async {
    if (!_form.currentState!.validate()) return;
    setState(() {
      _saving = true;
      _error = null;
    });
    final when = tz.TZDateTime(tz.getLocation(_zone), _date.year, _date.month, _date.day, _time.hour, _time.minute);
    final values = <String, Object?>{
      'title': _title.text.trim(),
      'message': _message.text.trim(),
      'scheduledAt': when.toUtc().toIso8601String(),
      'timeZone': _zone,
      'appointmentId': widget.notification?.appointmentId ?? _appointment?.id,
      if (widget.notification == null && _everyDays != 0) ...{
        'repeatUntil': DateFormat('yyyy-MM-dd').format(_until),
        'repeatEveryDays': _everyDays,
      },
    };
    try {
      if (widget.notification == null) {
        await NotificationApi.createReminder(values);
      } else {
        await NotificationApi.updateReminder(widget.notification!.id, values, scope: widget.scope);
      }
      if (mounted) Navigator.of(context).pop(true);
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _saving = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => SingleChildScrollView(
    padding: EdgeInsets.fromLTRB(20, 20, 20, MediaQuery.viewInsetsOf(context).bottom + 24),
    child: Form(
      key: _form,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            widget.notification == null ? t('New notification') : t('Edit notification'),
            style: Theme.of(context).textTheme.titleLarge,
          ),
          if (widget.scope == 'SERIES') Hint(t('Changes apply to all remaining notifications in this series.')),
          const SizedBox(height: 16),
          TextFormField(
            controller: _title,
            maxLength: 200,
            decoration: InputDecoration(labelText: t('Title')),
            validator: (value) => value == null || value.trim().isEmpty ? t('Enter a title') : null,
          ),
          TextFormField(
            controller: _message,
            minLines: 2,
            maxLines: 5,
            maxLength: 1000,
            decoration: InputDecoration(labelText: t('Message')),
            validator: (value) => value == null || value.trim().isEmpty ? t('Enter a message') : null,
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: PickerField(
                  label: t('Date'),
                  value: DateFormat.yMMMd().format(_date),
                  onTap: _saving ? null : _pickDate,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: PickerField(label: t('Time'), value: _time.format(context), onTap: _saving ? null : _pickTime),
              ),
            ],
          ),
          const SizedBox(height: 12),
          PickerField(
            label: t('Time zone'),
            value: _zone,
            onTap: _saving
                ? null
                : () async {
                    final zone = await showSearchPicker(
                      context,
                      title: t('Time zone'),
                      options: allTimeZones(),
                      label: (zone) => zone,
                    );
                    if (zone != null && mounted) setState(() => _zone = zone);
                  },
          ),
          SizedBox(height: 12),
          if (widget.notification == null) ...[
            DropdownButtonFormField<int>(
              initialValue: _everyDays,
              isExpanded: true,
              decoration: InputDecoration(labelText: t('Repeat')),
              items: [
                DropdownMenuItem(value: 0, child: Text(t('Once'))),
                DropdownMenuItem(value: 1, child: Text(t('Daily'))),
                DropdownMenuItem(value: 7, child: Text(t('Weekly'))),
              ],
              onChanged: _saving ? null : (value) => setState(() => _everyDays = value!),
            ),
            if (_everyDays != 0) ...[
              const SizedBox(height: 12),
              PickerField(
                label: t('Repeat through'),
                value: DateFormat.yMMMd().format(_until),
                onTap: _saving ? null : () => _pickDate(end: true),
              ),
              Hint(t('The end date is included. At most 1000 notifications.')),
            ],
            const SizedBox(height: 12),
            PickerField(
              label: t('Appointment (optional)'),
              value: _appointment == null
                  ? t('Personal notification')
                  : '${t(_appointment!.specializationName)} · ${t('Dr. {name}', {'name': _appointment!.doctorName})}',
              onTap: _saving ? null : _pickAppointment,
            ),
            if (_appointment != null)
              TextButton(
                onPressed: _saving ? null : () => setState(() => _appointment = null),
                child: Text(t('Remove appointment link')),
              ),
          ] else if (widget.notification!.appointmentId != null)
            NotificationAppointment(appointmentId: widget.notification!.appointmentId!),
          ErrorMessage(_error),
          const SizedBox(height: 16),
          FilledButton(onPressed: _saving ? null : _save, child: Text(_saving ? t('Saving…') : t('Save notification'))),
          TextButton(onPressed: _saving ? null : () => Navigator.of(context).pop(), child: Text(t('Cancel'))),
        ],
      ),
    ),
  );
}

/// All of the patient's appointments remain reachable through search and cursor pagination.
class _AppointmentPicker extends StatefulWidget {
  const _AppointmentPicker();
  @override
  State<_AppointmentPicker> createState() => _AppointmentPickerState();
}

class _AppointmentPickerState extends State<_AppointmentPicker> {
  List<Appointment> _items = [];
  String? _cursor;
  String _query = '';
  bool _loading = false;
  Object? _error;
  Timer? _search;
  int _version = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _search?.cancel();
    super.dispose();
  }

  Future<void> _load({bool more = false}) async {
    final version = ++_version;
    setState(() {
      _loading = true;
      _error = null;
      if (!more) _items = [];
    });
    try {
      final page = await AppointmentApi.getAppointments(
        sort: 'startTime,desc',
        specialization: _query,
        cursor: more ? _cursor : null,
        size: 20,
      );
      if (!mounted || version != _version) return;
      setState(() {
        _items = [...(more ? _items : <Appointment>[]), ...page.items.where((a) => a.isPatient(currentUserId))];
        _cursor = page.nextCursor;
      });
    } catch (error) {
      if (mounted && version == _version) setState(() => _error = error);
    }
    if (mounted && version == _version) setState(() => _loading = false);
  }

  @override
  Widget build(BuildContext context) => SafeArea(
    child: Column(
      children: [
        Padding(
          padding: const EdgeInsets.all(16),
          child: TextField(
            decoration: InputDecoration(labelText: t('Search appointments by specialization')),
            onChanged: (value) {
              _search?.cancel();
              _search = Timer(const Duration(milliseconds: 300), () {
                _query = value.trim();
                _load();
              });
            },
          ),
        ),
        ErrorMessage(_error),
        Expanded(
          child: ListView(
            children: [
              for (final appointment in _items)
                ListTile(
                  title: Text('${t(appointment.specializationName)} · ${t('Dr. {name}', {'name': appointment.doctorName})}'),
                  subtitle: Text(formatLongDate(appointment.startTime)),
                  onTap: () => Navigator.of(context).pop(appointment),
                ),
              if (_items.isEmpty && !_loading && _error == null) EmptyState(t('No appointments found.')),
              if (_loading) Hint(t('Loading appointments…')),
              if (_cursor != null && !_loading) LoadMoreButton(loading: false, onPressed: () => _load(more: true)),
            ],
          ),
        ),
      ],
    ),
  );
}
