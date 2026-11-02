import 'package:timezone/timezone.dart' as tz;

/// The device's time zone, such as Asia/Almaty; set once at startup.
String deviceTimeZone = 'UTC';

/// Every time zone, with the device's own among them, sorted by name.
List<String> allTimeZones() => {deviceTimeZone, ...tz.timeZoneDatabase.locations.keys}.toList()..sort();
