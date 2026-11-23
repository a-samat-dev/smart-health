import 'dart:convert';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

import '../api/notification_api.dart';
import '../api/token_storage.dart';
import '../auth/current_user.dart';
import 'push_actions.dart';
import '../i18n/language.dart';

// getToken and onTokenRefresh give the FCM registration token that sh-notification-service sends to with the
// Firebase Admin SDK. Their replacements, register and onRegistered, give an installation id for a different kind
// of sending, which the server does not use.
// ignore_for_file: deprecated_member_use

/// Push notifications from sh-notification-service, through Firebase Cloud Messaging. Android only for now, and
/// only for patients. The server sends data-only messages, which are shown here as notifications, because only
/// then can they have buttons. The server decides the buttons too (see push_actions.dart).
class PushNotifications {
  PushNotifications._();

  static final PushNotifications instance = PushNotifications._();

  static final FlutterLocalNotificationsPlugin _local = FlutterLocalNotificationsPlugin();
  static const _settings = InitializationSettings(android: AndroidInitializationSettings('@mipmap/ic_launcher'));

  /// Set when signing out could not tell the server to stop pushes to this phone, as when offline.
  static const _pendingDeletionKey = 'sh.pushTokenPendingDeletion';
  static const FlutterSecureStorage _storage = FlutterSecureStorage();

  bool _started = false;

  void Function(String path)? _navigate;
  (String, String)? _pendingVisit;

  /// Attach after the first frame; a cold-start tap waits until the router is ready.
  void attachNavigation(void Function(String path) navigate) {
    _navigate = navigate;
    final pending = _pendingVisit;
    _pendingVisit = null;
    if (pending != null && pending.$2 == TokenStorage.instance.userId) navigate(pending.$1);
  }

  void _openVisit(Object? link) {
    final path = notificationVisitPath(link);
    final userId = TokenStorage.instance.userId;
    if (path == null || userId == null) return;
    if (_navigate == null) {
      _pendingVisit = (path, userId);
    } else {
      _navigate!(path);
    }
  }

  /// The user and token the server last accepted, so each sign-in registers once.
  String? _registered;

  /// Sets up Firebase and starts registering the phone whenever a patient is signed in. Without
  /// google-services.json Firebase cannot start, and the app runs without push notifications.
  Future<void> start() async {
    if (kIsWeb || defaultTargetPlatform != TargetPlatform.android) {
      return;
    }
    try {
      await Firebase.initializeApp();
    } catch (error) {
      debugPrint('Push notifications are off: $error');
      return;
    }
    _started = true;
    await _local.initialize(
      settings: _settings,
      onDidReceiveNotificationResponse: _onResponse,
      onDidReceiveBackgroundNotificationResponse: notificationActionInBackground,
    );
    FirebaseMessaging.onBackgroundMessage(pushMessageInBackground);
    FirebaseMessaging.onMessage.listen(_show);
    FirebaseMessaging.instance.onTokenRefresh.listen((_) {
      _registered = null;
      _register();
    });
    // The profile, with the roles, loads after sign-in.
    CurrentUser.instance.addListener(_register);
    await _deletePendingToken();
    _register();

    // Tapping a button that sends a request while the app was closed starts it.
    final launch = await _local.getNotificationAppLaunchDetails();
    final response = launch?.notificationResponse;
    if ((launch?.didNotificationLaunchApp ?? false) && response != null) {
      _onResponse(response);
    }
  }

  /// Stops push notifications to this phone, before the user signs out. When the server cannot be reached, the
  /// token is deleted at Firebase later instead (see _deletePendingToken); until then the pushes that still come
  /// are not shown, since they name a user who is no longer signed in.
  Future<void> unregister() async {
    if (!_started || !CurrentUser.instance.hasRole('PATIENT')) {
      return;
    }
    _registered = null;
    try {
      final token = await FirebaseMessaging.instance.getToken();
      if (token != null) {
        await NotificationApi.unregisterDevice(token);
      }
    } catch (error) {
      debugPrint('Could not unregister the phone from push notifications, will retry: $error');
      await _storage.write(key: _pendingDeletionKey, value: 'true');
    }
  }

  /// Retries a sign-out that could not reach the server. Without the user's access token the server cannot be
  /// asked any more, so the token is deleted at Firebase instead: the server's next push to it fails, and it then
  /// forgets the token. The phone gets a new token for whoever signs in next.
  Future<void> _deletePendingToken() async {
    try {
      if (await _storage.read(key: _pendingDeletionKey) == null) {
        return;
      }
      await FirebaseMessaging.instance.deleteToken();
      await _storage.delete(key: _pendingDeletionKey);
    } catch (error) {
      debugPrint('Could not delete the old push token yet: $error');
    }
  }

  Future<void> _register() async {
    final userId = TokenStorage.instance.userId;
    if (userId == null || !CurrentUser.instance.hasRole('PATIENT')) {
      return;
    }
    try {
      // Before getToken, so the next user does not get the token that is about to be deleted.
      await _deletePendingToken();
      // Android 13 and later ask the user once.
      await FirebaseMessaging.instance.requestPermission();
      final token = await FirebaseMessaging.instance.getToken();
      if (token == null || _registered == '$userId:$token') {
        return;
      }
      _registered = '$userId:$token';
      await NotificationApi.registerDevice(token);
    } catch (error) {
      _registered = null;
      debugPrint('Could not register the phone for push notifications: $error');
    }
  }

  /// Sends the request of the button the user tapped. The notification keeps whom it was for and its buttons, so
  /// a tap after someone else signed in sends nothing.
  static Future<void> _onResponse(NotificationResponse response) async {
    final payload = response.payload;
    if (payload == null) {
      return;
    }
    final Map<String, dynamic> shown;
    try {
      shown = jsonDecode(payload) as Map<String, dynamic>;
    } catch (_) {
      return;
    }
    if (shown['userId'] != TokenStorage.instance.userId) {
      return;
    }
    if (response.actionId == null || response.actionId!.isEmpty) {
      instance._openVisit(shown['link']);
      return;
    }
    final action = parsePushActions(shown['actions'] as String?).where((a) => a.id == response.actionId).firstOrNull;
    if (action == null || !action.sendsRequest) {
      return;
    }
    try {
      await NotificationApi.sendPushAction(action.method!, action.path!);
      instance._openVisit(shown['link']);
    } catch (error) {
      debugPrint('Could not send ${action.method} ${action.path}: $error');
    }
  }

  /// Shows the push as a notification, with the buttons it names. A push for anyone but the signed-in user is
  /// dropped: the server may still have this phone's token for someone who signed out.
  static Future<void> _show(RemoteMessage message) async {
    final data = message.data;
    final signedIn = TokenStorage.instance.userId;
    if (signedIn == null || data['userId'] != signedIn) {
      debugPrint('Dropped a push for another user');
      return;
    }
    final actions = parsePushActions(data['actions'] as String?);
    await _local.show(
      id: message.messageId?.hashCode ?? DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title: data['title'] as String?,
      body: data['body'] as String?,
      payload: jsonEncode({'type': data['type'], 'userId': data['userId'], 'actions': data['actions'], 'link': data['link']}),
      notificationDetails: NotificationDetails(
        android: AndroidNotificationDetails(
          'smart_health_push',
          t('Smart Health'),
          channelDescription: t('Notifications from Smart Health'),
          importance: Importance.max,
          priority: Priority.high,
          actions: [
            for (final action in actions)
              // A button that sends a request opens the app, which has the access token to send it with.
              AndroidNotificationAction(action.id, action.label, showsUserInterface: action.sendsRequest),
          ],
        ),
      ),
    );
  }
}

/// Firebase runs this in its own isolate while the app is in the background or closed. Top level, so that isolate
/// can find it.
@pragma('vm:entry-point')
Future<void> pushMessageInBackground(RemoteMessage message) async {
  await Firebase.initializeApp();
  // This isolate has its own memory, so it reads who is signed in from storage.
  await TokenStorage.instance.load();
  await PushNotifications._local.initialize(settings: PushNotifications._settings);
  await PushNotifications._show(message);
}

/// A button without a request, tapped while the app is in the background, needs nothing more than dismissing the
/// notification. Buttons with a request open the app and reach _onResponse instead.
@pragma('vm:entry-point')
void notificationActionInBackground(NotificationResponse response) {}
