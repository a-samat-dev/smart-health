import '../models/appointment.dart';
import 'api_client.dart';

class AppointmentApi {
  static final _client = ApiClient.instance;

  static const _appointmentsPath = '/appointment-service/api/v1/appointments';

  // The largest page the API allows.
  static const _maxPageSize = 100;

  /// The doctor's slots between two moments, each with whether it is still free: at their own practice, or at the
  /// clinic when clinicId is given.
  static Future<List<Slot>> getSlots(String doctorId, DateTime from, DateTime to, {String? clinicId}) async =>
      (await _client.request('GET', withQuery('/appointment-service/api/v1/slots', {
        'doctorId': doctorId,
        'clinicId': clinicId,
        'from': from.toUtc().toIso8601String(),
        'to': to.toUtc().toIso8601String(),
      })) as List<dynamic>)
          .map((item) => Slot.fromJson(item as Map<String, dynamic>))
          .toList();

  static Future<Appointment> createAppointment({
    required String doctorId,
    required String? clinicId,
    required int specializationId,
    required DateTime startTime,
    required String? notes,
    String? patientId,
  }) async =>
      Appointment.fromJson(await _client.request('POST', _appointmentsPath, body: {
        // A dependent of the guardian booking for them; left out to book for yourself.
        'patientId': ?patientId,
        'doctorId': doctorId,
        'clinicId': clinicId,
        'specializationId': specializationId,
        'startTime': startTime.toUtc().toIso8601String(),
        'notes': notes,
      }));

  /// One page of the user's appointments, or only those of patientId: theirs or a dependent's. sort is such as
  /// "startTime,asc"; from and to are when they start.
  static Future<AppointmentPage> getAppointments({
    String? patientId,
    String? cursor,
    int? size,
    String? specialization,
    DateTime? from,
    DateTime? to,
    String? sort,
  }) async =>
      AppointmentPage.fromJson(await _client.request('GET', withQuery(_appointmentsPath, {
        'patientId': patientId,
        'cursor': cursor,
        'size': size,
        'specialization': specialization,
        'from': from?.toUtc().toIso8601String(),
        'to': to?.toUtc().toIso8601String(),
        'sort': sort,
      })));

  /// Every appointment that starts between two moments, earliest first, for the calendar views.
  static Future<List<Appointment>> getAllAppointments(DateTime from, DateTime to) async {
    final appointments = <Appointment>[];
    String? cursor;
    do {
      final page = await getAppointments(from: from, to: to, cursor: cursor, size: _maxPageSize, sort: 'startTime,asc');
      appointments.addAll(page.items);
      cursor = page.nextCursor;
    } while (cursor != null);
    return appointments;
  }

  static Future<Appointment> getAppointment(String id) async =>
      Appointment.fromJson(await _client.request('GET', '$_appointmentsPath/$id'));

  static Future<Appointment> updateAppointment(String id, {required DateTime startTime, required String? notes}) async =>
      Appointment.fromJson(await _client.request('PUT', '$_appointmentsPath/$id',
          body: {'startTime': startTime.toUtc().toIso8601String(), 'notes': notes}));

  static Future<void> deleteAppointment(String id) => _client.request('DELETE', '$_appointmentsPath/$id');
}
