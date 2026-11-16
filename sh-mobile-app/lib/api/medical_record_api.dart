import 'dart:typed_data';

import '../models/medical_record.dart';
import '../utils/time_zones.dart';
import 'api_client.dart';
import 'api_error.dart';

class MedicalRecordApi {
  static final _client = ApiClient.instance;

  static String _recordPath(String appointmentId) =>
      '/medical-record-service/api/v1/appointments/$appointmentId/medical-record';

  /// The visit's medical record, or null while the doctor has not written anything.
  static Future<MedicalRecord?> getMedicalRecord(String appointmentId) async {
    try {
      return MedicalRecord.fromJson(await _client.request('GET', _recordPath(appointmentId)));
    } on ApiError catch (error) {
      if (error.status == 404) {
        return null;
      }
      rethrow;
    }
  }

  /// For the visit's doctor: sets the recommendation, creating the record if needed.
  static Future<MedicalRecord> saveRecommendation(String appointmentId, String recommendation) async =>
      MedicalRecord.fromJson(
          await _client.request('PUT', _recordPath(appointmentId), body: {'recommendation': recommendation}));

  /// For the visit's doctor: attaches a PDF, JPEG or PNG, creating the record if needed.
  static Future<void> addDocument(String appointmentId, FilePart file) =>
      _client.request('POST', '${_recordPath(appointmentId)}/documents', files: [file]);

  static Future<Uint8List> getDocumentFile(String appointmentId, String documentId) =>
      _client.download('${_recordPath(appointmentId)}/documents/$documentId');

  static Future<void> deleteDocument(String appointmentId, String documentId) =>
      _client.request('DELETE', '${_recordPath(appointmentId)}/documents/$documentId');

  /// The patient's consent starts analysis of the current record stored by the service.
  static Future<MedicalRecordAnalysis> requestAnalysis(String appointmentId) async =>
      MedicalRecordAnalysis.fromJson(await _client.request('POST', '${_recordPath(appointmentId)}/analysis',
          body: {'timeZone': deviceTimeZone}));

  static Future<MedicalRecordAnalysis?> getAnalysis(String appointmentId) async {
    try {
      return MedicalRecordAnalysis.fromJson(await _client.request('GET', '${_recordPath(appointmentId)}/analysis'));
    } on ApiError catch (error) {
      if (error.status == 404) return null;
      rethrow;
    }
  }
}
