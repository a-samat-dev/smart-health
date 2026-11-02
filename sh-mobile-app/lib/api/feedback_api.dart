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

  /// The feedback the signed-in user wrote, newest first.
  static Future<PageOf<DoctorFeedbackItem>> getMyFeedback({int page = 0, int size = 10}) async => PageOf.fromJson(
      await _client.request('GET',
          withQuery('/feedback-service/api/v1/users/${TokenStorage.instance.userId}/feedbacks', {'page': page, 'size': size})),
      DoctorFeedbackItem.fromJson);

  static Future<DoctorFeedbackItem> createFeedback(String doctorId, String text) async => DoctorFeedbackItem.fromJson(
      await _client.request('POST', _feedbacksPath, body: {'doctorId': doctorId, 'text': text}));

  static Future<DoctorFeedbackItem> updateFeedback(String id, String text) async =>
      DoctorFeedbackItem.fromJson(await _client.request('PUT', '$_feedbacksPath/$id', body: {'text': text}));

  static Future<void> deleteFeedback(String id) => _client.request('DELETE', '$_feedbacksPath/$id');
}
