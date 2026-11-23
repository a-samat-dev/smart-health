import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/notification_api.dart';
import '../auth/current_user.dart';
import '../models/clinic.dart';
import '../theme.dart';
import '../utils/unread_notifications.dart';
import '../widgets/common.dart';
import '../widgets/configured_notifications.dart';
import '../i18n/language.dart';

/// The app's screen for a web app link in a notification, such as /profile#clinics or /clinics/{id}.
String appPath(String link) => link.split('#').first;

/// What other people and the platform told you, newest first: clinic invitations, answers, approvals.
class NotificationsScreen extends StatefulWidget {
  const NotificationsScreen({super.key});

  @override
  State<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends State<NotificationsScreen> {
  bool _unreadOnly = true;
  bool _configured = false;
  List<AppNotification>? _items;
  NotificationPage? _page;
  Object? _error;
  bool _loadingMore = false;

  @override
  void initState() {
    super.initState();
    _load();
    CurrentUser.instance.addListener(_rolesChanged);
  }

  void _rolesChanged() {
    if (mounted) {
      setState(() {
        if (!CurrentUser.instance.isPatient) _configured = false;
      });
    }
  }

  @override
  void dispose() {
    CurrentUser.instance.removeListener(_rolesChanged);
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _items = null;
      _error = null;
    });
    try {
      final page = await NotificationApi.getNotifications(unread: _unreadOnly);
      if (mounted) {
        setState(() {
          _page = page;
          _items = page.items;
        });
      }
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    UnreadNotifications.instance.refresh();
  }

  Future<void> _loadMore() async {
    setState(() => _loadingMore = true);
    try {
      final page = await NotificationApi.getNotifications(unread: _unreadOnly, page: _page!.page + 1);
      setState(() {
        _page = page;
        _items = [..._items!, ...page.items.where((n) => !_items!.any((e) => e.id == n.id))];
      });
    } catch (error) {
      setState(() => _error = error);
    }
    if (mounted) setState(() => _loadingMore = false);
  }

  Future<void> _open(AppNotification notification) async {
    if (!notification.read) {
      try {
        await NotificationApi.markRead(notification.id);
        setState(() => _items = [for (final n in _items!) n.id == notification.id ? n.markedRead() : n]);
        UnreadNotifications.instance.refresh();
      } catch (error) {
        setState(() => _error = error);
      }
    }
    if (notification.link != null && mounted) context.go(appPath(notification.link!));
  }

  Future<void> _markAllRead() async {
    try {
      await NotificationApi.markAllRead();
      setState(() => _items = [for (final n in _items!) n.markedRead()]);
      UnreadNotifications.instance.refresh();
    } catch (error) {
      setState(() => _error = error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final items = _items;
    return Scaffold(
      appBar: AppBar(
        title: Text(t('Notifications')),
        actions: [
          if (!_configured)
            TextButton(
              onPressed: items?.any((n) => !n.read) ?? false ? _markAllRead : null,
              child: Text(t('Mark all read')),
            ),
        ],
      ),
      body: Column(
        children: [
          if (CurrentUser.instance.isPatient)
            Padding(
              padding: EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: SegmentedButton<bool>(
                segments: [
                  ButtonSegment(value: false, label: Text(t('Inbox'))),
                  ButtonSegment(value: true, label: Text(t('Configured'))),
                ],
                selected: {_configured},
                showSelectedIcon: false,
                onSelectionChanged: (selection) => setState(() => _configured = selection.first),
              ),
            ),
          Expanded(
            child: _configured
                ? ConfiguredNotifications()
                : PageBody(
                    onRefresh: _load,
                    children: [
                      SegmentedButton<bool>(
                        segments: [
                          ButtonSegment(value: false, label: Text(t('All'))),
                          ButtonSegment(value: true, label: Text(t('Unread'))),
                        ],
                        selected: {_unreadOnly},
                        showSelectedIcon: false,
                        onSelectionChanged: (selection) {
                          _unreadOnly = selection.first;
                          _load();
                        },
                      ),
                      ErrorMessage(_error),
                      if (items == null && _error == null) Hint(t('Loading notifications…')),
                      if (items != null && items.isEmpty)
                        EmptyState(
                          _unreadOnly ? t('Nothing unread.') : t('No notifications yet.'),
                          hint: t('Clinic invitations, answers to your requests and approvals appear here.'),
                        ),
                      for (final notification in items ?? const <AppNotification>[])
                        Card(
                          child: ListTile(
                            leading: Icon(
                              notification.read ? Icons.notifications_none : Icons.notifications_active,
                              color: notification.read ? AppColors.muted : Theme.of(context).colorScheme.primary,
                            ),
                            title: Text(
                              notification.title,
                              style: TextStyle(fontWeight: notification.read ? FontWeight.w500 : FontWeight.w800),
                            ),
                            subtitle: Text(
                              '${notification.message}\n${DateFormat.yMMMd().add_jm().format(notification.createdAt)}',
                            ),
                            isThreeLine: true,
                            onTap: () => _open(notification),
                          ),
                        ),
                      if (_page?.hasMore ?? false) LoadMoreButton(loading: _loadingMore, onPressed: _loadMore),
                    ],
                  ),
          ),
        ],
      ),
    );
  }
}
