import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/api_error.dart';
import '../api/appointment_api.dart';
import '../api/clinic_api.dart';
import '../api/doctor_api.dart';
import '../api/token_storage.dart';
import '../models/appointment.dart';
import '../models/clinic.dart';
import '../models/doctor.dart';
import '../theme.dart';
import '../utils/dates.dart';
import '../utils/time_zones.dart';
import '../widgets/common.dart';
import '../widgets/time_grid.dart';
import 'appointments_screen.dart';

/// A doctor's week of slots at one place, to book one: their own practice, or a clinic they work at (clinicId picks
/// it). With rescheduleId it moves that appointment to another slot at the same place instead.
class BookingScreen extends StatefulWidget {
  const BookingScreen({super.key, required this.doctorId, this.rescheduleId, this.clinicId});

  final String doctorId;
  final String? rescheduleId;
  final String? clinicId;

  @override
  State<BookingScreen> createState() => _BookingScreenState();
}

class _BookingScreenState extends State<BookingScreen> {
  Doctor? _doctor;
  Appointment? _appointment;
  late String? _clinicId = widget.clinicId;
  List<ClinicDoctor> _clinics = const [];
  Object? _loadError;
  DateTime _weekStart = startOfWeek(DateTime.now());
  List<Slot>? _slots;
  Object? _slotsError;
  int _request = 0;

  bool get _isOwnSchedule => widget.doctorId == TokenStorage.instance.userId;

  @override
  void initState() {
    super.initState();
    _loadDoctor();
  }

  Future<void> _loadDoctor() async {
    try {
      final doctor = await DoctorApi.getDoctor(widget.doctorId);
      final appointment = widget.rescheduleId == null ? null : await AppointmentApi.getAppointment(widget.rescheduleId!);
      final clinics = await ClinicApi.getDoctorClinics(widget.doctorId).catchError((Object _) => <ClinicDoctor>[]);
      if (!mounted) return;
      setState(() {
        _doctor = doctor;
        _appointment = appointment;
        _clinics = clinics.where((membership) => membership.clinicStatus == 'ACTIVE').toList();
        if (appointment != null) {
          _weekStart = startOfWeek(appointment.startTime);
          // An appointment stays at its place when it moves.
          _clinicId = appointment.clinicId;
        }
      });
      await _loadSlots();
    } catch (error) {
      if (mounted) setState(() => _loadError = error);
    }
  }

  Future<void> _loadSlots() async {
    final request = ++_request;
    setState(() {
      _slots = null;
      _slotsError = null;
    });
    try {
      final slots = await AppointmentApi.getSlots(widget.doctorId, _weekStart, addDays(_weekStart, 7), clinicId: _clinicId);
      if (mounted && request == _request) setState(() => _slots = slots);
    } catch (error) {
      if (mounted && request == _request) setState(() => _slotsError = error);
    }
  }

  void _showWeek(DateTime weekStart) {
    setState(() => _weekStart = weekStart);
    _loadSlots();
  }

  Future<void> _choose(Slot slot) async {
    final saved = await showModalBottomSheet<Appointment>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) =>
          _BookingSheet(doctor: _doctor!, clinicId: _clinicId, slot: slot, appointment: _appointment, onTaken: _loadSlots),
    );
    if (saved != null && mounted) {
      context.go(
        '/appointments',
        extra: AppointmentFocus(
          saved.startTime,
          '${_appointment == null ? 'Booked for' : 'Moved to'} ${formatLongDate(saved.startTime)}, '
          '${formatTimeRange(saved.startTime, saved.endTime)}, with Dr. ${saved.doctorName}'
          '${saved.clinicName == null ? '' : ' at ${saved.clinicName}'}.',
        ),
      );
    }
  }

  List<GridItem> _items() => [
        for (final slot in _slots ?? const <Slot>[])
          () {
            final isCurrent = _appointment?.startTime == slot.startTime;
            final bookable = slot.available && !_isOwnSchedule;
            return GridItem(
              key: slot.startTime.toIso8601String(),
              start: slot.startTime,
              end: slot.endTime,
              label: isCurrent ? 'Current' : slot.available ? formatTime(slot.startTime) : 'Booked',
              color: isCurrent ? AppColors.current : slot.available ? AppColors.accent : AppColors.muted,
              background: isCurrent ? AppColors.currentSoft : slot.available ? AppColors.accentSoft : AppColors.taken,
              onTap: bookable ? () => _choose(slot) : null,
              semanticLabel: '${formatTimeRange(slot.startTime, slot.endTime)}${slot.available ? ', free' : ', booked'}',
            );
          }(),
      ];

  @override
  Widget build(BuildContext context) {
    final doctor = _doctor;
    if (doctor == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Book an appointment')),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _loadError == null ? const Hint("Loading the doctor's schedule…") : ErrorMessage(_loadError),
        ),
      );
    }
    final items = _items();
    final isCurrentWeek = !_weekStart.isAfter(startOfWeek(DateTime.now()));
    final clinic = _clinics.where((membership) => membership.clinicId == _clinicId).firstOrNull;
    // The place's own address, hours and time zone: the clinic's, or the doctor's practice.
    final address = clinic?.clinicAddress ?? doctor.address;
    final daysOff = clinic?.daysOff ?? doctor.daysOff;
    final timeZone = clinic?.timeZone ?? doctor.timeZone;
    final hours = clinic == null ? '${doctor.workStart} – ${doctor.workEnd}' : '${clinic.workStart} – ${clinic.workEnd}';
    return Scaffold(
      appBar: AppBar(
        title: Text(_isOwnSchedule
            ? 'Your schedule'
            : '${_appointment == null ? 'Book' : 'Reschedule with'} Dr. ${doctor.fullName}'),
      ),
      body: PageBody(
        onRefresh: _loadSlots,
        children: [
          Hint('${doctor.specializations.map((s) => s.name).join(', ')} · ${clinic == null ? '' : '${clinic.clinicName}, '}'
              '${address.street} ${address.houseNumber}, ${address.city}', padding: EdgeInsets.zero),
          if (_clinics.isNotEmpty)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final option in _appointment != null ? [clinic] : [null, ..._clinics])
                  ChoiceChip(
                    label: Text(option == null ? 'Own practice · ${doctor.address.city}' : '${option.clinicName} · ${option.clinicAddress.city}'),
                    selected: option?.clinicId == _clinicId,
                    onSelected: _appointment != null
                        ? null
                        : (_) {
                            setState(() => _clinicId = option?.clinicId);
                            _loadSlots();
                          },
                  ),
              ],
            ),
          Row(
            children: [
              OutlinedButton(onPressed: () => _showWeek(startOfWeek(DateTime.now())), child: const Text('This week')),
              IconButton(
                tooltip: 'Previous week',
                icon: const Icon(Icons.chevron_left),
                onPressed: isCurrentWeek ? null : () => _showWeek(addDays(_weekStart, -7)),
              ),
              IconButton(
                tooltip: 'Next week',
                icon: const Icon(Icons.chevron_right),
                onPressed: () => _showWeek(addDays(_weekStart, 7)),
              ),
              Expanded(
                child: Text(formatWeekRange(_weekStart),
                    textAlign: TextAlign.right, style: const TextStyle(fontWeight: FontWeight.w700)),
              ),
            ],
          ),
          if (timeZone != deviceTimeZone)
            Hint('Times are in your time zone, $deviceTimeZone. The doctor works $hours in $timeZone there.',
                padding: EdgeInsets.zero),
          Hint(
            _isOwnSchedule ? 'This is your own schedule. Patients book these slots.' : 'Tap a free slot to book it.',
            padding: EdgeInsets.zero,
          ),
          ErrorMessage(_slotsError),
          TimeGrid(
            days: [for (var i = 0; i < 7; i++) addDays(_weekStart, i)],
            items: items,
            // A day off shows as such unless the doctor still has slots on it, from an earlier schedule.
            dayNote: (day) =>
                daysOff.contains(dayOfWeek(day)) && !items.any((item) => isSameDay(item.start, day)) ? 'Day off' : null,
          ),
          if (_slots?.isEmpty ?? false) const EmptyState('No free slots this week. Try the next one.'),
          if (_slots == null && _slotsError == null) const Hint('Loading slots…'),
        ],
      ),
    );
  }
}

/// The chosen slot, with the specialization and notes, to book it or to move the appointment there.
class _BookingSheet extends StatefulWidget {
  const _BookingSheet(
      {required this.doctor, required this.clinicId, required this.slot, required this.appointment, required this.onTaken});

  final Doctor doctor;

  /// The clinic to book at; null for the doctor's own practice.
  final String? clinicId;
  final Slot slot;
  final Appointment? appointment;

  /// Called when someone else booked the slot first, to show the week as it is now.
  final VoidCallback onTaken;

  @override
  State<_BookingSheet> createState() => _BookingSheetState();
}

class _BookingSheetState extends State<_BookingSheet> {
  late int? _specializationId = widget.doctor.specializations.firstOrNull?.id;
  late final _notes = TextEditingController(text: widget.appointment?.notes);
  bool _saving = false;
  Object? _error;

  @override
  void dispose() {
    _notes.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    setState(() {
      _saving = true;
      _error = null;
    });
    final notes = _notes.text.trim().isEmpty ? null : _notes.text.trim();
    try {
      final saved = widget.appointment == null
          ? await AppointmentApi.createAppointment(
              doctorId: widget.doctor.userId,
              clinicId: widget.clinicId,
              specializationId: _specializationId!,
              startTime: widget.slot.startTime,
              notes: notes,
            )
          : await AppointmentApi.updateAppointment(widget.appointment!.id, startTime: widget.slot.startTime, notes: notes);
      if (mounted) Navigator.of(context).pop(saved);
    } catch (error) {
      if (error is ApiError && error.status == 409) widget.onTaken();
      if (mounted) {
        setState(() {
          _error = error;
          _saving = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final doctor = widget.doctor;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(formatLongDate(widget.slot.startTime), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
            Text(formatTimeRange(widget.slot.startTime, widget.slot.endTime),
                style: const TextStyle(fontSize: 18, color: AppColors.primary, fontWeight: FontWeight.w700)),
            const SizedBox(height: 12),
            if (widget.appointment != null)
              Hint(widget.appointment!.specializationName)
            else if (doctor.specializations.length > 1)
              DropdownButtonFormField<int>(
                initialValue: _specializationId,
                decoration: const InputDecoration(labelText: 'Specialization'),
                items: [for (final s in doctor.specializations) DropdownMenuItem(value: s.id, child: Text(s.name))],
                onChanged: (value) => setState(() => _specializationId = value),
              )
            else
              Hint(doctor.specializations.firstOrNull?.name ?? ''),
            const SizedBox(height: 12),
            TextField(
              controller: _notes,
              minLines: 3,
              maxLines: 5,
              maxLength: 1000,
              decoration: const InputDecoration(
                labelText: 'Notes for the doctor (optional)',
                hintText: 'Symptoms, questions, anything the doctor should know',
                alignLabelWithHint: true,
              ),
            ),
            ErrorMessage(_error),
            FilledButton(
              onPressed: _saving ? null : _save,
              child: Text(_saving ? 'Saving…' : widget.appointment == null ? 'Book appointment' : 'Move appointment'),
            ),
            const SizedBox(height: 8),
            OutlinedButton(onPressed: _saving ? null : () => Navigator.of(context).pop(), child: const Text('Cancel')),
          ],
        ),
      ),
    );
  }
}
