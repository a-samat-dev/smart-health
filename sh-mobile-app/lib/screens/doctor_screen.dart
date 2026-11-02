import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart';
import 'package:url_launcher/url_launcher.dart';

import '../api/doctor_api.dart';
import '../api/feedback_api.dart';
import '../api/token_storage.dart';
import '../models/doctor.dart';
import '../models/feedback.dart';
import '../theme.dart';
import '../utils/dates.dart';
import '../utils/paged_list.dart';
import '../utils/time_zones.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../widgets/feedback_item.dart';
import '../widgets/file_viewer.dart';

/// Everything about one doctor: specializations, practice, contacts, working hours, license and feedback.
class DoctorScreen extends StatefulWidget {
  const DoctorScreen({super.key, required this.doctorId});

  final String doctorId;

  @override
  State<DoctorScreen> createState() => _DoctorScreenState();
}

class _DoctorScreenState extends State<DoctorScreen> {
  late Future<Doctor> _doctor = DoctorApi.getDoctor(widget.doctorId);

  bool get _isYou => widget.doctorId == TokenStorage.instance.userId;

  Future<void> _reload() async {
    final doctor = DoctorApi.getDoctor(widget.doctorId);
    setState(() => _doctor = doctor);
    await doctor;
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<Doctor>(
        future: _doctor,
        builder: (context, snapshot) {
          final doctor = snapshot.data;
          return Scaffold(
            appBar: AppBar(title: Text(doctor == null ? 'Doctor' : 'Dr. ${doctor.fullName}')),
            body: doctor == null
                ? Padding(
                    padding: const EdgeInsets.all(16),
                    child: snapshot.hasError ? ErrorMessage(snapshot.error) : const Hint("Loading the doctor's profile…"),
                  )
                : PageBody(
                    onRefresh: _reload,
                    children: [
                      _hero(context, doctor),
                      _practice(doctor),
                      _hours(doctor),
                      _license(context, doctor),
                      Hint('On Smart Health since ${DateFormat.yMMMM().format(doctor.createdAt)}',
                          padding: EdgeInsets.zero),
                      _DoctorFeedback(doctor: doctor, isYou: _isYou),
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
                      Text('Dr. ${doctor.fullName}', style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
                      Text('${doctor.address.city}, ${doctor.address.country}', style: const TextStyle(color: AppColors.muted)),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Wrap(spacing: 6, runSpacing: 6, children: [for (final s in doctor.specializations) Tag(s.name)]),
            const SizedBox(height: 12),
            if (_isYou)
              OutlinedButton(onPressed: () => context.go('/profile/doctor-edit'), child: const Text('Edit doctor profile'))
            else
              FilledButton(onPressed: () => context.push('/doctors/${doctor.userId}/book'), child: const Text('Book an appointment')),
          ],
        ),
      );

  Widget _practice(Doctor doctor) => SectionCard(
        title: 'Practice and contacts',
        child: DetailsList([
          ('Address', Text('${doctor.address.street} ${doctor.address.houseNumber}\n${doctor.address.city}, ${doctor.address.country}')),
          ('Email', _Link(doctor.contactEmail, Uri(scheme: 'mailto', path: doctor.contactEmail))),
          ('Phone', _Link(doctor.contactPhone, Uri(scheme: 'tel', path: doctor.contactPhone.replaceAll(RegExp(r'[^+\d]'), '')))),
        ]),
      );

  Widget _hours(Doctor doctor) => SectionCard(
        title: 'Working hours',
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
                        ? const Text('Day off', style: TextStyle(color: AppColors.muted))
                        : Text('${doctor.workStart} – ${doctor.workEnd}'),
                  ],
                ),
              ),
            if (doctor.timeZone != deviceTimeZone) Hint("Hours are in the doctor's time zone, ${doctor.timeZone}."),
          ],
        ),
      );

  Widget _license(BuildContext context, Doctor doctor) => SectionCard(
        title: 'Medical license',
        subtitle: 'License number ${doctor.licenseNumber}',
        child: OutlinedButton.icon(
          icon: const Icon(Icons.picture_as_pdf_outlined),
          label: const Text('View the license'),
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

/// Everyone's feedback about the doctor, newest first, with a form to add yours unless it is your page.
class _DoctorFeedback extends StatefulWidget {
  const _DoctorFeedback({required this.doctor, required this.isYou});

  final Doctor doctor;
  final bool isYou;

  @override
  State<_DoctorFeedback> createState() => _DoctorFeedbackState();
}

class _DoctorFeedbackState extends State<_DoctorFeedback> {
  late final PagedList<DoctorFeedbackItem> _list =
      PagedList((page) => FeedbackApi.getDoctorFeedback(widget.doctor.userId, page: page), (item) => item.id);
  final _text = TextEditingController();
  bool _posting = false;
  Object? _postError;

  @override
  void dispose() {
    _list.dispose();
    _text.dispose();
    super.dispose();
  }

  Future<void> _post() async {
    setState(() {
      _posting = true;
      _postError = null;
    });
    try {
      _list.added(await FeedbackApi.createFeedback(widget.doctor.userId, _text.text));
      _text.clear();
    } catch (error) {
      _postError = error;
    }
    if (mounted) setState(() => _posting = false);
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: _list,
        builder: (context, _) => SectionCard(
          title: 'Patient feedback${_list.items == null ? '' : ' (${_list.totalItems})'}',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (!widget.isYou) ...[
                TextField(
                  controller: _text,
                  minLines: 3,
                  maxLines: 6,
                  maxLength: maxFeedbackLength,
                  decoration: InputDecoration(
                    labelText: 'Share your experience with Dr. ${widget.doctor.lastName}',
                    hintText: 'How was your visit? What went well, what could be better?',
                    alignLabelWithHint: true,
                  ),
                  onChanged: (_) => setState(() {}),
                ),
                FilledButton(
                  onPressed: _posting || _text.text.trim().isEmpty ? null : _post,
                  child: Text(_posting ? 'Posting…' : 'Post feedback'),
                ),
                ErrorMessage(_postError),
              ],
              ErrorMessage(_list.error),
              if (_list.items == null && _list.error == null) const Hint('Loading feedback…'),
              if (_list.items?.isEmpty ?? false)
                Hint(widget.isYou ? 'No feedback about you yet.' : 'No feedback yet. Be the first to share yours.'),
              for (final feedback in _list.items ?? const <DoctorFeedbackItem>[])
                FeedbackItem(
                  key: ValueKey(feedback.id),
                  feedback: feedback,
                  onChanged: _list.changed,
                  onDeleted: _list.removed,
                ),
              if (_list.hasMore) LoadMoreButton(loading: _list.loadingMore, onPressed: _list.loadMore),
            ],
          ),
        ),
      );
}
