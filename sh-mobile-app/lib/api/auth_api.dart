import 'package:intl/intl.dart';

import '../models/session.dart';
import 'api_client.dart';

class AuthApi {
  static final _client = ApiClient.instance;

  static Future<void> createUser({
    required String email,
    required String password,
    required String firstName,
    required String lastName,
    required String phoneNumber,
    required DateTime dateOfBirth,
    required String language,
    required String role,
  }) =>
      _client.publicRequest('POST', '/user-service/api/v1/users', body: {
        'email': email,
        'password': password,
        'firstName': firstName,
        'lastName': lastName,
        'phoneNumber': phoneNumber,
        'dateOfBirth': DateFormat('yyyy-MM-dd').format(dateOfBirth),
        'language': language,
        'role': role,
      });

  static Future<Session> createSession(String email, String password) async => Session.fromJson(
      await _client.publicRequest('POST', '/user-service/api/v1/sessions', body: {'email': email, 'password': password}));

  static Future<void> deleteSession(String sessionId) => _client.request('DELETE', '/user-service/api/v1/sessions/$sessionId');
}
