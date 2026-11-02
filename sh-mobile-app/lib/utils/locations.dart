import 'dart:ui';

import 'package:country_state_city/country_state_city.dart' as csc;

/// A country from the full list, such as Kazakhstan, KZ, 🇰🇿 and calling code 7.
class CountryInfo {
  const CountryInfo(this.isoCode, this.name, this.flag, this.phoneCode);

  final String isoCode;
  final String name;
  final String flag;
  final String phoneCode;
}

Future<List<CountryInfo>>? _countries;
final Map<String, Future<List<String>>> _cities = {};

/// Every country, sorted by name. The list ships with the app and is read on first use.
Future<List<CountryInfo>> loadCountries() => _countries ??= csc.getAllCountries().then((countries) => countries
    .map((country) => CountryInfo(country.isoCode, country.name, country.flag, country.phoneCode.replaceAll('+', '')))
    .toList()
  ..sort((a, b) => a.name.compareTo(b.name)));

/// The country's cities, sorted; some countries list a city twice, once per region.
Future<List<String>> loadCities(String isoCode) => _cities.putIfAbsent(
    isoCode, () => csc.getCountryCities(isoCode).then((cities) => (cities.map((city) => city.name).toSet().toList()..sort())));

/// The country of the device's language, such as KZ for ru-KZ, or null when the language names none.
String? deviceCountry() => PlatformDispatcher.instance.locale.countryCode;

/// Such as 🇰🇿 for KZ: the two regional indicator letters that make up a flag emoji.
String flagOf(String isoCode) =>
    String.fromCharCodes(isoCode.toUpperCase().codeUnits.map((letter) => 0x1f1e6 + letter - 65));
