import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';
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
import '../utils/dates.dart';
import '../utils/time_zones.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../widgets/file_viewer.dart';
import '../widgets/reviews.dart';
import '../widgets/stars.dart';
import '../widgets/status_actions.dart';
import '../widgets/status_badge.dart';
import '../widgets/working_hours_sheet.dart';
import '../i18n/language.dart';

/// Everything about one doctor: specializations, practice, clinics, contacts, working hours, license and reviews.
/// Administrators check and activate or deactivate doctors here and remove reviews; they do not book or review them.
class DoctorScreen extends StatefulWidget {
  const DoctorScreen({super.key, required this.doctorId});

  final String doctorId;

  @override
  State<DoctorScreen> createState() => _DoctorScreenState();
}

class _DoctorScreenState extends State<DoctorScreen> {
  late Future<Doctor> _doctor = DoctorApi.getDoctor(widget.doctorId);
  late Future<List<ClinicDoctor>> _clinics = ClinicApi.getDoctorClinics(widget.doctorId);
  late final Future<Rating> _rating = FeedbackApi.getDoctorRating(widget.doctorId);

  bool get _isYou => widget.doctorId == TokenStorage.instance.userId;

  bool get _isAdmin => CurrentUser.instance.hasRole('ADMIN');

  Future<void> _setStatus(String status) async {
    final doctor = await DoctorApi.updateStatus(widget.doctorId, status);
    if (mounted) setState(() => _doctor = Future.value(doctor));
  }

  Future<void> _reload() async {
    final doctor = DoctorApi.getDoctor(widget.doctorId);
    setState(() {
      _doctor = doctor;
      _clinics = ClinicApi.getDoctorClinics(widget.doctorId);
    });
    await doctor;
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<Doctor>(
        future: _doctor,
        builder: (context, snapshot) {
          final doctor = snapshot.data;
          return Scaffold(
            appBar: AppBar(title: Text(doctor == null ? t('Specialist') : t('Dr. {name}', {'name': doctor.fullName}))),
            body: doctor == null
                ? Padding(
                    padding: const EdgeInsets.all(16),
                    child: snapshot.hasError ? ErrorMessage(snapshot.error) : Hint(t("Loading the specialist's profile…")),
                  )
                : PageBody(
                    onRefresh: _reload,
                    children: [
                      _hero(context, doctor),
                      _clinicsSection(context, doctor),
                      if (!_isYou && CurrentUser.instance.hasRole('CLINIC_ADMIN') && doctor.status == 'ACTIVE')
                        _InviteToClinic(doctor: doctor, clinics: _clinics),
                      _practice(doctor),
                      _hours(doctor),
                      _license(context, doctor),
                      Hint(t('On Smart Health since {date}', {'date': DateFormat.yMMMM().format(doctor.createdAt)}),
                          padding: EdgeInsets.zero),
                      if (doctor.status == 'ACTIVE')
                        Reviews(
                            doctorId: doctor.userId,
                            name: t('Dr. {name}', {'name': doctor.lastName}),
                            canReview: !_isYou && CurrentUser.instance.isPatient,
                            canModerate: _isAdmin),
                    ],
                  ),
          );
        },
      );

  Widget _hero(BuildContext context, Doctor doctor) => SectionCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Avatar(userId: doctor.userId, name: doctor.fullName, size: 72),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(t('Dr. {name}', {'name': doctor.fullName}), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
                      Text('${doctor.address.city}, ${doctor.address.country}', style: const TextStyle(color: AppColors.muted)),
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
                if (doctor.status != 'ACTIVE') StatusBadge(doctor.status),
                FutureBuilder<Rating>(
                  future: _rating,
                  builder: (context, snapshot) =>
                      snapshot.hasData ? Stars(value: snapshot.data!.average, count: snapshot.data!.count) : const SizedBox.shrink(),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Wrap(spacing: 6, runSpacing: 6, children: [for (final s in doctor.specializations) Tag(t(s.name))]),
            const SizedBox(height: 12),
            if (_isAdmin)
              StatusActions(status: doctor.status, onSetStatus: _setStatus)
            else if (_isYou)
              OutlinedButton(onPressed: () => context.go('/profile/doctor-edit'), child: Text(t('Edit specialist profile')))
            else if (CurrentUser.instance.isPatient)
              FilledButton(onPressed: () => context.push('/doctors/${doctor.userId}/book'), child: Text(t('Book an appointment'))),
          ],
        ),
      );

  /// The clinics the doctor also sees patients at, with their hours there and booking at each.
  Widget _clinicsSection(BuildContext context, Doctor doctor) => FutureBuilder<List<ClinicDoctor>>(
        future: _clinics,
        builder: (context, snapshot) {
          final clinics = snapshot.data ?? const <ClinicDoctor>[];
          if (clinics.isEmpty) return const SizedBox.shrink();
          return SectionCard(
            title: t('Also sees patients at'),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final membership in clinics)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text(membership.clinicName, style: const TextStyle(fontWeight: FontWeight.w700)),
                    subtitle: Text('${membership.clinicAddress.street} ${membership.clinicAddress.houseNumber}, ${membership.clinicAddress.city}\n${describeHours(membership)}'),
                    isThreeLine: true,
                    onTap: () => context.push('/clinics/${membership.clinicId}'),
                    trailing: !_isYou && CurrentUser.instance.isPatient && membership.clinicStatus == 'ACTIVE'
                        ? TextButton(
                            onPressed: () => context.push('/doctors/${doctor.userId}/book?clinic=${membership.clinicId}'),
                            child: Text(t('Book here')),
                          )
                        : null,
                  ),
              ],
            ),
          );
        },
      );

  Widget _practice(Doctor doctor) => SectionCard(
        title: t('Practice and contacts'),
        child: DetailsList([
          (t('Address'), Text('${doctor.address.street} ${doctor.address.houseNumber}\n${doctor.address.city}, ${doctor.address.country}')),
          (t('Email'), _Link(doctor.contactEmail, Uri(scheme: 'mailto', path: doctor.contactEmail))),
          (t('Phone'), _Link(doctor.contactPhone, Uri(scheme: 'tel', path: doctor.contactPhone.replaceAll(RegExp(r'[^+\d]'), '')))),
        ]),
      );

  Widget _hours(Doctor doctor) => SectionCard(
        title: t('Hours at their own practice'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            for (final day in daysOfWeek)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 4),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Text(formatDayOfWeek(day)),
                    doctor.daysOff.contains(day)
                        ? Text(t('Day off'), style: TextStyle(color: AppColors.muted))
                        : Text('${doctor.workStart} – ${doctor.workEnd}'),
                  ],
                ),
              ),
            if (doctor.timeZone != deviceTimeZone) Hint(t("Hours are in the specialist's time zone, {zone}.", {'zone': doctor.timeZone})),
          ],
        ),
      );

  Widget _license(BuildContext context, Doctor doctor) => SectionCard(
        title: t('Medical license'),
        subtitle: t('License number {number}', {'number': doctor.licenseNumber}),
        child: OutlinedButton.icon(
          icon: const Icon(Icons.picture_as_pdf_outlined),
          label: Text(t('View the license')),
          onPressed: () => openFile(context,
              load: () => DoctorApi.getLicenseFile(doctor.userId),
              fileName: 'license-${doctor.licenseNumber.replaceAll(RegExp(r'[^A-Za-z0-9_-]'), '-')}.pdf',
              contentType: 'application/pdf'),
        ),
      );
}

/// Opens the phone's mail or phone app.
class _Link extends StatelessWidget {
  const _Link(this.text, this.uri);

  final String text;
  final Uri uri;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: () => launchUrl(uri),
        child: Text(text, style: const TextStyle(color: AppColors.primary, decoration: TextDecoration.underline)),
      );
}

/// For clinic admins: inviting the doctor to one of the active clinics they manage where the doctor does not work.
class _InviteToClinic extends StatefulWidget {
  const _InviteToClinic({required this.doctor, required this.clinics});

  final Doctor doctor;
  final Future<List<ClinicDoctor>> clinics;

  @override
  State<_InviteToClinic> createState() => _InviteToClinicState();
}

class _InviteToClinicState extends State<_InviteToClinic> {
  List<Clinic>? _open;
  Clinic? _chosen;
  String? _sentFrom;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final managed = await ClinicApi.getClinics(managed: true, size: 100);
      final memberships = await widget.clinics;
      final open = managed.items
          .where((clinic) => clinic.isActive && !memberships.any((membership) => membership.clinicId == clinic.id))
          .toList();
      if (mounted) {
        setState(() {
          _open = open;
          _chosen = open.firstOrNull;
        });
      }
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _invite() async {
    setState(() => _error = null);
    try {
      await ClinicApi.createRequest(_chosen!.id, widget.doctor.userId, null);
      setState(() => _sentFrom = _chosen!.name);
    } catch (error) {
      setState(() => _error = error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final open = _open;
    if (open == null || open.isEmpty) return _error == null ? const SizedBox.shrink() : ErrorMessage(_error);
    return SectionCard(
      title: t('Invite to your clinic'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (_sentFrom != null)
            Hint(t('Invitation sent from {clinic}. Dr. {name} is notified.', {'clinic': _sentFrom, 'name': widget.doctor.lastName}))
          else ...[
            DropdownButtonFormField<Clinic>(
              initialValue: _chosen,
              decoration: InputDecoration(labelText: t('Clinic')),
              items: [for (final clinic in open) DropdownMenuItem(value: clinic, child: Text(clinic.name))],
              onChanged: (clinic) => setState(() => _chosen = clinic),
            ),
            const SizedBox(height: 8),
            FilledButton(onPressed: _invite, child: Text(t('Invite'))),
          ],
          ErrorMessage(_error),
        ],
      ),
    );
  }
}
