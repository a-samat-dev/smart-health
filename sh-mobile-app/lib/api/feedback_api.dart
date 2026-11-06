import '../models/feedback.dart';
import '../models/page.dart';
import 'api_client.dart';
import 'token_storage.dart';

class FeedbackApi {
  static final _client = ApiClient.instance;

  static const _feedbacksPath = '/feedback-service/api/v1/feedbacks';

  /// A doctor's feedback, newest first. Public: it needs no access token.
  static Future<PageOf<DoctorFeedbackItem>> getDoctorFeedback(String doctorId, {int page = 0, int size = 10}) async =>
      PageOf.fromJson(
          await _client.publicRequest(
              'GET', withQuery('/feedback-service/api/v1/doctors/$doctorId/feedbacks', {'page': page, 'size': size})),
          DoctorFeedbackItem.fromJson);

  /// A clinic's feedback, newest first. Public, like a doctor's.
  static Future<PageOf<DoctorFeedbackItem>> getClinicFeedback(String clinicId, {int page = 0, int size = 10}) async =>
      PageOf.fromJson(
          await _client.publicRequest(
              'GET', withQuery('/feedback-service/api/v1/clinics/$clinicId/feedbacks', {'page': page, 'size': size})),
          DoctorFeedbackItem.fromJson);

  static Future<Rating> getDoctorRating(String doctorId) async =>
      Rating.fromJson(await _client.publicRequest('GET', '/feedback-service/api/v1/doctors/$doctorId/rating'));

  static Future<Rating> getClinicRating(String clinicId) async =>
      Rating.fromJson(await _client.publicRequest('GET', '/feedback-service/api/v1/clinics/$clinicId/rating'));

  /// The feedback the signed-in user wrote, newest first.
  static Future<PageOf<DoctorFeedbackItem>> getMyFeedback({int page = 0, int size = 10}) async => PageOf.fromJson(
      await _client.request('GET',
          withQuery('/feedback-service/api/v1/users/${TokenStorage.instance.userId}/feedbacks', {'page': page, 'size': size})),
      DoctorFeedbackItem.fromJson);

  /// About a doctor (doctorId) or a clinic (clinicId): 0 to 5 stars and an optional review.
  static Future<DoctorFeedbackItem> createFeedback(
          {String? doctorId, String? clinicId, required int rating, required String text}) async =>
      DoctorFeedbackItem.fromJson(await _client.request('POST', _feedbacksPath, body: {
        'doctorId': doctorId,
        'clinicId': clinicId,
        'rating': rating,
        'text': text.trim().isEmpty ? null : text.trim(),
      }));

  static Future<DoctorFeedbackItem> updateFeedback(String id, int rating, String text) async =>
      DoctorFeedbackItem.fromJson(await _client.request('PUT', '$_feedbacksPath/$id',
          body: {'rating': rating, 'text': text.trim().isEmpty ? null : text.trim()}));

  static Future<void> deleteFeedback(String id) => _client.request('DELETE', '$_feedbacksPath/$id');
}
