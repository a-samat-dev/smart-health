import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Light or dark colors, chosen in the menu and remembered on this device; until then, the system's.
class ThemeController extends ChangeNotifier {
  ThemeController._();

  static final ThemeController instance = ThemeController._();

  static const _key = 'sh.theme';
  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  ThemeMode mode = ThemeMode.system;

  Future<void> load() async {
    final saved = await _storage.read(key: _key);
    mode = saved == 'dark' ? ThemeMode.dark : saved == 'light' ? ThemeMode.light : ThemeMode.system;
  }

  bool isDark(BuildContext context) =>
      mode == ThemeMode.dark || (mode == ThemeMode.system && MediaQuery.platformBrightnessOf(context) == Brightness.dark);

  Future<void> setDark(bool dark) async {
    mode = dark ? ThemeMode.dark : ThemeMode.light;
    notifyListeners();
    await _storage.write(key: _key, value: dark ? 'dark' : 'light');
  }
}
