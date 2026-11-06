import 'package:flutter/material.dart';
import 'package:flutter_timezone/flutter_timezone.dart';
import 'package:timezone/data/latest.dart' as tz;

import 'api/token_storage.dart';
import 'app.dart';
import 'auth/current_user.dart';
import 'utils/theme_mode.dart';
import 'utils/time_zones.dart';
import 'utils/unread_notifications.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await TokenStorage.instance.load();
  await ThemeController.instance.load();
  tz.initializeTimeZones();
  deviceTimeZone = (await FlutterTimezone.getLocalTimezone()).identifier;
  CurrentUser.instance.start();
  UnreadNotifications.instance.start();
  runApp(const SmartHealthApp());
}
