import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/i18n/language.dart';

void main() {
  tearDown(() => LanguageController.instance.code = 'en');

  test('English texts stay as written, with their values filled in', () {
    LanguageController.instance.code = 'en';
    expect(t('Page {page} of {total}', {'page': 2, 'total': 5}), 'Page 2 of 5');
    expect(plural(1, '{count} specialist', '{count} specialists'), '1 specialist');
    expect(plural(3, '{count} specialist', '{count} specialists'), '3 specialists');
  });

  test('Russian texts come from the dictionary, with the right plural form', () {
    LanguageController.instance.code = 'ru';
    expect(t('Page {page} of {total}', {'page': 2, 'total': 5}), 'Страница 2 из 5');
    expect(plural(1, '{count} specialist', '{count} specialists'), '1 специалист');
    expect(plural(3, '{count} specialist', '{count} specialists'), '3 специалиста');
    expect(plural(11, '{count} specialist', '{count} specialists'), '11 специалистов');
    expect(plural(21, '{count} specialist', '{count} specialists'), '21 специалист');
  });

  test('A text without a translation stays English', () {
    LanguageController.instance.code = 'ru';
    expect(t('Not in the dictionary'), 'Not in the dictionary');
  });
}
