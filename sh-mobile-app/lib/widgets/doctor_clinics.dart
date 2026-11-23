import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../api/token_storage.dart';
import '../models/clinic.dart';
import 'common.dart';
import 'membership_request_tile.dart';
import 'status_badge.dart';
import 'working_hours_sheet.dart';
import '../i18n/language.dart';

/// The clinics the signed-in doctor works at, one at a time with a switcher, with their hours at each and leaving
/// it, and the invitations and requests waiting for an answer.
class DoctorClinics extends StatefulWidget {
  const DoctorClinics({super.key});

  @override
  State<DoctorClinics> createState() => _DoctorClinicsState();
}

class _DoctorClinicsState extends State<DoctorClinics> {
  List<ClinicDoctor>? _memberships;
  List<MembershipRequest>? _requests;
  String? _selectedId;
  bool _confirming = false;
  bool _busy = false;
  Object? _error;

  String get _userId => TokenStorage.instance.userId!;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final memberships = await ClinicApi.getDoctorClinics(_userId);
      final requests = await ClinicApi.getRequests(doctorId: _userId, status: 'PENDING');
      if (!mounted) return;
      setState(() {
        _memberships = memberships;
        _requests = requests;
        if (!memberships.any((m) => m.clinicId == _selectedId)) _selectedId = memberships.firstOrNull?.clinicId;
        _confirming = false;
        _busy = false;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _editHours(ClinicDoctor membership) async {
    final changed = await showWorkingHoursSheet<ClinicDoctor>(context, membership,
        (start, end, daysOff) => ClinicApi.updateWorkingHours(membership.clinicId, _userId, start, end, daysOff));
    if (changed != null) {
      setState(() => _memberships = [for (final m in _memberships!) m.clinicId == changed.clinicId ? changed : m]);
    }
  }

  Future<void> _leave(ClinicDoctor membership) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ClinicApi.removeDoctor(membership.clinicId, _userId);
      await _load();
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _busy = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final memberships = _memberships;
    final selected = memberships?.where((m) => m.clinicId == _selectedId).firstOrNull;
    return SectionCard(
      title: t('My clinics'),
      subtitle: t('Patients can book you at each clinic in the hours you set there.'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ErrorMessage(_error),
          if (memberships == null && _error == null) Hint(t('Loading your clinics…')),
          if (memberships != null && memberships.isEmpty) Hint(t('You do not work at any clinic yet.'), padding: EdgeInsets.zero),
          if (memberships != null && memberships.length > 1)
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final membership in memberships)
                  ChoiceChip(
                    label: Text(membership.clinicName),
                    selected: membership.clinicId == _selectedId,
                    onSelected: (_) => setState(() {
                      _selectedId = membership.clinicId;
                      _confirming = false;
                    }),
                  ),
              ],
            ),
          if (selected != null) ...[
            const SizedBox(height: 8),
            ListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(selected.clinicName, style: const TextStyle(fontWeight: FontWeight.w700)),
              subtitle: Text('${selected.clinicAddress.street} ${selected.clinicAddress.houseNumber}, ${selected.clinicAddress.city}'),
              trailing: selected.clinicStatus == 'ACTIVE' ? const Icon(Icons.chevron_right) : StatusBadge(selected.clinicStatus),
              onTap: () => context.push('/clinics/${selected.clinicId}'),
            ),
            DetailsList([
              (t('Your hours here'), Text('${describeHours(selected)} (${selected.timeZone})')),
            ]),
            if (_confirming)
              ConfirmBox(
                question: t('Leave {clinic}? Its admins are told, and patients can no longer book you there.', {'clinic': selected.clinicName}),
                confirmLabel: t('Leave'),
                busyLabel: t('Leaving…'),
                cancelLabel: t('Stay'),
                busy: _busy,
                onConfirm: () => _leave(selected),
                onCancel: () => setState(() => _confirming = false),
              )
            else
              Wrap(
                spacing: 8,
                children: [
                  OutlinedButton(onPressed: () => _editHours(selected), child: Text(t('Change hours'))),
                  OutlinedButton(onPressed: () => setState(() => _confirming = true), child: Text(t('Leave clinic'))),
                ],
              ),
          ],
          if (_requests?.isNotEmpty ?? false) ...[
            const Divider(height: 24),
            Text(t('Waiting for an answer'), style: TextStyle(fontWeight: FontWeight.w700)),
            for (final request in _requests!)
              MembershipRequestTile(key: ValueKey(request.id), request: request, forClinic: false, onDecided: (_) => _load()),
          ],
          const SizedBox(height: 8),
          TextButton(onPressed: () => context.go('/clinics'), child: Text(t('Find clinics to join'))),
        ],
      ),
    );
  }
}
