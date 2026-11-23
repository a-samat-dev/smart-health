import '../i18n/language.dart';

/// An appointment, which the signed-in user has as its patient, its patient's guardian or its doctor.
class Appointment {
  const Appointment({
    required this.id,
    required this.doctorId,
    required this.doctorName,
    required this.clientId,
    required this.clientName,
    required this.specializationName,
    required this.clinicId,
    required this.clinicName,
    required this.startTime,
    required this.endTime,
    required this.notes,
    required this.createdAt,
  });

  factory Appointment.fromJson(Map<String, dynamic> json) => Appointment(
        id: json['id'] as String,
        doctorId: json['doctorId'] as String,
        doctorName: json['doctorName'] as String,
        clientId: json['clientId'] as String,
        clientName: json['clientName'] as String,
        specializationName: json['specializationName'] as String,
        clinicId: json['clinicId'] as String?,
        clinicName: json['clinicName'] as String?,
        startTime: DateTime.parse(json['startTime'] as String).toLocal(),
        endTime: DateTime.parse(json['endTime'] as String).toLocal(),
        notes: json['notes'] as String?,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final String id;
  final String doctorId;
  final String doctorName;
  final String clientId;
  final String clientName;
  final String specializationName;

  /// Where the visit is; null for the doctor's own practice.
  final String? clinicId;
  final String? clinicName;
  final DateTime startTime;
  final DateTime endTime;
  final String? notes;
  final DateTime createdAt;

  /// Whether the user sees it from the patient's side: as its patient or their guardian, not as its doctor.
  bool isPatient(String? userId) => doctorId != userId;

  /// Whether a guardian looks at their dependent's appointment.
  bool isForDependent(String? userId) => clientId != userId && doctorId != userId;

  /// The other person: the doctor for its patient and their guardians, the patient for its doctor.
  String otherParty(String? userId) => isPatient(userId) ? t('Dr. {name}', {'name': doctorName}) : clientName;

  bool get hasStarted => !startTime.isAfter(DateTime.now());
}

/// One page of appointments; nextCursor asks for the next one, and is null on the last.
class AppointmentPage {
  const AppointmentPage(this.items, this.nextCursor);

  factory AppointmentPage.fromJson(Map<String, dynamic> json) => AppointmentPage(
        (json['items'] as List<dynamic>).map((item) => Appointment.fromJson(item as Map<String, dynamic>)).toList(),
        json['nextCursor'] as String?,
      );

  final List<Appointment> items;
  final String? nextCursor;
}

/// One of a doctor's appointment slots.
class Slot {
  const Slot(this.startTime, this.endTime, this.available);

  factory Slot.fromJson(Map<String, dynamic> json) => Slot(
        DateTime.parse(json['startTime'] as String).toLocal(),
        DateTime.parse(json['endTime'] as String).toLocal(),
        json['available'] as bool,
      );

  final DateTime startTime;
  final DateTime endTime;
  final bool available;
}
