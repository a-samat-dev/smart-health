import 'dart:async';

import 'package:sh_mobile_app/i18n/language.dart';

/// The tests find widgets by their English texts, while the app starts in Russian.
Future<void> testExecutable(FutureOr<void> Function() testMain) async {
  LanguageController.instance.code = 'en';
  await testMain();
}
