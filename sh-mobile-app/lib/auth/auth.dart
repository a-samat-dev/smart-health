import '../api/auth_api.dart';
import '../api/token_storage.dart';
import '../i18n/language.dart';
import '../utils/push_notifications.dart';

/// Signing up, in and out. Whether the user is signed in is TokenStorage.instance.hasTokens.
class Auth {
  static final _tokens = TokenStorage.instance;

  /// Creates the account, then signs in with it.
  /// [role] is PATIENT or DOCTOR, and it cannot change later.
  static Future<void> signUp({
    required String role,
    required String firstName,
    required String lastName,
    required String email,
    required String password,
    required String phoneNumber,
    required DateTime dateOfBirth,
  }) async {
    await AuthApi.createUser(
        email: email,
        password: password,
        firstName: firstName,
        lastName: lastName,
        phoneNumber: phoneNumber,
        dateOfBirth: dateOfBirth,
        role: role,
        language: toApiLanguage(LanguageController.instance.code));
    await _tokens.save(await AuthApi.createSession(email, password));
  }

  static Future<void> signIn(String email, String password) async =>
      _tokens.save(await AuthApi.createSession(email, password));

  /// Ending the session on the server needs the access token, so it happens before the tokens are cleared. It
  /// is best effort: this device is signed out either way.
  static Future<void> signOut() async {
    // Push notifications for this user stop coming to this phone.
    await PushNotifications.instance.unregister();
    final sessionId = _tokens.sessionId;
    if (sessionId != null) {
      try {
        await AuthApi.deleteSession(sessionId);
      } catch (_) {
        // Signed out here regardless.
      }
    }
    await _tokens.clear();
  }
}
