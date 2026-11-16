import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../models/session.dart';

/// The session's tokens, kept in the Keychain on iOS and the Keystore on Android, so the user stays signed in
/// between launches. They are also held in memory, so reading them needs no wait. Listeners hear about every
/// sign-in, refresh and sign-out.
class TokenStorage extends ChangeNotifier {
  TokenStorage._();

  static final TokenStorage instance = TokenStorage._();

  static const _sessionIdKey = 'sh.sessionId';
  static const _userIdKey = 'sh.userId';
  static const _accessTokenKey = 'sh.accessToken';
  static const _refreshTokenKey = 'sh.refreshToken';

  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  String? sessionId;
  String? userId;
  String? accessToken;
  String? refreshToken;

  bool get hasTokens => sessionId != null && userId != null && accessToken != null && refreshToken != null;

  /// Reads the saved session, once, before the app starts.
  Future<void> load() async {
    final values = await _storage.readAll();
    sessionId = values[_sessionIdKey];
    userId = values[_userIdKey];
    accessToken = values[_accessTokenKey];
    refreshToken = values[_refreshTokenKey];
  }

  /// Stores a session as returned by the sessions API.
  Future<void> save(Session session) async {
    sessionId = session.id;
    userId = session.userId;
    accessToken = session.accessToken;
    refreshToken = session.refreshToken;
    notifyListeners();
    await _storage.write(key: _sessionIdKey, value: session.id);
    await _storage.write(key: _userIdKey, value: session.userId);
    await _storage.write(key: _accessTokenKey, value: session.accessToken);
    await _storage.write(key: _refreshTokenKey, value: session.refreshToken);
  }

  Future<void> clear() async {
    sessionId = null;
    userId = null;
    accessToken = null;
    refreshToken = null;
    notifyListeners();
    // Only the session's own keys: the same storage keeps other settings, such as the theme.
    for (final key in [_sessionIdKey, _userIdKey, _accessTokenKey, _refreshTokenKey]) {
      await _storage.delete(key: key);
    }
  }
}
