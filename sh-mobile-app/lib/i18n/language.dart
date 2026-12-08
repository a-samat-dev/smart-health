import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';

import 'ru.dart';

/// The languages the app is shown in, by code, with their own names.
const languages = {'en': 'English', 'ru': 'Русский'};

/// English or Russian, chosen in the menu and kept on this device and on the user's account. Russian until then.
class LanguageController extends ChangeNotifier {
  LanguageController._();

  static final LanguageController instance = LanguageController._();

  static const _key = 'sh.language';
  final FlutterSecureStorage _storage = const FlutterSecureStorage();

  String code = 'ru';

  Locale get locale => Locale(code);

  Future<void> load() async {
    await initializeDateFormatting();
    final saved = await _storage.read(key: _key);
    _apply(languages.containsKey(saved) ? saved! : 'ru');
  }

  /// Shows the app in the language; the caller keeps it on the account when signed in.
  Future<void> set(String next) async {
    if (next == code) return;
    _apply(next);
    notifyListeners();
    // Screens that are kept alive, such as each tab's, read their texts with t() only when built, so every one
    // is built again.
    WidgetsBinding.instance.rootElement?.visitChildren(_rebuild);
    await _storage.write(key: _key, value: next);
  }

  static void _rebuild(Element element) {
    element.markNeedsBuild();
    element.visitChildren(_rebuild);
  }

  void _apply(String next) {
    code = next;
    // DateFormat without a locale, used across the app, follows this.
    Intl.defaultLocale = next;
  }
}

/// The text in the app's language, with each {name} replaced by values[name], such as
/// t('{count} unread', {'count': 3}). Texts are written in English and looked up in ru.dart; one without a
/// translation stays English.
String t(String text, [Map<String, Object?> values = const {}]) {
  final found = LanguageController.instance.code == 'ru' ? ru[text] : null;
  return _fill(found is String ? found : text, values);
}

/// The text for count things, such as plural(3, '{count} specialist', '{count} specialists'). In ru.dart the English
/// plural maps to the Russian forms, {one, few, many}: 1 специалист, 2 специалиста, 5 специалистов.
String plural(int count, String one, String other) {
  final forms = LanguageController.instance.code == 'ru' ? ru[other] : null;
  if (forms is Map<String, String>) {
    final lastTwo = count % 100;
    final last = count % 10;
    final form = last == 1 && lastTwo != 11
        ? 'one'
        : last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)
        ? 'few'
        : 'many';
    return _fill(forms[form]!, {'count': count});
  }
  return t(count == 1 ? one : other, {'count': count});
}

String _fill(String text, Map<String, Object?> values) => values.isEmpty
    ? text
    : text.replaceAllMapped(RegExp(r'\{(\w+)\}'), (m) => values.containsKey(m[1]) ? '${values[m[1]]}' : m[0]!);

/// The API names languages EN and RU.
String toApiLanguage(String code) => code.toUpperCase();

String fromApiLanguage(String language) => language == 'EN' ? 'en' : 'ru';
