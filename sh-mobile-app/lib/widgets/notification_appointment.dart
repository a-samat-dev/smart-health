import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../models/appointment.dart';
import '../utils/dates.dart';

/// Loads a readable appointment label once, while always keeping the medical-record link available.
class NotificationAppointment extends StatefulWidget {
  const NotificationAppointment({super.key, required this.appointmentId});

  final String appointmentId;

  @override
  State<NotificationAppointment> createState() => _NotificationAppointmentState();
}

class _NotificationAppointmentState extends State<NotificationAppointment> {
  late Future<Appointment> _appointment;

  @override
  void initState() {
    super.initState();
    _appointment = AppointmentApi.getAppointment(widget.appointmentId);
  }

  @override
  void didUpdateWidget(NotificationAppointment oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.appointmentId != widget.appointmentId) {
      _appointment = AppointmentApi.getAppointment(widget.appointmentId);
    }
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<Appointment>(
    future: _appointment,
    builder: (context, snapshot) {
      final appointment = snapshot.data;
      return Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            appointment == null
                ? 'Appointment'
                : '${appointment.specializationName} · Dr. ${appointment.doctorName}\n${formatDate(appointment.startTime)}',
            style: const TextStyle(fontWeight: FontWeight.w700),
          ),
          TextButton.icon(
            onPressed: () => context.go('/visits/${widget.appointmentId}'),
            icon: const Icon(Icons.description_outlined),
            label: const Text('Open medical record'),
          ),
        ],
      );
    },
  );
}
