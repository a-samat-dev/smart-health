import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/models/appointment.dart';
import 'package:sh_mobile_app/models/doctor.dart';
import 'package:sh_mobile_app/models/feedback.dart';
import 'package:sh_mobile_app/models/guardianship.dart';

void main() {
  test('reads a doctor as the doctors API sends it', () {
    final doctor = Doctor.fromJson({
      'userId': 'd1',
      'firstName': 'Aigerim',
      'lastName': 'Nurlanova',
      'licenseNumber': 'KZ-0042',
      'specializations': [
        {'id': 3, 'name': 'Cardiologist'},
      ],
      'address': {'country': 'Kazakhstan', 'city': 'Almaty', 'street': 'Abay Avenue', 'houseNumber': '52A'},
      'contactEmail': 'clinic@example.com',
      'contactPhone': '+7 727 123 45 67',
      'workingHours': {'start': '09:00:00', 'end': '17:30'},
      'daysOff': ['SATURDAY', 'SUNDAY'],
      'timeZone': 'Asia/Almaty',
      'createdAt': '2026-10-01T08:00:00Z',
    });

    expect(doctor.fullName, 'Aigerim Nurlanova');
    expect(doctor.workStart, '09:00');
    expect(doctor.workEnd, '17:30');
    expect(doctor.specializations.single.name, 'Cardiologist');
  });

  test('names the other person in an appointment', () {
    final appointment = Appointment.fromJson({
      'id': 'a1',
      'doctorId': 'd1',
      'doctorName': 'Aigerim Nurlanova',
      'clientId': 'c1',
      'clientName': 'Dana Omarova',
      'specializationName': 'Cardiologist',
      'startTime': '2026-11-02T04:00:00Z',
      'endTime': '2026-11-02T04:30:00Z',
      'notes': null,
      'createdAt': '2026-10-30T10:00:00Z',
    });

    expect(appointment.otherParty('c1'), 'Dr. Aigerim Nurlanova');
    expect(appointment.otherParty('d1'), 'Dana Omarova');
    // A guardian sees their dependent's appointment from the patient's side.
    expect(appointment.otherParty('g1'), 'Dr. Aigerim Nurlanova');
    expect(appointment.isForDependent('g1'), isTrue);
    expect(appointment.isForDependent('c1'), isFalse);
  });

  test('reads a guardianship and the dependent\'s age', () {
    final guardianship = Guardianship.fromJson({
      'id': 'g',
      'guardian': {'id': 'a1', 'firstName': 'Asel', 'lastName': 'Omarova', 'dateOfBirth': null, 'hasProfilePicture': false},
      'dependent': {'id': 'c1', 'firstName': 'Dana', 'lastName': 'Omarova', 'dateOfBirth': '2014-11-24', 'hasProfilePicture': false},
      'status': 'PENDING',
      'createdAt': '2026-11-20T10:00:00Z',
      'updatedAt': '2026-11-20T10:00:00Z',
    });

    expect(guardianship.isAccepted, isFalse);
    expect(guardianship.dependent.fullName, 'Dana Omarova');
    expect(guardianship.dependent.age(DateTime(2026, 11, 23)), 11);
    expect(guardianship.dependent.age(DateTime(2026, 11, 24)), 12);
    expect(guardianship.guardian.age(), isNull);
  });

  test('counts feedback as edited only when it changed after it was written', () {
    DoctorFeedbackItem feedback(String updatedAt) => DoctorFeedbackItem.fromJson({
          'id': 'f1',
          'authorId': 'c1',
          'authorName': 'Dana Omarova',
          'doctorId': 'd1',
          'doctorName': 'Aigerim Nurlanova',
          'text': 'Very attentive',
          'createdAt': '2026-11-01T10:00:00.000Z',
          'updatedAt': updatedAt,
        });

    expect(feedback('2026-11-01T10:00:00.200Z').wasEdited, isFalse);
    expect(feedback('2026-11-01T12:00:00.000Z').wasEdited, isTrue);
  });

  test('builds query strings from the parameters that have a value', () {
    expect(withQuery('/doctors', {'name': 'Nur lan', 'city': '', 'page': 0, 'country': null}), '/doctors?name=Nur+lan&page=0');
    expect(withQuery('/doctors', {'name': ''}), '/doctors');
  });
}
