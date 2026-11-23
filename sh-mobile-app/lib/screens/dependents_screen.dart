import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/guardianship_api.dart';
import '../models/guardianship.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

/// For guardians: the patients under 18 they act for, and requests to become a guardian. A guardian books a
/// dependent's appointments, sees their medical history and gets their notifications, and can end it at any time.
class DependentsScreen extends StatefulWidget {
  const DependentsScreen({super.key});

  @override
  State<DependentsScreen> createState() => _DependentsScreenState();
}

class _DependentsScreenState extends State<DependentsScreen> {
  List<Guardianship>? _guardianships;
  Object? _error;
  String? _busyId;
  String? _endingId;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final loaded = await GuardianshipApi.getGuardianships();
      if (mounted) setState(() => _guardianships = loaded.where((item) => item.guardian.id == currentUserId).toList());
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _act(String id, Future<void> Function() action) async {
    setState(() {
      _busyId = id;
      _error = null;
    });
    try {
      await action();
      _endingId = null;
      await _load();
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _busyId = null);
  }

  String _ageText(Person person) {
    final years = person.age();
    return years == null ? '' : plural(years, '{count} year old', '{count} years old');
  }

  @override
  Widget build(BuildContext context) {
    final requests = _guardianships?.where((item) => !item.isAccepted).toList() ?? const <Guardianship>[];
    final dependents = _guardianships?.where((item) => item.isAccepted).toList() ?? const <Guardianship>[];
    return Scaffold(
      appBar: AppBar(title: Text(t('Dependents'))),
      body: PageBody(
        onRefresh: _load,
        children: [
          Hint(t('Patients under 18 you are a guardian of: you book their appointments and see their medical history and notifications.'),
              padding: EdgeInsets.zero),
          Hint(t('{count} of {max}', {'count': dependents.length, 'max': Guardianship.maxDependents})),
          ErrorMessage(_error),
          if (_guardianships == null && _error == null) Hint(t('Loading…')),
          if (_guardianships != null && dependents.isEmpty)
            EmptyState(t('You have no dependents.'),
                hint: t('A patient under 18 finds you by your name or email and asks you to be their guardian.')),
          for (final item in dependents)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: Avatar(userId: item.dependent.id, name: item.dependent.fullName),
                      title: Text(item.dependent.fullName, style: const TextStyle(fontWeight: FontWeight.w700)),
                      subtitle: Text(_ageText(item.dependent)),
                    ),
                    if (_endingId == item.id)
                      ConfirmBox(
                        question: t('Stop being the guardian of {name}? You will no longer see their appointments, history and notifications.',
                            {'name': item.dependent.fullName}),
                        confirmLabel: t('Yes, stop'),
                        busyLabel: t('Saving…'),
                        busy: _busyId == item.id,
                        onConfirm: () => _act(item.id, () => GuardianshipApi.remove(item.id)),
                        onCancel: () => setState(() => _endingId = null),
                      )
                    else
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          FilledButton(onPressed: () => context.go('/doctors'), child: Text(t('Book an appointment'))),
                          OutlinedButton(
                            onPressed: () => context.push('/visits?patient=${item.dependent.id}&upcoming=true'),
                            child: Text(t('Appointments')),
                          ),
                          OutlinedButton(
                            onPressed: () => context.push('/visits?patient=${item.dependent.id}'),
                            child: Text(t('Medical history')),
                          ),
                          TextButton(onPressed: () => setState(() => _endingId = item.id), child: Text(t('Stop being guardian'))),
                        ],
                      ),
                  ],
                ),
              ),
            ),
          if (requests.isNotEmpty) ...[
            const SizedBox(height: 16),
            Text(t('Guardian requests'), style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
            for (final item in requests)
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: Avatar(userId: item.dependent.id, name: item.dependent.fullName),
                        title: Text(t('{name} asks you to be their guardian', {'name': item.dependent.fullName}),
                            style: const TextStyle(fontWeight: FontWeight.w700)),
                        subtitle: Text([formatLongDate(item.createdAt), _ageText(item.dependent)]
                            .where((part) => part.isNotEmpty)
                            .join(' · ')),
                      ),
                      Wrap(
                        spacing: 8,
                        children: [
                          FilledButton(
                            onPressed: _busyId == item.id ? null : () => _act(item.id, () => GuardianshipApi.accept(item.id)),
                            child: Text(t('Accept')),
                          ),
                          OutlinedButton(
                            onPressed: _busyId == item.id ? null : () => _act(item.id, () => GuardianshipApi.remove(item.id)),
                            child: Text(t('Decline')),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
          ],
        ],
      ),
    );
  }
}
