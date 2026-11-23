import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/i18n/language.dart';

void main() {
  tearDown(() => LanguageController.instance.code = 'en');

  test('English texts stay as written, with their values filled in', () {
    LanguageController.instance.code = 'en';
    expect(t('Page {page} of {total}', {'page': 2, 'total': 5}), 'Page 2 of 5');
    expect(plural(1, '{count} doctor', '{count} doctors'), '1 doctor');
    expect(plural(3, '{count} doctor', '{count} doctors'), '3 doctors');
  });

  test('Russian texts come from the dictionary, with the right plural form', () {
    LanguageController.instance.code = 'ru';
    expect(t('Page {page} of {total}', {'page': 2, 'total': 5}), 'Страница 2 из 5');
    expect(plural(1, '{count} doctor', '{count} doctors'), '1 врач');
    expect(plural(3, '{count} doctor', '{count} doctors'), '3 врача');
    expect(plural(11, '{count} doctor', '{count} doctors'), '11 врачей');
    expect(plural(21, '{count} doctor', '{count} doctors'), '21 врач');
  });

  test('A text without a translation stays English', () {
    LanguageController.instance.code = 'ru';
    expect(t('Not in the dictionary'), 'Not in the dictionary');
  });
}
