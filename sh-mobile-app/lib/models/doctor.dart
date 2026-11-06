/// One of the specializations doctors choose from, such as Cardiologist.
class Specialization {
  const Specialization(this.id, this.name);

  factory Specialization.fromJson(Map<String, dynamic> json) => Specialization(json['id'] as int, json['name'] as String);

  final int id;
  final String name;
}

class Address {
  const Address({required this.country, required this.city, required this.street, required this.houseNumber});

  factory Address.fromJson(Map<String, dynamic> json) => Address(
        country: json['country'] as String,
        city: json['city'] as String,
        street: json['street'] as String,
        houseNumber: json['houseNumber'] as String,
      );

  final String country;
  final String city;
  final String street;
  final String houseNumber;

  Map<String, dynamic> toJson() => {'country': country, 'city': city, 'street': street, 'houseNumber': houseNumber};
}

/// A doctor's profile, keyed by their user id.
class Doctor {
  const Doctor({
    required this.userId,
    required this.firstName,
    required this.lastName,
    required this.licenseNumber,
    required this.specializations,
    required this.address,
    required this.contactEmail,
    required this.contactPhone,
    required this.workStart,
    required this.workEnd,
    required this.daysOff,
    required this.timeZone,
    required this.status,
    required this.createdAt,
  });

  factory Doctor.fromJson(Map<String, dynamic> json) {
    final hours = json['workingHours'] as Map<String, dynamic>;
    return Doctor(
      userId: json['userId'] as String,
      firstName: json['firstName'] as String,
      lastName: json['lastName'] as String,
      licenseNumber: json['licenseNumber'] as String,
      specializations: (json['specializations'] as List<dynamic>)
          .map((item) => Specialization.fromJson(item as Map<String, dynamic>))
          .toList(),
      address: Address.fromJson(json['address'] as Map<String, dynamic>),
      contactEmail: json['contactEmail'] as String,
      contactPhone: json['contactPhone'] as String,
      workStart: _hoursAndMinutes(hours['start'] as String),
      workEnd: _hoursAndMinutes(hours['end'] as String),
      daysOff: (json['daysOff'] as List<dynamic>).cast<String>(),
      timeZone: json['timeZone'] as String,
      status: json['status'] as String? ?? 'ACTIVE',
      createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
    );
  }

  final String userId;
  final String firstName;
  final String lastName;
  final String licenseNumber;
  final List<Specialization> specializations;
  final Address address;
  final String contactEmail;
  final String contactPhone;

  /// HH:mm in the doctor's time zone.
  final String workStart;
  final String workEnd;

  /// MONDAY to SUNDAY.
  final List<String> daysOff;
  final String timeZone;

  /// PENDING until an administrator approves the doctor, ACTIVE, or INACTIVE once deactivated.
  final String status;
  final DateTime createdAt;

  String get fullName => '$firstName $lastName';

  /// "09:00:00" and "09:00" both read as 09:00.
  static String _hoursAndMinutes(String time) => time.substring(0, 5);
}

/// A doctor profile as the doctors API takes it, to register or to save changes.
class DoctorProfile {
  const DoctorProfile({
    required this.licenseNumber,
    required this.specializationIds,
    required this.address,
    required this.contactEmail,
    required this.contactPhone,
    required this.workStart,
    required this.workEnd,
    required this.daysOff,
    required this.timeZone,
  });

  final String licenseNumber;
  final List<int> specializationIds;
  final Address address;
  final String contactEmail;
  final String contactPhone;
  final String workStart;
  final String workEnd;
  final List<String> daysOff;
  final String timeZone;

  Map<String, dynamic> toJson() => {
        'licenseNumber': licenseNumber,
        'specializationIds': specializationIds,
        'address': address.toJson(),
        'contactEmail': contactEmail,
        'contactPhone': contactPhone,
        'workingHours': {'start': workStart, 'end': workEnd},
        'daysOff': daysOff,
        'timeZone': timeZone,
      };
}

/// A country where doctors practise, with its cities.
class DoctorLocation {
  const DoctorLocation(this.country, this.cities);

  factory DoctorLocation.fromJson(Map<String, dynamic> json) =>
      DoctorLocation(json['country'] as String, (json['cities'] as List<dynamic>).cast<String>());

  final String country;
  final List<String> cities;
}
