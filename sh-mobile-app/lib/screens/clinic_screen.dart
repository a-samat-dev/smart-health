import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../api/clinic_api.dart';
import '../api/doctor_api.dart';
import '../api/feedback_api.dart';
import '../api/token_storage.dart';
import '../auth/current_user.dart';
import '../models/clinic.dart';
import '../models/doctor.dart';
import '../models/feedback.dart';
import '../theme.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../widgets/membership_request_tile.dart';
import '../widgets/reviews.dart';
import '../widgets/stars.dart';
import '../widgets/status_actions.dart';
import '../widgets/status_badge.dart';
import '../widgets/working_hours_sheet.dart';
import 'clinics_screen.dart';
import '../i18n/language.dart';

/// A clinic's profile, doctors and reviews. Its admins manage it here, doctors ask to join, and administrators
/// activate or deactivate it and manage it as its admins do; they do not book or review.
class ClinicScreen extends StatefulWidget {
  const ClinicScreen({super.key, required this.clinicId});

  final String clinicId;

  @override
  State<ClinicScreen> createState() => _ClinicScreenState();
}

class _ClinicScreenState extends State<ClinicScreen> {
  Clinic? _clinic;
  List<ClinicDoctor>? _doctors;
  Object? _error;
  late final Future<Rating> _rating = FeedbackApi.getClinicRating(widget.clinicId);

  String? get _userId => TokenStorage.instance.userId;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final clinic = await ClinicApi.getClinic(widget.clinicId);
      final doctors = await ClinicApi.getClinicDoctors(widget.clinicId);
      if (mounted) {
        setState(() {
          _clinic = clinic;
          _doctors = doctors;
          _error = null;
        });
      }
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _setStatus(String status) async {
    final clinic = await ClinicApi.updateStatus(widget.clinicId, status);
    if (mounted) setState(() => _clinic = clinic);
  }

  @override
  Widget build(BuildContext context) {
    final clinic = _clinic;
    final doctors = _doctors;
    if (clinic == null || doctors == null) {
      return Scaffold(
        appBar: AppBar(title: Text(t('Clinic'))),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _error == null ? Hint(t('Loading the clinic…')) : ErrorMessage(_error),
        ),
      );
    }
    final isManager = clinic.isManagedBy(_userId);
    // Administrators manage every clinic as its admins do; a clinic admin manages only their own.
    final isAdmin = CurrentUser.instance.hasRole('ADMIN');
    final canManage = isManager || isAdmin;
    final isMember = doctors.any((membership) => membership.doctorId == _userId);
    return Scaffold(
      appBar: AppBar(
        title: Text(clinic.name),
        actions: [
          if (canManage)
            IconButton(
              tooltip: t('Edit clinic'),
              icon: const Icon(Icons.edit_outlined),
              onPressed: () async {
                await context.push('/clinics/${clinic.id}/edit');
                _load();
              },
            ),
        ],
      ),
      body: PageBody(
        onRefresh: _load,
        children: [
          SectionCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    ClinicMark(clinic.name, size: 64),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(clinic.name, style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
                          Text('${clinic.address.city}, ${clinic.address.country}',
                              style: const TextStyle(color: AppColors.muted)),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    if (!clinic.isActive) StatusBadge(clinic.status),
                    FutureBuilder<Rating>(
                      future: _rating,
                      builder: (context, snapshot) => snapshot.hasData
                          ? Stars(value: snapshot.data!.average, count: snapshot.data!.count)
                          : const SizedBox.shrink(),
                    ),
                  ],
                ),
                if (isAdmin) ...[
                  const SizedBox(height: 12),
                  StatusActions(status: clinic.status, onSetStatus: _setStatus),
                ],
              ],
            ),
          ),
          if (CurrentUser.instance.hasRole('DOCTOR') && !isMember && clinic.isActive)
            _JoinClinic(clinic: clinic, onJoined: _load),
          SectionCard(title: t('About'), child: Text(clinic.description)),
          SectionCard(
            title: t('Address and contacts'),
            child: DetailsList([
              (t('Address'), Text('${clinic.address.street} ${clinic.address.houseNumber}\n${clinic.address.city}, ${clinic.address.country}')),
              (t('Email'), _Link(clinic.contactEmail, Uri(scheme: 'mailto', path: clinic.contactEmail))),
              (t('Phone'), _Link(clinic.contactPhone, Uri(scheme: 'tel', path: clinic.contactPhone.replaceAll(RegExp(r'[^+\d]'), '')))),
              if (clinic.website != null) (t('Website'), _Link(clinic.website!, Uri.parse(clinic.website!))),
              (t('Time zone'), Text(clinic.timeZone)),
            ]),
          ),
          SectionCard(
            title: '${t('Specialists')} (${doctors.length})',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (doctors.isEmpty) Hint(t('No specialists work here yet.'), padding: EdgeInsets.zero),
                for (final membership in doctors)
                  _ClinicDoctorTile(
                    clinic: clinic,
                    membership: membership,
                    isManager: canManage,
                    onChanged: (changed) => setState(() => _doctors =
                        [for (final d in doctors) d.doctorId == changed.doctorId ? changed : d]),
                    onRemoved: (doctorId) =>
                        setState(() => _doctors = doctors.where((d) => d.doctorId != doctorId).toList()),
                  ),
              ],
            ),
          ),
          if (canManage) _ManageRequests(clinic: clinic, members: doctors, onJoined: _load),
          if (clinic.isActive)
            Reviews(
                clinicId: clinic.id,
                name: clinic.name,
                canReview: !isManager && CurrentUser.instance.isPatient,
                canModerate: isAdmin),
        ],
      ),
    );
  }
}

class _Link extends StatelessWidget {
  const _Link(this.text, this.uri);

  final String text;
  final Uri uri;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: () => launchUrl(uri),
        child: Text(text,
            style: TextStyle(color: Theme.of(context).colorScheme.primary, decoration: TextDecoration.underline)),
      );
}

/// A doctor at the clinic, with booking them here, except for administrators. The clinic's admins change their hours
/// or remove them.
class _ClinicDoctorTile extends StatefulWidget {
  const _ClinicDoctorTile(
      {required this.clinic, required this.membership, required this.isManager, required this.onChanged, required this.onRemoved});

  final Clinic clinic;
  final ClinicDoctor membership;
  final bool isManager;
  final ValueChanged<ClinicDoctor> onChanged;
  final ValueChanged<String> onRemoved;

  @override
  State<_ClinicDoctorTile> createState() => _ClinicDoctorTileState();
}

class _ClinicDoctorTileState extends State<_ClinicDoctorTile> {
  bool _confirming = false;
  bool _busy = false;
  Object? _error;

  Future<void> _remove() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ClinicApi.removeDoctor(widget.clinic.id, widget.membership.doctorId);
      widget.onRemoved(widget.membership.doctorId);
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _busy = false;
        });
      }
    }
  }

  Future<void> _editHours() async {
    final changed = await showWorkingHoursSheet<ClinicDoctor>(context, widget.membership,
        (start, end, daysOff) => ClinicApi.updateWorkingHours(widget.clinic.id, widget.membership.doctorId, start, end, daysOff));
    if (changed != null) widget.onChanged(changed);
  }

  @override
  Widget build(BuildContext context) {
    final membership = widget.membership;
    final isYou = membership.doctorId == TokenStorage.instance.userId;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          InkWell(
            onTap: () => context.push('/doctors/${membership.doctorId}'),
            child: Row(
              children: [
                Avatar(userId: membership.doctorId, name: membership.doctorName),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(t('Dr. {name}', {'name': membership.doctorName}), style: const TextStyle(fontWeight: FontWeight.w700)),
                      Text(membership.specializations.split(', ').map(t).join(', '), style: const TextStyle(color: AppColors.muted)),
                      Text(describeHours(membership), style: const TextStyle(color: AppColors.muted, fontSize: 13)),
                    ],
                  ),
                ),
              ],
            ),
          ),
          Wrap(
            spacing: 8,
            children: [
              if (widget.clinic.isActive && !isYou && CurrentUser.instance.isPatient)
                TextButton(
                  onPressed: () => context.push('/doctors/${membership.doctorId}/book?clinic=${widget.clinic.id}'),
                  child: Text(t('Book here')),
                ),
              if (widget.isManager && !_confirming) ...[
                TextButton(onPressed: _editHours, child: Text(t('Edit hours'))),
                TextButton(
                  style: TextButton.styleFrom(foregroundColor: AppColors.errorText),
                  onPressed: () => setState(() => _confirming = true),
                  child: Text(t('Remove')),
                ),
              ],
            ],
          ),
          if (_confirming)
            ConfirmBox(
              question: t('Remove Dr. {name} from {clinic}? They are told, and patients can no longer book them here.', {'name': membership.doctorName, 'clinic': widget.clinic.name}),
              confirmLabel: t('Remove'),
              busyLabel: t('Removing…'),
              cancelLabel: t('Keep'),
              busy: _busy,
              onConfirm: _remove,
              onCancel: () => setState(() => _confirming = false),
            ),
          ErrorMessage(_error),
        ],
      ),
    );
  }
}

/// For the clinic's admins: requests waiting for an answer, and inviting doctors found by name.
class _ManageRequests extends StatefulWidget {
  const _ManageRequests({required this.clinic, required this.members, required this.onJoined});

  final Clinic clinic;
  final List<ClinicDoctor> members;
  final VoidCallback onJoined;

  @override
  State<_ManageRequests> createState() => _ManageRequestsState();
}

class _ManageRequestsState extends State<_ManageRequests> {
  List<MembershipRequest>? _requests;
  List<Doctor>? _found;
  final Set<String> _invited = {};
  final _search = TextEditingController();
  Object? _error;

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
      final requests = await ClinicApi.getRequests(clinicId: widget.clinic.id, status: 'PENDING');
      if (mounted) setState(() => _requests = requests);
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _find() async {
    setState(() => _error = null);
    try {
      final found = await DoctorApi.getDoctors(name: _search.text.trim(), size: 8);
      setState(() => _found = found.items);
    } catch (error) {
      setState(() => _error = error);
    }
  }

  Future<void> _invite(Doctor doctor) async {
    setState(() => _error = null);
    try {
      await ClinicApi.createRequest(widget.clinic.id, doctor.userId, null);
      setState(() => _invited.add(doctor.userId));
      _load();
    } catch (error) {
      setState(() => _error = error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final requests = _requests;
    final pending = {...?requests?.map((request) => request.doctorId), ..._invited};
    return SectionCard(
      title: t('Requests'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (!widget.clinic.isActive) Hint(t('Specialists can join once an administrator approves the clinic.')),
          if (requests != null && requests.isEmpty) Hint(t('No requests waiting for an answer.'), padding: EdgeInsets.zero),
          for (final request in requests ?? const <MembershipRequest>[])
            MembershipRequestTile(
              key: ValueKey(request.id),
              request: request,
              forClinic: true,
              onDecided: (decided) {
                _load();
                if (decided.status == 'ACCEPTED') widget.onJoined();
              },
            ),
          if (widget.clinic.isActive) ...[
            const Divider(height: 24),
            Text(t('Invite a specialist'), style: TextStyle(fontWeight: FontWeight.w700)),
            const SizedBox(height: 8),
            TextField(
              controller: _search,
              decoration: InputDecoration(
                labelText: t("Specialist's name"),
                suffixIcon: IconButton(tooltip: t('Search'), icon: Icon(Icons.search), onPressed: _find),
              ),
              textInputAction: TextInputAction.search,
              onSubmitted: (_) => _find(),
            ),
            if (_found != null && _found!.isEmpty) Hint(t('No specialists found.')),
            for (final doctor in _found ?? const <Doctor>[])
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(t('Dr. {name}', {'name': doctor.fullName})),
                subtitle: Text('${doctor.specializations.map((s) => t(s.name)).join(', ')} · ${doctor.address.city}'),
                trailing: widget.members.any((member) => member.doctorId == doctor.userId)
                    ? Text(t('Works here'))
                    : pending.contains(doctor.userId)
                        ? Text(t('Invited'))
                        : FilledButton(onPressed: () => _invite(doctor), child: Text(t('Invite'))),
              ),
          ],
          ErrorMessage(_error),
        ],
      ),
    );
  }
}

/// For a doctor who does not work here: asking to join, or answering the clinic's invitation.
class _JoinClinic extends StatefulWidget {
  const _JoinClinic({required this.clinic, required this.onJoined});

  final Clinic clinic;
  final VoidCallback onJoined;

  @override
  State<_JoinClinic> createState() => _JoinClinicState();
}

class _JoinClinicState extends State<_JoinClinic> {
  bool _loaded = false;
  MembershipRequest? _pending;
  final _message = TextEditingController();
  bool _asking = false;
  bool _busy = false;
  Object? _error;

  String get _userId => TokenStorage.instance.userId!;

  @override
  void initState() {
    super.initState();
    ClinicApi.getRequests(doctorId: _userId, status: 'PENDING').then((requests) {
      if (mounted) {
        setState(() {
          _pending = requests.where((request) => request.clinicId == widget.clinic.id).firstOrNull;
          _loaded = true;
        });
      }
    }).catchError((Object error) {
      if (mounted) setState(() => _error = error);
    });
  }

  @override
  void dispose() {
    _message.dispose();
    super.dispose();
  }

  Future<void> _ask() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final message = _message.text.trim();
      final created = await ClinicApi.createRequest(widget.clinic.id, _userId, message.isEmpty ? null : message);
      setState(() {
        _pending = created;
        _asking = false;
      });
    } catch (error) {
      _error = error;
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    if (!_loaded) return _error == null ? const SizedBox.shrink() : ErrorMessage(_error);
    final pending = _pending;
    return SectionCard(
      title: t('Work here?'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (pending != null)
            MembershipRequestTile(
              request: pending,
              forClinic: false,
              onDecided: (decided) {
                setState(() => _pending = null);
                if (decided.status == 'ACCEPTED') widget.onJoined();
              },
            )
          else if (_asking) ...[
            TextField(
              controller: _message,
              minLines: 2,
              maxLines: 4,
              maxLength: 500,
              decoration: InputDecoration(labelText: t('A note for {clinic} (optional)', {'clinic': widget.clinic.name})),
            ),
            FilledButton(onPressed: _busy ? null : _ask, child: Text(_busy ? t('Sending…') : t('Send request'))),
            TextButton(onPressed: _busy ? null : () => setState(() => _asking = false), child: Text(t('Cancel'))),
          ] else ...[
            Hint(t("The clinic's admins accept or decline your request."), padding: EdgeInsets.zero),
            FilledButton(onPressed: () => setState(() => _asking = true), child: Text(t('Ask to join'))),
          ],
          ErrorMessage(_error),
        ],
      ),
    );
  }
}
