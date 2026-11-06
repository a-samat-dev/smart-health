import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/models/clinic.dart';
import 'package:sh_mobile_app/models/feedback.dart';
import 'package:sh_mobile_app/screens/notifications_screen.dart';
import 'package:sh_mobile_app/widgets/working_hours_sheet.dart';

void main() {
  test('reads a clinic and who manages it', () {
    final clinic = Clinic.fromJson({
      'id': 'c1',
      'name': 'Sunrise Clinic',
      'description': 'Family medicine.',
      'address': {'country': 'Kazakhstan', 'city': 'Almaty', 'street': 'Abay Avenue', 'houseNumber': '10'},
      'contactEmail': 'info@sunrise.example',
      'contactPhone': '+7 727 000 00 00',
      'website': null,
      'timeZone': 'Asia/Almaty',
      'status': 'PENDING',
      'adminIds': ['u1'],
      'doctorCount': 0,
    });

    expect(clinic.isActive, isFalse);
    expect(clinic.isManagedBy('u1'), isTrue);
    expect(clinic.isManagedBy('u2'), isFalse);
  });

  test("describes a doctor's hours at a clinic", () {
    final membership = ClinicDoctor.fromJson({
      'clinicId': 'c1',
      'clinicName': 'Sunrise Clinic',
      'clinicStatus': 'ACTIVE',
      'clinicAddress': {'country': 'Kazakhstan', 'city': 'Almaty', 'street': 'Abay Avenue', 'houseNumber': '10'},
      'doctorId': 'd1',
      'doctorName': 'Aigerim Nurlanova',
      'specializations': 'Cardiologist',
      'workingHours': {'start': '14:00:00', 'end': '18:00'},
      'daysOff': ['SATURDAY', 'SUNDAY'],
      'timeZone': 'Asia/Almaty',
      'createdAt': '2026-11-03T08:00:00Z',
    });

    expect(describeHours(membership), 'Mon, Tue, Wed, Thu, Fri · 14:00 – 18:00');
  });

  test('reads ratings, including when nobody has rated', () {
    expect(Rating.fromJson({'average': 4.3, 'count': 3}).average, 4.3);
    expect(Rating.fromJson({'average': null, 'count': 0}).average, isNull);
  });

  test('opens the screen a notification links to', () {
    expect(appPath('/profile#clinics'), '/profile');
    expect(appPath('/clinics/c1'), '/clinics/c1');
  });
}
