import 'package:flutter/material.dart';
import 'package:flutter_timezone/flutter_timezone.dart';
import 'package:timezone/data/latest.dart' as tz;

import 'api/token_storage.dart';
import 'app.dart';
import 'utils/time_zones.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await TokenStorage.instance.load();
  tz.initializeTimeZones();
  deviceTimeZone = (await FlutterTimezone.getLocalTimezone()).identifier;
  runApp(const SmartHealthApp());
}
