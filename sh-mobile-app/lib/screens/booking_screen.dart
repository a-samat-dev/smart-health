import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/api_error.dart';
import '../api/appointment_api.dart';
import '../api/clinic_api.dart';
import '../api/doctor_api.dart';
import '../api/guardianship_api.dart';
import '../api/token_storage.dart';
import '../auth/current_user.dart';
import '../models/appointment.dart';
import '../models/clinic.dart';
import '../models/doctor.dart';
import '../models/guardianship.dart';
import '../theme.dart';
import '../utils/dates.dart';
import '../utils/time_zones.dart';
import '../widgets/common.dart';
import '../widgets/time_grid.dart';
import 'appointments_screen.dart';
import '../i18n/language.dart';

/// A doctor's week of slots at one place, to book one: their own practice, or a clinic they work at (clinicId picks
/// it). With rescheduleId it moves that appointment to another slot at the same place instead. Guardians book for
/// themselves or a dependent; patients under 18 cannot book.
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

  /// Patients under 18 only look: a guardian books for them.
  bool get _mustAskGuardian => CurrentUser.instance.isMinor && widget.rescheduleId == null;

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
          t('${_appointment == null ? 'Booked for' : 'Moved to'} {date}, {time}, with Dr. {name}${saved.clinicName == null ? '' : ' at {clinic}'}.', {
            'date': formatLongDate(saved.startTime),
            'time': formatTimeRange(saved.startTime, saved.endTime),
            'name': saved.doctorName,
            'clinic': saved.clinicName,
          }),
        ),
      );
    }
  }

  List<GridItem> _items() => [
        for (final slot in _slots ?? const <Slot>[])
          () {
            final isCurrent = _appointment?.startTime == slot.startTime;
            final bookable = slot.available && !_isOwnSchedule && !_mustAskGuardian;
            return GridItem(
              key: slot.startTime.toIso8601String(),
              start: slot.startTime,
              end: slot.endTime,
              label: isCurrent ? t('Current') : slot.available ? formatTime(slot.startTime) : t('Booked'),
              color: isCurrent ? AppColors.current : slot.available ? AppColors.accent : AppColors.muted,
              background: isCurrent ? AppColors.currentSoft : slot.available ? AppColors.accentSoft : AppColors.taken,
              onTap: bookable ? () => _choose(slot) : null,
              semanticLabel: '${formatTimeRange(slot.startTime, slot.endTime)}, ${slot.available ? t('free') : t('booked')}',
            );
          }(),
      ];

  @override
  Widget build(BuildContext context) {
    final doctor = _doctor;
    if (doctor == null) {
      return Scaffold(
        appBar: AppBar(title: Text(t('Book an appointment'))),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _loadError == null ? Hint(t("Loading the specialist's schedule…")) : ErrorMessage(_loadError),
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
            ? t('Your schedule')
            : '${_appointment == null ? t('Book with') : t('Reschedule with')} ${t('Dr. {name}', {'name': doctor.fullName})}'),
      ),
      body: PageBody(
        onRefresh: _loadSlots,
        children: [
          Hint('${doctor.specializations.map((s) => s.name).join(', ')} · ${clinic == null ? '' : '${clinic.clinicName}, '}${address.street} ${address.houseNumber}, ${address.city}', padding: EdgeInsets.zero),
          if (_clinics.isNotEmpty)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final option in _appointment != null ? [clinic] : [null, ..._clinics])
                  ChoiceChip(
                    label: Text(option == null ? '${t('Own practice')} · ${doctor.address.city}' : '${option.clinicName} · ${option.clinicAddress.city}'),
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
              OutlinedButton(onPressed: () => _showWeek(startOfWeek(DateTime.now())), child: Text(t('This week'))),
              IconButton(
                tooltip: t('Previous week'),
                icon: const Icon(Icons.chevron_left),
                onPressed: isCurrentWeek ? null : () => _showWeek(addDays(_weekStart, -7)),
              ),
              IconButton(
                tooltip: t('Next week'),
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
            Hint(t('Times are in your time zone, {zone}. The specialist works {hours} in {placeZone} there.', {'zone': deviceTimeZone, 'hours': hours, 'placeZone': timeZone}),
                padding: EdgeInsets.zero),
          Hint(
            _isOwnSchedule
                ? t('This is your own schedule. Patients book these slots.')
                : _mustAskGuardian
                    ? t('Patients under 18 cannot book appointments themselves. A guardian books for you.')
                    : t('Tap a free slot to book it.'),
            padding: EdgeInsets.zero,
          ),
          ErrorMessage(_slotsError),
          TimeGrid(
            days: [for (var i = 0; i < 7; i++) addDays(_weekStart, i)],
            items: items,
            // A day off shows as such unless the doctor still has slots on it, from an earlier schedule.
            dayNote: (day) =>
                daysOff.contains(dayOfWeek(day)) && !items.any((item) => isSameDay(item.start, day)) ? t('Day off') : null,
          ),
          if (_slots?.isEmpty ?? false) EmptyState(t('No free slots this week. Try the next one.')),
          if (_slots == null && _slotsError == null) Hint(t('Loading slots…')),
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

  /// The dependents a guardian can book for; the appointment is for the user while _patientId is null.
  List<Person> _dependents = const [];
  String? _patientId;

  @override
  void initState() {
    super.initState();
    if (widget.appointment == null) {
      GuardianshipApi.getDependents(TokenStorage.instance.userId!)
          .then((dependents) => mounted ? setState(() => _dependents = dependents) : null)
          .catchError((Object _) => null);
    }
  }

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
              patientId: _patientId,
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
            if (_dependents.isNotEmpty) ...[
              DropdownButtonFormField<String?>(
                initialValue: _patientId,
                decoration: InputDecoration(labelText: t('Patient')),
                items: [
                  DropdownMenuItem(value: null, child: Text(t('Myself'))),
                  for (final dependent in _dependents) DropdownMenuItem(value: dependent.id, child: Text(dependent.fullName)),
                ],
                onChanged: (value) => setState(() => _patientId = value),
              ),
              const SizedBox(height: 12),
            ],
            if (widget.appointment != null)
              Hint(t(widget.appointment!.specializationName))
            else if (doctor.specializations.length > 1)
              DropdownButtonFormField<int>(
                initialValue: _specializationId,
                decoration: InputDecoration(labelText: t('Specialization')),
                items: [for (final s in doctor.specializations) DropdownMenuItem(value: s.id, child: Text(t(s.name)))],
                onChanged: (value) => setState(() => _specializationId = value),
              )
            else
              Hint(t(doctor.specializations.firstOrNull?.name ?? '')),
            const SizedBox(height: 12),
            TextField(
              controller: _notes,
              minLines: 3,
              maxLines: 5,
              maxLength: 1000,
              decoration: InputDecoration(
                labelText: t('Notes for the specialist (optional)'),
                hintText: t('Symptoms, questions, anything the specialist should know'),
                alignLabelWithHint: true,
              ),
            ),
            ErrorMessage(_error),
            FilledButton(
              onPressed: _saving ? null : _save,
              child: Text(_saving ? t('Saving…') : widget.appointment == null ? t('Book appointment') : t('Move appointment')),
            ),
            const SizedBox(height: 8),
            OutlinedButton(onPressed: _saving ? null : () => Navigator.of(context).pop(), child: Text(t('Cancel'))),
          ],
        ),
      ),
    );
  }
}
