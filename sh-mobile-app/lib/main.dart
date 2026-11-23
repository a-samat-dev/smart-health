import 'package:flutter/material.dart';
import 'package:flutter_timezone/flutter_timezone.dart';
import 'package:image_picker_android/image_picker_android.dart';
import 'package:image_picker_platform_interface/image_picker_platform_interface.dart';
import 'package:timezone/data/latest.dart' as tz;

import 'api/token_storage.dart';
import 'app.dart';
import 'auth/current_user.dart';
import 'i18n/language.dart';
import 'utils/push_notifications.dart';
import 'utils/theme_mode.dart';
import 'utils/time_zones.dart';
import 'utils/unread_notifications.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // Android's photo picker, a sheet of the user's photos with a close button, rather than a file browser. It needs
  // no storage permission, and older phones get it through Google Play services.
  final imagePicker = ImagePickerPlatform.instance;
  if (imagePicker is ImagePickerAndroid) {
    imagePicker.useAndroidPhotoPicker = true;
  }
  await TokenStorage.instance.load();
  await ThemeController.instance.load();
  await LanguageController.instance.load();
  tz.initializeTimeZones();
  deviceTimeZone = (await FlutterTimezone.getLocalTimezone()).identifier;
  CurrentUser.instance.start();
  UnreadNotifications.instance.start();
  await PushNotifications.instance.start();
  runApp(const SmartHealthApp());
  WidgetsBinding.instance.addPostFrameCallback((_) => PushNotifications.instance.attachNavigation(openNotificationVisit));
}
