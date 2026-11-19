import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';

import '../api/notification_api.dart';
import '../models/clinic.dart';
import '../utils/unread_notifications.dart';
import 'common.dart';
import 'notification_appointment.dart';
import 'reminder_form.dart';

/// Pending reminders, including AI reminders and ones the patient configured themselves.
class ConfiguredNotifications extends StatefulWidget {
  const ConfiguredNotifications({super.key});

  @override
  State<ConfiguredNotifications> createState() => _ConfiguredNotificationsState();
}

class _ConfiguredNotificationsState extends State<ConfiguredNotifications> {
  bool _grouped = false;
  List<AppNotification>? _items;
  NotificationPage? _page;
  bool _loadingMore = false;
  Object? _error;
  int _version = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load({bool more = false}) async {
    final version = ++_version;
    setState(() {
      _error = null;
      _loadingMore = more;
      if (!more) {
        _items = null;
        _page = null;
      }
    });
    try {
      final page = await NotificationApi.getReminders(groupByAppointment: _grouped, page: more ? _page!.page + 1 : 0);
      if (!mounted || version != _version) return;
      setState(() {
        _items = more
            ? [..._items!, ...page.items.where((n) => !_items!.any((other) => other.id == n.id))]
            : page.items;
        _page = page;
      });
    } catch (error) {
      if (mounted && version == _version) setState(() => _error = error);
    }
    if (mounted && version == _version) setState(() => _loadingMore = false);
  }

  Future<String?> _scope(AppNotification notification, {bool deleting = false}) async {
    if (notification.seriesId == null) return 'ONE';
    return showDialog<String>(
      context: context,
      builder: (context) => SimpleDialog(
        title: Text(deleting ? 'Delete one notification or the series?' : 'Edit one notification or the series?'),
        children: [
          SimpleDialogOption(
            onPressed: () => Navigator.pop(context, 'ONE'),
            child: const Text('Only this notification'),
          ),
          SimpleDialogOption(
            onPressed: () => Navigator.pop(context, 'SERIES'),
            child: const Text('All remaining in this series'),
          ),
          SimpleDialogOption(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
        ],
      ),
    );
  }

  Future<void> _edit(AppNotification notification) async {
    final scope = await _scope(notification);
    if (scope == null || !mounted) return;
    if (await showReminderForm(context, notification: notification, scope: scope) && mounted) await _load();
  }

  Future<void> _delete(AppNotification notification) async {
    final scope = await _scope(notification, deleting: true);
    if (scope == null || !mounted) return;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Delete notification?'),
        content: Text(
          scope == 'SERIES'
              ? 'All remaining notifications in this series will be deleted.'
              : 'This notification will no longer be sent.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Keep it')),
          TextButton(onPressed: () => Navigator.pop(context, true), child: const Text('Delete')),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    try {
      await NotificationApi.deleteReminder(notification.id, scope: scope);
      if (mounted) await _load();
      UnreadNotifications.instance.refresh();
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Widget _notification(AppNotification notification) => Card(
    child: Padding(
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(notification.title, style: const TextStyle(fontWeight: FontWeight.w700)),
              ),
              PopupMenuButton<String>(
                tooltip: 'Notification actions',
                itemBuilder: (_) => const [
                  PopupMenuItem(value: 'edit', child: Text('Edit')),
                  PopupMenuItem(value: 'delete', child: Text('Delete')),
                ],
                onSelected: (action) => action == 'edit' ? _edit(notification) : _delete(notification),
              ),
            ],
          ),
          Text(notification.message),
          Hint(DateFormat.yMMMd().add_jm().format(notification.scheduledAt!)),
          if (notification.seriesId != null) const Text('Part of a repeating series', style: TextStyle(fontSize: 12)),
          if (!_grouped && notification.appointmentId != null)
            TextButton.icon(
              onPressed: () => context.go('/visits/${notification.appointmentId}'),
              icon: const Icon(Icons.description_outlined),
              label: const Text('Open medical record'),
            ),
        ],
      ),
    ),
  );

  @override
  Widget build(BuildContext context) {
    final groups = <String?, List<AppNotification>>{};
    for (final notification in _items ?? <AppNotification>[]) {
      groups.putIfAbsent(notification.appointmentId, () => []).add(notification);
    }
    return PageBody(
      onRefresh: _load,
      children: [
        FilledButton.icon(
          onPressed: () async {
            if (await showReminderForm(context) && mounted) await _load();
          },
          icon: const Icon(Icons.add),
          label: const Text('New notification'),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Group by appointment'),
          value: _grouped,
          onChanged: (value) {
            setState(() => _grouped = value);
            _load();
          },
        ),
        const Hint(
          'Upcoming reminders. Times below use your phone’s time zone. Delivered notifications stay in the inbox.',
        ),
        ErrorMessage(_error),
        if (_items == null && _error == null) const Hint('Loading configured notifications…'),
        if (_items?.isEmpty ?? false)
          const EmptyState(
            'No configured notifications.',
            hint: 'Create a reminder or analyze a doctor’s recommendation.',
          ),
        if (_grouped)
          for (final group in groups.entries) ...[
            if (group.key == null)
              const Text('Personal notifications', style: TextStyle(fontWeight: FontWeight.w700))
            else
              NotificationAppointment(key: ValueKey(group.key), appointmentId: group.key!),
            for (final notification in group.value) _notification(notification),
          ]
        else
          for (final notification in _items ?? <AppNotification>[]) _notification(notification),
        if (_page?.hasMore ?? false) LoadMoreButton(loading: _loadingMore, onPressed: () => _load(more: true)),
      ],
    );
  }
}
