import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/appointment_api.dart';
import '../auth/current_user.dart';
import '../models/appointment.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import 'common.dart';
import '../i18n/language.dart';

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
            (t('When'), Text('${formatLongDate(appointment.startTime)}\n${formatTimeRange(appointment.startTime, appointment.endTime)}')),
            (t('Specialization'), Text(appointment.specializationName)),
            (
              t('Where'),
              appointment.clinicId == null
                  ? Text(t("The specialist's own practice"))
                  : InkWell(
                      onTap: () => _leaveTo('/clinics/${appointment.clinicId}'),
                      child: Text(appointment.clinicName!,
                          style: TextStyle(color: roleColor(true), decoration: TextDecoration.underline)),
                    )
            ),
            (
              asPatient ? t('Specialist') : t('Patient'),
              asPatient
                  ? InkWell(
                      onTap: () => _leaveTo('/doctors/${appointment.doctorId}'),
                      child: Text(t('Dr. {name}', {'name': appointment.doctorName}),
                          style: TextStyle(color: roleColor(true), decoration: TextDecoration.underline)),
                    )
                  : Text(appointment.clientName)
            ),
            // A guardian sees which dependent.
            if (appointment.isForDependent(userId)) (t('Patient'), Text(appointment.clientName)),
            (t('Notes'), appointment.notes == null ? EmptyValue(t('None')) : Text(appointment.notes!)),
            (t('Booked'), Text(DateFormat.yMMMd().add_jm().format(appointment.createdAt))),
          ]),
          ErrorMessage(_error),
          if (!isAhead) ...[
            Hint(t('This visit has already started, so it can no longer be changed.')),
            FilledButton(
              onPressed: () => _leaveTo('/visits/${appointment.id}'),
              child: Text(asPatient ? t('Open the medical record') : t('Fill in the medical record')),
            ),
          ],
          if (isAhead && !asPatient) Hint(t('You can fill in the medical record once the visit has started.')),
          if (isAhead && !_confirming) ...[
            const SizedBox(height: 8),
            // Patients under 18 only cancel; their guardian reschedules.
            if (!(CurrentUser.instance.isMinor && appointment.clientId == userId)) ...[
              FilledButton(
                onPressed: () => _leaveTo('/doctors/${appointment.doctorId}/book?appointment=${appointment.id}'),
                child: Text(t('Reschedule')),
              ),
              const SizedBox(height: 8),
            ],
            OutlinedButton(onPressed: () => setState(() => _confirming = true), child: Text(t('Cancel appointment'))),
          ],
          if (isAhead && _confirming)
            ConfirmBox(
              question: t('Cancel this appointment? Its slot becomes free for others.'),
              confirmLabel: t('Yes, cancel it'),
              busyLabel: t('Cancelling…'),
              busy: _cancelling,
              onConfirm: _cancel,
              onCancel: () => setState(() => _confirming = false),
            ),
        ],
      ),
    );
  }
}
