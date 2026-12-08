import 'dart:typed_data';

import '../models/document.dart';
import 'api_client.dart';

/// Documents users upload, such as test results, and their AI analysis.
class DocumentApi {
  static final _client = ApiClient.instance;

  static const _path = '/medical-record-service/api/v1/documents';

  /// The user's own documents, newest first.
  static Future<List<Document>> getMyDocuments() async => _documents(await _client.request('GET', _path));

  /// The documents attached to a visit, newest first, for its patient, doctor and the patient's guardians.
  static Future<List<Document>> getAppointmentDocuments(String appointmentId) async =>
      _documents(await _client.request('GET', withQuery(_path, {'appointmentId': appointmentId})));

  static Future<Document> getDocument(String id) async =>
      Document.fromJson(await _client.request('GET', '$_path/$id'));

  /// Uploads the files as one document's pages, in order; attached to the visit when appointmentId is given.
  static Future<Document> createDocument(List<FilePart> pages, {String? title, String? appointmentId}) async =>
      Document.fromJson(await _client.request('POST', _path, files: pages, fields: {
        if (title != null && title.isNotEmpty) 'title': title,
        'appointmentId': ?appointmentId,
      }));

  /// A page's file; pages are numbered from 1.
  static Future<Uint8List> getPageFile(String id, int pageNumber) => _client.download('$_path/$id/pages/$pageNumber');

  static Future<void> deleteDocument(String id) => _client.request('DELETE', '$_path/$id');

  /// Starts an AI analysis; the document answers with analysisStatus ANALYZING until it is done.
  static Future<Document> analyzeDocument(String id) async =>
      Document.fromJson(await _client.request('POST', '$_path/$id/analysis'));

  static List<Document> _documents(dynamic json) =>
      newestFirst((json as List<dynamic>).map((item) => Document.fromJson(item as Map<String, dynamic>)));
}
