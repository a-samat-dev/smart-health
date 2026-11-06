import '../models/clinic.dart';
import '../models/page.dart';
import 'api_client.dart';

class ClinicApi {
  static final _client = ApiClient.instance;

  static const _clinicsPath = '/clinic-service/api/v1/clinics';
  static const _requestsPath = '/clinic-service/api/v1/membership-requests';

  /// Active clinics by name; managed lists the clinics you manage, and administrators can pass status.
  static Future<PageOf<Clinic>> getClinics({
    String? name,
    String? city,
    String? status,
    bool? managed,
    int page = 0,
    int size = 12,
  }) async =>
      PageOf.fromJson(
          await _client.request('GET', withQuery(_clinicsPath, {
            'name': name,
            'city': city,
            'status': status,
            'managed': managed,
            'page': page,
            'size': size,
          })),
          Clinic.fromJson);

  static Future<Clinic> getClinic(String id) async => Clinic.fromJson(await _client.request('GET', '$_clinicsPath/$id'));

  /// You become its admin; it waits for an administrator's approval.
  static Future<Clinic> createClinic(ClinicProfile clinic) async =>
      Clinic.fromJson(await _client.request('POST', _clinicsPath, body: clinic.toJson()));

  static Future<Clinic> updateClinic(String id, ClinicProfile clinic) async =>
      Clinic.fromJson(await _client.request('PUT', '$_clinicsPath/$id', body: clinic.toJson()));

  /// Administrators: ACTIVE activates or reactivates; INACTIVE rejects a new clinic or deactivates one.
  static Future<Clinic> updateStatus(String id, String status) async =>
      Clinic.fromJson(await _client.request('PUT', '$_clinicsPath/$id/status', body: {'status': status}));

  static Future<List<ClinicDoctor>> getClinicDoctors(String id) async =>
      _doctors(await _client.request('GET', '$_clinicsPath/$id/doctors'));

  static Future<List<ClinicDoctor>> getDoctorClinics(String doctorId) async =>
      _doctors(await _client.request('GET', '/clinic-service/api/v1/doctors/$doctorId/clinics'));

  /// The doctor or the clinic's admins, in the clinic's time zone.
  static Future<ClinicDoctor> updateWorkingHours(
          String clinicId, String doctorId, String start, String end, List<String> daysOff) async =>
      ClinicDoctor.fromJson(await _client.request('PUT', '$_clinicsPath/$clinicId/doctors/$doctorId', body: {
        'workingHours': {'start': start, 'end': end},
        'daysOff': daysOff,
      }));

  /// The doctor leaves, or one of the clinic's admins removes them.
  static Future<void> removeDoctor(String clinicId, String doctorId) =>
      _client.request('DELETE', '$_clinicsPath/$clinicId/doctors/$doctorId');

  /// From a clinic's admin, an invitation; from the doctor, a request to join.
  static Future<MembershipRequest> createRequest(String clinicId, String doctorId, String? message) async =>
      MembershipRequest.fromJson(await _client.request('POST', _requestsPath,
          body: {'clinicId': clinicId, 'doctorId': doctorId, 'message': message}));

  /// A clinic's requests (clinicId) or a doctor's (doctorId), newest first.
  static Future<List<MembershipRequest>> getRequests({String? clinicId, String? doctorId, String? status}) async {
    final page = await _client.request('GET',
        withQuery(_requestsPath, {'clinicId': clinicId, 'doctorId': doctorId, 'status': status, 'size': 50}));
    return ((page as Map<String, dynamic>)['items'] as List<dynamic>)
        .map((item) => MembershipRequest.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  /// ACCEPTED, DECLINED or CANCELLED.
  static Future<MembershipRequest> decideRequest(String id, String status) async =>
      MembershipRequest.fromJson(await _client.request('PUT', '$_requestsPath/$id', body: {'status': status}));

  static List<ClinicDoctor> _doctors(dynamic list) =>
      (list as List<dynamic>).map((item) => ClinicDoctor.fromJson(item as Map<String, dynamic>)).toList();
}
