import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/appointment_api.dart';
import '../models/appointment.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import 'common.dart';

/// Shows an appointment's details, with rescheduling and cancelling while it is still ahead, and a way to its
/// medical record once it has started. Resolves to true when the appointment was cancelled.
Future<bool> showAppointmentSheet(BuildContext context, Appointment appointment) async =>
    await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => _AppointmentSheet(appointment: appointment, parentContext: context),
    ) ??
    false;

class _AppointmentSheet extends StatefulWidget {
  const _AppointmentSheet({required this.appointment, required this.parentContext});

  final Appointment appointment;

  // Links leave the sheet, so they navigate from the screen under it, switching tabs where needed.
  final BuildContext parentContext;

  @override
  State<_AppointmentSheet> createState() => _AppointmentSheetState();
}

class _AppointmentSheetState extends State<_AppointmentSheet> {
  bool _confirming = false;
  bool _cancelling = false;
  Object? _error;

  Future<void> _cancel() async {
    setState(() {
      _cancelling = true;
      _error = null;
    });
    try {
      await AppointmentApi.deleteAppointment(widget.appointment.id);
      if (mounted) Navigator.of(context).pop(true);
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _cancelling = false;
        });
      }
    }
  }

  void _leaveTo(String path) {
    Navigator.of(context).pop(false);
    widget.parentContext.go(path);
  }

  @override
  Widget build(BuildContext context) {
    final appointment = widget.appointment;
    final userId = currentUserId;
    final asPatient = appointment.isPatient(userId);
    final isAhead = !appointment.hasStarted;
    return SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(appointment.otherParty(userId), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
          const SizedBox(height: 12),
          DetailsList([
            ('When', Text('${formatLongDate(appointment.startTime)}\n${formatTimeRange(appointment.startTime, appointment.endTime)}')),
            ('Specialization', Text(appointment.specializationName)),
            (
              'Where',
              appointment.clinicId == null
                  ? const Text("The doctor's own practice")
                  : InkWell(
                      onTap: () => _leaveTo('/clinics/${appointment.clinicId}'),
                      child: Text(appointment.clinicName!,
                          style: TextStyle(color: roleColor(true), decoration: TextDecoration.underline)),
                    )
            ),
            (
              asPatient ? 'Doctor' : 'Patient',
              asPatient
                  ? InkWell(
                      onTap: () => _leaveTo('/doctors/${appointment.doctorId}'),
                      child: Text('Dr. ${appointment.doctorName}',
                          style: TextStyle(color: roleColor(true), decoration: TextDecoration.underline)),
                    )
                  : Text(appointment.clientName)
            ),
            ('Notes', appointment.notes == null ? const EmptyValue('None') : Text(appointment.notes!)),
            ('Booked', Text(DateFormat.yMMMd().add_jm().format(appointment.createdAt))),
          ]),
          ErrorMessage(_error),
          if (!isAhead) ...[
            const Hint('This visit has already started, so it can no longer be changed.'),
            FilledButton(
              onPressed: () => _leaveTo('/visits/${appointment.id}'),
              child: Text(asPatient ? 'Open the medical record' : 'Fill in the medical record'),
            ),
          ],
          if (isAhead && !asPatient) const Hint('You can fill in the medical record once the visit has started.'),
          if (isAhead && !_confirming) ...[
            const SizedBox(height: 8),
            FilledButton(
              onPressed: () => _leaveTo('/doctors/${appointment.doctorId}/book?appointment=${appointment.id}'),
              child: const Text('Reschedule'),
            ),
            const SizedBox(height: 8),
            OutlinedButton(onPressed: () => setState(() => _confirming = true), child: const Text('Cancel appointment')),
          ],
          if (isAhead && _confirming)
            ConfirmBox(
              question: 'Cancel this appointment? Its slot becomes free for others.',
              confirmLabel: 'Yes, cancel it',
              busyLabel: 'Cancelling…',
              busy: _cancelling,
              onConfirm: _cancel,
              onCancel: () => setState(() => _confirming = false),
            ),
        ],
      ),
    );
  }
}
