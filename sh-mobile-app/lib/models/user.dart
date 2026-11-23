/// The signed-in user's account.
class User {
  const User({
    required this.id,
    required this.email,
    required this.firstName,
    required this.lastName,
    required this.phoneNumber,
    required this.dateOfBirth,
    required this.isDoctor,
    required this.roles,
    required this.hasProfilePicture,
    required this.createdAt,
    this.language = 'RU',
    this.minor = false,
  });

  factory User.fromJson(Map<String, dynamic> json) => User(
        id: json['id'] as String,
        email: json['email'] as String,
        firstName: json['firstName'] as String,
        lastName: json['lastName'] as String,
        phoneNumber: json['phoneNumber'] as String?,
        dateOfBirth: json['dateOfBirth'] == null ? null : DateTime.parse(json['dateOfBirth'] as String),
        isDoctor: json['type'] == 'DOCTOR',
        roles: (json['roles'] as List<dynamic>? ?? const []).cast<String>(),
        hasProfilePicture: json['hasProfilePicture'] as bool? ?? false,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
        language: json['language'] as String? ?? 'RU',
        minor: json['minor'] as bool? ?? false,
      );

  final String id;
  final String email;
  final String firstName;
  final String lastName;
  final String? phoneNumber;

  /// A calendar date without a time zone.
  final DateTime? dateOfBirth;
  final bool isDoctor;

  /// Such as DOCTOR, CLINIC_ADMIN and ADMIN; empty for a patient.
  final List<String> roles;
  final bool hasProfilePicture;
  final DateTime createdAt;

  /// EN or RU: the language of the app and of the user's notifications.
  final String language;

  /// Under 18: a guardian books for them, and they cannot become a doctor or a clinic admin.
  final bool minor;

  bool get isClinicAdmin => roles.contains('CLINIC_ADMIN');

  bool get isAdmin => roles.contains('ADMIN');

  User withoutPicture() => User(
        id: id,
        email: email,
        firstName: firstName,
        lastName: lastName,
        phoneNumber: phoneNumber,
        dateOfBirth: dateOfBirth,
        isDoctor: isDoctor,
        roles: roles,
        hasProfilePicture: false,
        createdAt: createdAt,
        language: language,
        minor: minor,
      );
}
