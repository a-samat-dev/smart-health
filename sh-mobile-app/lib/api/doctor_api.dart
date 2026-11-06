import 'dart:typed_data';

import '../models/doctor.dart';
import '../models/page.dart';
import 'api_client.dart';

class DoctorApi {
  static final _client = ApiClient.instance;

  static const _doctorsPath = '/doctor-service/api/v1/doctors';

  static Future<List<Specialization>> getSpecializations() async =>
      (await _client.request('GET', '/doctor-service/api/v1/specializations') as List<dynamic>)
          .map((item) => Specialization.fromJson(item as Map<String, dynamic>))
          .toList();

  /// Registration is multipart: the profile as a JSON part, the license PDF as a file part.
  static Future<void> createDoctor(DoctorProfile profile, FilePart licenseFile) =>
      _client.request('POST', _doctorsPath, files: [licenseFile], jsonParts: {'doctor': profile.toJson()});

  /// Active doctors by name; specializationId, country and city narrow the list and combine. Administrators can
  /// pass status, such as PENDING.
  static Future<PageOf<Doctor>> getDoctors({
    String? name,
    int? specializationId,
    String? country,
    String? city,
    String? status,
    int page = 0,
    int size = 12,
  }) async =>
      PageOf.fromJson(
          await _client.request('GET', withQuery(_doctorsPath, {
            'name': name,
            'specializationId': specializationId,
            'country': country,
            'city': city,
            'status': status,
            'page': page,
            'size': size,
          })),
          Doctor.fromJson);

  /// The countries, each with its cities, where doctors practise.
  static Future<List<DoctorLocation>> getLocations() async =>
      (await _client.request('GET', '/doctor-service/api/v1/locations') as List<dynamic>)
          .map((item) => DoctorLocation.fromJson(item as Map<String, dynamic>))
          .toList();

  static Future<Doctor> getDoctor(String userId) async => Doctor.fromJson(await _client.request('GET', '$_doctorsPath/$userId'));

  static Future<void> updateDoctor(String userId, DoctorProfile profile) =>
      _client.request('PUT', '$_doctorsPath/$userId', body: profile.toJson());

  /// Administrators: ACTIVE activates or reactivates; INACTIVE rejects a new doctor or deactivates one.
  static Future<Doctor> updateStatus(String userId, String status) async =>
      Doctor.fromJson(await _client.request('PUT', '$_doctorsPath/$userId/status', body: {'status': status}));

  static Future<Uint8List> getLicenseFile(String userId) => _client.download('$_doctorsPath/$userId/license-file');

  static Future<void> updateLicenseFile(String userId, FilePart licenseFile) =>
      _client.request('PUT', '$_doctorsPath/$userId/license-file', files: [licenseFile]);
}
