import 'package:flutter/foundation.dart';

import '../api/token_storage.dart';
import '../api/user_api.dart';
import '../i18n/language.dart';
import '../models/user.dart';

/// The signed-in user's account, for what their roles let them do, such as managing clinics. Loaded after sign-in
/// and again when something changes it, such as registering a clinic.
class CurrentUser extends ChangeNotifier {
  CurrentUser._() {
    TokenStorage.instance.addListener(_tokensChanged);
  }

  static final CurrentUser instance = CurrentUser._();

  User? profile;
  String? _loadedFor;

  bool hasRole(String role) => profile?.roles.contains(role) ?? false;

  /// Patients book and review; so do doctors, who can do everything a patient can. Administrators cannot.
  bool get isPatient => hasRole('PATIENT') || hasRole('DOCTOR');

  /// Under 18: books through a guardian instead.
  bool get isMinor => profile?.minor ?? false;

  Future<void> reload() async {
    try {
      profile = await UserApi.getProfile();
      _loadedFor = profile?.id;
      notifyListeners();
      // The account's language wins over this phone's, so it follows the user to every device.
      await LanguageController.instance.set(fromApiLanguage(profile!.language));
    } catch (_) {
      // Screens that need the roles show what they can without them.
    }
  }

  /// Shows the app in the language and keeps it on the account.
  Future<void> changeLanguage(String code) async {
    await LanguageController.instance.set(code);
    if (TokenStorage.instance.userId != null) {
      profile = await UserApi.updateLanguage(toApiLanguage(code));
      notifyListeners();
    }
  }

  // Signing in loads the new user's profile; signing out forgets it.
  void _tokensChanged() {
    final userId = TokenStorage.instance.userId;
    if (userId == null) {
      profile = null;
      _loadedFor = null;
      notifyListeners();
    } else if (userId != _loadedFor) {
      _loadedFor = userId;
      reload();
    }
  }

  /// Loads the profile of a user who was already signed in when the app started.
  void start() => _tokensChanged();
}
