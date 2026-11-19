import '../models/clinic.dart';
import 'api_client.dart';
import 'medical_record_api.dart';

/// One page of notifications and how many of all of them are unread.
class NotificationPage {
  const NotificationPage(this.items, this.page, this.totalPages, this.unreadCount);

  final List<AppNotification> items;
  final int page;
  final int totalPages;
  final int unreadCount;

  bool get hasMore => page + 1 < totalPages;
}

class NotificationApi {
  static final _client = ApiClient.instance;

  static const _notificationsPath = '/notification-service/api/v1/notifications';

  static Future<NotificationPage> getNotifications({bool unread = false, int page = 0, int size = 20}) async {
    final json = await _client.request('GET', withQuery(_notificationsPath, {'unread': unread, 'page': page, 'size': size}))
        as Map<String, dynamic>;
    return NotificationPage(
      (json['items'] as List<dynamic>).map((item) => AppNotification.fromJson(item as Map<String, dynamic>)).toList(),
      json['page'] as int,
      json['totalPages'] as int,
      (json['unreadCount'] as num).toInt(),
    );
  }

  static Future<void> markRead(String id) => _client.request('PATCH', '$_notificationsPath/$id', body: {'read': true});

  static Future<void> markAllRead() => _client.request('PATCH', _notificationsPath, body: {'read': true});

  static Future<NotificationPage> getReminders({bool groupByAppointment = false, int page = 0}) async {
    final json = await _client.request('GET', withQuery('$_notificationsPath/reminders',
        {'groupByAppointment': groupByAppointment, 'page': page, 'size': 20})) as Map<String, dynamic>;
    return NotificationPage(
      (json['items'] as List<dynamic>).map((item) => AppNotification.fromJson(item as Map<String, dynamic>)).toList(),
      json['page'] as int, json['totalPages'] as int, (json['unreadCount'] as num).toInt(),
    );
  }

  static Future<void> createReminder(Map<String, Object?> values) =>
      _client.request('POST', '$_notificationsPath/reminders', body: values);

  static Future<void> updateReminder(String id, Map<String, Object?> values, {required String scope}) =>
      _client.request('PUT', withQuery('$_notificationsPath/reminders/$id', {'scope': scope}), body: values);

  static Future<void> deleteReminder(String id, {required String scope}) =>
      _client.request('DELETE', withQuery('$_notificationsPath/reminders/$id', {'scope': scope}));

  /// Push notifications reach this phone by its Firebase token. Patients only.
  static Future<void> registerDevice(String token) =>
      _client.request('POST', '/notification-service/api/v1/device-tokens', body: {'token': token});

  static Future<void> unregisterDevice(String token) =>
      _client.request('DELETE', '/notification-service/api/v1/device-tokens/${Uri.encodeComponent(token)}');

  /// Sends the request of a push notification's button the user tapped, such as POST /notification-service/test/yes.
  /// The path is checked first (see isAllowedPushRequest).
  static Future<void> sendPushAction(String method, String path) async {
    final analysis = RegExp(r'^/medical-record-service/api/v1/appointments/([A-Za-z0-9-]+)/medical-record/analysis$')
        .firstMatch(path);
    if (method == 'POST' && analysis != null) {
      await MedicalRecordApi.requestAnalysis(analysis.group(1)!);
    } else {
      await _client.request(method, path);
    }
  }
}
