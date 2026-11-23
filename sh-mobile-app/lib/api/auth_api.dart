import '../models/session.dart';
import 'api_client.dart';

class AuthApi {
  static final _client = ApiClient.instance;

  static Future<void> createUser({
    required String email,
    required String password,
    required String firstName,
    required String lastName,
    required String language,
  }) =>
      _client.publicRequest('POST', '/user-service/api/v1/users',
          body: {'email': email, 'password': password, 'firstName': firstName, 'lastName': lastName, 'language': language});

  static Future<Session> createSession(String email, String password) async => Session.fromJson(
      await _client.publicRequest('POST', '/user-service/api/v1/sessions', body: {'email': email, 'password': password}));

  static Future<void> deleteSession(String sessionId) => _client.request('DELETE', '/user-service/api/v1/sessions/$sessionId');
}
