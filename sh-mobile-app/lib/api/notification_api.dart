import '../models/clinic.dart';
import 'api_client.dart';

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
}
