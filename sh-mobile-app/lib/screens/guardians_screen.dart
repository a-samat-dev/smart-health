import 'package:flutter/material.dart';

import '../api/guardianship_api.dart';
import '../models/guardianship.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

/// For patients under 18, who cannot book appointments themselves: their guardians, and finding an adult to ask.
/// Once the adult accepts, they book for the patient.
class GuardiansScreen extends StatefulWidget {
  const GuardiansScreen({super.key});

  @override
  State<GuardiansScreen> createState() => _GuardiansScreenState();
}

class _GuardiansScreenState extends State<GuardiansScreen> {
  final _search = TextEditingController();
  List<Guardianship>? _guardianships;
  List<Person>? _found;
  Object? _error;
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final loaded = await GuardianshipApi.getGuardianships();
      if (mounted) setState(() => _guardianships = loaded.where((item) => item.dependent.id == currentUserId).toList());
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _find() async {
    setState(() => _error = null);
    try {
      final found = await GuardianshipApi.findCandidates(_search.text.trim());
      if (mounted) setState(() => _found = found);
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _act(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action();
      await _load();
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    final guardianships = _guardianships;
    final askedIds = guardianships?.map((item) => item.guardian.id).toSet() ?? const <String>{};
    final hasRoom = guardianships != null && guardianships.length < Guardianship.maxGuardians;
    return Scaffold(
      appBar: AppBar(title: Text(t('My guardians'))),
      body: PageBody(
        onRefresh: _load,
        children: [
          Hint(t('Patients under 18 book appointments through a guardian, who also sees their medical history and notifications.'),
              padding: EdgeInsets.zero),
          Hint(t('{count} of {max}', {'count': guardianships?.length ?? 0, 'max': Guardianship.maxGuardians})),
          ErrorMessage(_error),
          if (guardianships == null && _error == null) Hint(t('Loading…')),
          if (guardianships != null && guardianships.isEmpty)
            EmptyState(t('You have no guardians yet.'), hint: t('Ask a parent or another adult you trust, below.')),
          for (final item in guardianships ?? const <Guardianship>[])
            Card(
              child: ListTile(
                leading: Avatar(userId: item.guardian.id, name: item.guardian.fullName),
                title: Text(item.guardian.fullName, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text(item.isAccepted
                    ? t('Your guardian')
                    : t('Asked on {date}, waiting for an answer', {'date': formatLongDate(item.createdAt)})),
                trailing: item.isAccepted
                    ? null
                    : TextButton(
                        onPressed: _busy ? null : () => _act(() => GuardianshipApi.remove(item.id)),
                        child: Text(t('Cancel request')),
                      ),
              ),
            ),
          if (hasRoom) ...[
            const SizedBox(height: 16),
            Text(t('Find a guardian'), style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
            const SizedBox(height: 8),
            TextField(
              controller: _search,
              textInputAction: TextInputAction.search,
              onSubmitted: (_) => _find(),
              decoration: InputDecoration(
                labelText: t('Name or email'),
                hintText: t('Such as Omarova or parent@example.com'),
                suffixIcon: IconButton(icon: const Icon(Icons.search), tooltip: t('Search'), onPressed: _find),
              ),
            ),
            if (_found != null && _found!.isEmpty) Hint(t('No one found. Check the spelling, or search by email.')),
            for (final person in _found ?? const <Person>[])
              Card(
                child: ListTile(
                  leading: Avatar(userId: person.id, name: person.fullName),
                  title: Text(person.fullName, style: const TextStyle(fontWeight: FontWeight.w700)),
                  trailing: askedIds.contains(person.id)
                      ? Text(t('Asked'))
                      : FilledButton(
                          onPressed: _busy ? null : () => _act(() => GuardianshipApi.requestGuardian(person.id)),
                          child: Text(t('Ask to be my guardian')),
                        ),
                ),
              ),
          ],
        ],
      ),
    );
  }
}
