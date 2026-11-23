import 'dart:typed_data';

import 'package:intl/intl.dart';

import '../models/user.dart';
import 'api_client.dart';
import 'token_storage.dart';

class UserApi {
  static final _client = ApiClient.instance;

  // The signed-in user's own account; its id comes with the session.
  static String get _ownUserPath => '/user-service/api/v1/users/${TokenStorage.instance.userId}';

  static String _picturePath(String userId) => '/user-service/api/v1/users/$userId/profile-picture';

  static Future<User> getProfile() async => User.fromJson(await _client.request('GET', _ownUserPath));

  /// The API replaces every editable field; null clears an optional one.
  static Future<User> updateProfile({
    required String firstName,
    required String lastName,
    required String? phoneNumber,
    required DateTime? dateOfBirth,
  }) async =>
      User.fromJson(await _client.request('PUT', _ownUserPath, body: {
        'firstName': firstName,
        'lastName': lastName,
        'phoneNumber': phoneNumber,
        'dateOfBirth': dateOfBirth == null ? null : DateFormat('yyyy-MM-dd').format(dateOfBirth),
      }));

  /// language is EN or RU; returns your updated profile.
  static Future<User> updateLanguage(String language) async =>
      User.fromJson(await _client.request('PUT', '$_ownUserPath/language', body: {'language': language}));

  /// Any user's picture; fails with status 404 when they have none.
  static Future<Uint8List> getProfilePicture(String userId) => _client.download(_picturePath(userId));

  /// Sets your picture and returns your updated profile.
  static Future<User> updateProfilePicture(FilePart file) async => User.fromJson(await _client
      .request('PUT', _picturePath(TokenStorage.instance.userId!), files: [file]));

  static Future<void> deleteProfilePicture() => _client.request('DELETE', _picturePath(TokenStorage.instance.userId!));
}
