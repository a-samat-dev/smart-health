import 'dart:async';

import 'package:flutter/foundation.dart';

import '../api/notification_api.dart';
import '../api/token_storage.dart';

/// How many notifications the user has not read, for the badge on the tab. Checked each minute while signed in,
/// and whenever a screen reads or marks some.
class UnreadNotifications extends ChangeNotifier {
  UnreadNotifications._();

  static final UnreadNotifications instance = UnreadNotifications._();

  int count = 0;
  Timer? _timer;

  void start() {
    _timer ??= Timer.periodic(const Duration(minutes: 1), (_) => refresh());
    refresh();
  }

  Future<void> refresh() async {
    if (!TokenStorage.instance.hasTokens) {
      _set(0);
      return;
    }
    try {
      _set((await NotificationApi.getNotifications(unread: true, size: 1)).unreadCount);
    } catch (_) {
      // The badge keeps its last count.
    }
  }

  void _set(int value) {
    if (value != count) {
      count = value;
      notifyListeners();
    }
  }
}
