import 'doctor.dart';

/// A clinic's profile.
class Clinic {
  const Clinic({
    required this.id,
    required this.name,
    required this.description,
    required this.address,
    required this.contactEmail,
    required this.contactPhone,
    required this.website,
    required this.timeZone,
    required this.status,
    required this.adminIds,
    required this.doctorCount,
  });

  factory Clinic.fromJson(Map<String, dynamic> json) => Clinic(
        id: json['id'] as String,
        name: json['name'] as String,
        description: json['description'] as String,
        address: Address.fromJson(json['address'] as Map<String, dynamic>),
        contactEmail: json['contactEmail'] as String,
        contactPhone: json['contactPhone'] as String,
        website: json['website'] as String?,
        timeZone: json['timeZone'] as String,
        status: json['status'] as String,
        adminIds: (json['adminIds'] as List<dynamic>).cast<String>(),
        doctorCount: (json['doctorCount'] as num).toInt(),
      );

  final String id;
  final String name;
  final String description;
  final Address address;
  final String contactEmail;
  final String contactPhone;
  final String? website;

  /// Doctors' hours at the clinic are in it.
  final String timeZone;

  /// PENDING until an administrator approves it, ACTIVE, or INACTIVE.
  final String status;

  /// The user ids of those who manage the clinic.
  final List<String> adminIds;
  final int doctorCount;

  bool get isActive => status == 'ACTIVE';

  bool isManagedBy(String? userId) => adminIds.contains(userId);
}

/// A clinic's profile as the API takes it.
class ClinicProfile {
  const ClinicProfile({
    required this.name,
    required this.description,
    required this.address,
    required this.contactEmail,
    required this.contactPhone,
    required this.website,
    required this.timeZone,
  });

  final String name;
  final String description;
  final Address address;
  final String contactEmail;
  final String contactPhone;
  final String? website;
  final String timeZone;

  Map<String, dynamic> toJson() => {
        'name': name,
        'description': description,
        'address': address.toJson(),
        'contactEmail': contactEmail,
        'contactPhone': contactPhone,
        'website': website,
        'timeZone': timeZone,
      };
}

/// A doctor working at a clinic, with their hours there in the clinic's time zone.
class ClinicDoctor {
  const ClinicDoctor({
    required this.clinicId,
    required this.clinicName,
    required this.clinicStatus,
    required this.clinicAddress,
    required this.doctorId,
    required this.doctorName,
    required this.specializations,
    required this.workStart,
    required this.workEnd,
    required this.daysOff,
    required this.timeZone,
    required this.createdAt,
  });

  factory ClinicDoctor.fromJson(Map<String, dynamic> json) {
    final hours = json['workingHours'] as Map<String, dynamic>;
    return ClinicDoctor(
      clinicId: json['clinicId'] as String,
      clinicName: json['clinicName'] as String,
      clinicStatus: json['clinicStatus'] as String,
      clinicAddress: Address.fromJson(json['clinicAddress'] as Map<String, dynamic>),
      doctorId: json['doctorId'] as String,
      doctorName: json['doctorName'] as String,
      specializations: json['specializations'] as String,
      workStart: (hours['start'] as String).substring(0, 5),
      workEnd: (hours['end'] as String).substring(0, 5),
      daysOff: (json['daysOff'] as List<dynamic>).cast<String>(),
      timeZone: json['timeZone'] as String,
      createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
    );
  }

  final String clinicId;
  final String clinicName;
  final String clinicStatus;
  final Address clinicAddress;
  final String doctorId;
  final String doctorName;

  /// Such as "Cardiologist, Dermatologist".
  final String specializations;

  /// HH:mm in the clinic's time zone.
  final String workStart;
  final String workEnd;
  final List<String> daysOff;
  final String timeZone;
  final DateTime createdAt;
}

/// A clinic inviting a doctor (INVITATION), or a doctor asking to join a clinic (APPLICATION).
class MembershipRequest {
  const MembershipRequest({
    required this.id,
    required this.clinicId,
    required this.clinicName,
    required this.doctorId,
    required this.doctorName,
    required this.direction,
    required this.status,
    required this.message,
    required this.createdAt,
  });

  factory MembershipRequest.fromJson(Map<String, dynamic> json) => MembershipRequest(
        id: json['id'] as String,
        clinicId: json['clinicId'] as String,
        clinicName: json['clinicName'] as String,
        doctorId: json['doctorId'] as String,
        doctorName: json['doctorName'] as String,
        direction: json['direction'] as String,
        status: json['status'] as String,
        message: json['message'] as String?,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final String id;
  final String clinicId;
  final String clinicName;
  final String doctorId;
  final String doctorName;
  final String direction;

  /// PENDING, ACCEPTED, DECLINED or CANCELLED.
  final String status;
  final String? message;
  final DateTime createdAt;

  bool get isInvitation => direction == 'INVITATION';
}

/// Something another service told the user.
class AppNotification {
  const AppNotification({
    required this.id,
    required this.title,
    required this.message,
    required this.link,
    required this.read,
    required this.createdAt,
    this.appointmentId,
    this.seriesId,
    this.scheduledAt,
    this.sentAt,
    this.timeZone = 'UTC',
  });

  factory AppNotification.fromJson(Map<String, dynamic> json) => AppNotification(
        id: json['id'] as String,
        title: json['title'] as String,
        message: json['message'] as String,
        link: json['link'] as String?,
        read: json['read'] as bool,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
        appointmentId: json['appointmentId'] as String?,
        seriesId: json['seriesId'] as String?,
        scheduledAt: json['scheduledAt'] == null ? null : DateTime.parse(json['scheduledAt'] as String).toLocal(),
        sentAt: json['sentAt'] == null ? null : DateTime.parse(json['sentAt'] as String).toLocal(),
        timeZone: json['timeZone'] as String? ?? 'UTC',
      );

  final String id;
  final String title;
  final String message;

  /// A web app path, such as /clinics/{id}; the app opens its own screen for it.
  final String? link;
  final bool read;
  final DateTime createdAt;
  final String? appointmentId;
  final String? seriesId;
  final DateTime? scheduledAt;
  final DateTime? sentAt;
  final String timeZone;

  AppNotification markedRead() =>
      AppNotification(id: id, title: title, message: message, link: link, read: true, createdAt: createdAt,
          appointmentId: appointmentId, seriesId: seriesId, scheduledAt: scheduledAt, sentAt: sentAt, timeZone: timeZone);
}
