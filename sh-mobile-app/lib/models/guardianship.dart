/// Another user as a guardian or a dependent sees them.
class Person {
  const Person({required this.id, required this.firstName, required this.lastName, this.dateOfBirth});

  factory Person.fromJson(Map<String, dynamic> json) => Person(
        id: json['id'] as String,
        firstName: json['firstName'] as String,
        lastName: json['lastName'] as String,
        dateOfBirth: json['dateOfBirth'] == null ? null : DateTime.parse(json['dateOfBirth'] as String),
      );

  final String id;
  final String firstName;
  final String lastName;

  /// Only for a dependent, whose guardian sees it.
  final DateTime? dateOfBirth;

  String get fullName => '$firstName $lastName';

  /// Full years on the day given; null without a date of birth.
  int? age([DateTime? today]) {
    final birth = dateOfBirth;
    if (birth == null) return null;
    final now = today ?? DateTime.now();
    final birthdayPassed = now.month > birth.month || (now.month == birth.month && now.day >= birth.day);
    return now.year - birth.year - (birthdayPassed ? 0 : 1);
  }
}

/// An adult who acts for a patient under 18: books their appointments and sees their history and notifications.
class Guardianship {
  const Guardianship({required this.id, required this.guardian, required this.dependent, required this.status, required this.createdAt});

  factory Guardianship.fromJson(Map<String, dynamic> json) => Guardianship(
        id: json['id'] as String,
        guardian: Person.fromJson(json['guardian'] as Map<String, dynamic>),
        dependent: Person.fromJson(json['dependent'] as Map<String, dynamic>),
        status: json['status'] as String,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  /// At most this many guardians per dependent, requests included, and dependents per guardian.
  static const maxGuardians = 2;
  static const maxDependents = 10;

  final String id;
  final Person guardian;
  final Person dependent;

  /// PENDING until the guardian accepts, then ACCEPTED.
  final String status;
  final DateTime createdAt;

  bool get isAccepted => status == 'ACCEPTED';
}
