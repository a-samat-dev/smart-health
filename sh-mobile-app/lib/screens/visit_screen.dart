import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../api/medical_record_api.dart';
import '../models/appointment.dart';
import '../models/medical_record.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../utils/files.dart';
import '../widgets/common.dart';
import '../widgets/file_viewer.dart';
import '../widgets/medical_record_analysis.dart';

const _maxRecommendationLength = 4000;

/// One visit: its details and its medical record. The visit's doctor writes the recommendation and attaches
/// documents; the patient reads them.
class VisitScreen extends StatefulWidget {
  const VisitScreen({super.key, required this.appointmentId});

  final String appointmentId;

  @override
  State<VisitScreen> createState() => _VisitScreenState();
}

class _VisitScreenState extends State<VisitScreen> {
  Appointment? _appointment;
  MedicalRecord? _record;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final (appointment, record) = await (
        AppointmentApi.getAppointment(widget.appointmentId),
        MedicalRecordApi.getMedicalRecord(widget.appointmentId),
      ).wait;
      if (mounted) {
        setState(() {
          _appointment = appointment;
          _record = record;
          _error = null;
        });
      }
    } on ParallelWaitError<(Appointment?, MedicalRecord?), (AsyncError?, AsyncError?)> catch (error) {
      if (mounted) setState(() => _error = error.errors.$1?.error ?? error.errors.$2?.error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final appointment = _appointment;
    if (appointment == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Visit')),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _error == null ? const Hint('Loading the visit…') : ErrorMessage(_error),
        ),
      );
    }
    final userId = currentUserId;
    final isPatient = appointment.isPatient(userId);
    final isDoctor = appointment.doctorId == userId;
    return Scaffold(
      appBar: AppBar(title: Text('${appointment.specializationName} visit')),
      body: PageBody(
        onRefresh: _load,
        children: [
          SectionCard(
            title: 'With ${appointment.otherParty(userId)}',
            child: DetailsList([
              ('When', Text('${formatLongDate(appointment.startTime)}\n${formatTimeRange(appointment.startTime, appointment.endTime)}')),
              (
                'Doctor',
                isPatient
                    ? InkWell(
                        onTap: () => context.go('/doctors/${appointment.doctorId}'),
                        child: Text('Dr. ${appointment.doctorName}',
                            style: const TextStyle(color: AppColors.primary, decoration: TextDecoration.underline)),
                      )
                    : Text('Dr. ${appointment.doctorName}')
              ),
              ('Patient', Text(appointment.clientName)),
              ('Specialization', Text(appointment.specializationName)),
              ("Patient's notes", appointment.notes == null ? const EmptyValue('None') : Text(appointment.notes!)),
            ]),
          ),
          if (!appointment.hasStarted)
            const Hint('The medical record can be filled in once the visit starts.')
          else ...[
            SectionCard(
              title: 'Recommendation',
              child: _Recommendation(
                appointment: appointment,
                record: _record,
                isDoctor: isDoctor,
                onSaved: (record) => setState(() => _record = record),
              ),
            ),
            SectionCard(
              title: 'AI recommendation',
              child: MedicalRecordAnalysisView(
                appointmentId: appointment.id,
                record: _record,
                isPatient: isPatient,
              ),
            ),
            SectionCard(
              title: 'Documents',
              child: _Documents(
                appointment: appointment,
                record: _record,
                isDoctor: isDoctor,
                onChanged: (record) => setState(() => _record = record),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

/// The doctor writes it; the patient reads it.
class _Recommendation extends StatefulWidget {
  const _Recommendation({required this.appointment, required this.record, required this.isDoctor, required this.onSaved});

  final Appointment appointment;
  final MedicalRecord? record;
  final bool isDoctor;
  final ValueChanged<MedicalRecord> onSaved;

  @override
  State<_Recommendation> createState() => _RecommendationState();
}

class _RecommendationState extends State<_Recommendation> {
  late final _text = TextEditingController(text: widget.record?.recommendation);
  bool _saving = false;
  bool _saved = false;
  Object? _error;

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    setState(() {
      _saving = true;
      _saved = false;
      _error = null;
    });
    try {
      widget.onSaved(await MedicalRecordApi.saveRecommendation(widget.appointment.id, _text.text));
      _saved = true;
    } catch (error) {
      _error = error;
    }
    if (mounted) setState(() => _saving = false);
  }

  @override
  Widget build(BuildContext context) {
    final saved = widget.record?.recommendation;
    if (!widget.isDoctor) {
      return saved == null
          ? Hint('Dr. ${widget.appointment.doctorName} has not written a recommendation yet.', padding: EdgeInsets.zero)
          : Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(color: AppColors.accentSoft, borderRadius: BorderRadius.circular(10)),
              child: SelectableText(saved),
            );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TextField(
          controller: _text,
          minLines: 4,
          maxLines: 10,
          maxLength: _maxRecommendationLength,
          decoration: InputDecoration(
            labelText: 'Your recommendation for ${widget.appointment.clientName}',
            hintText: 'Treatment, tests to take, when to come back…',
            alignLabelWithHint: true,
          ),
          onChanged: (_) => setState(() => _saved = false),
        ),
        ErrorMessage(_error),
        Row(
          children: [
            Expanded(child: Hint(_saved ? 'Saved.' : 'The patient sees it in their medical history.')),
            FilledButton(
              onPressed: _saving || _text.text == (saved ?? '') ? null : _save,
              child: Text(_saving ? 'Saving…' : 'Save'),
            ),
          ],
        ),
      ],
    );
  }
}

/// Blood tests, scans and other files. The doctor attaches and removes them.
class _Documents extends StatefulWidget {
  const _Documents({required this.appointment, required this.record, required this.isDoctor, required this.onChanged});

  final Appointment appointment;
  final MedicalRecord? record;
  final bool isDoctor;
  final ValueChanged<MedicalRecord?> onChanged;

  @override
  State<_Documents> createState() => _DocumentsState();
}

class _DocumentsState extends State<_Documents> {
  bool _uploading = false;
  String? _confirmingId;
  bool _deleting = false;
  Object? _error;

  Future<void> _attach() async {
    setState(() => _error = null);
    try {
      final file = await pickFile(field: 'file', extensions: const ['pdf', 'jpg', 'jpeg', 'png'], maxBytes: maxFileBytes);
      if (file == null) return;
      setState(() => _uploading = true);
      await MedicalRecordApi.addDocument(widget.appointment.id, file);
      // The first document creates the record, so the whole record is loaded again.
      widget.onChanged(await MedicalRecordApi.getMedicalRecord(widget.appointment.id));
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _uploading = false);
  }

  Future<void> _remove(MedicalRecordDocument document) async {
    setState(() {
      _deleting = true;
      _error = null;
    });
    try {
      await MedicalRecordApi.deleteDocument(widget.appointment.id, document.id);
      widget.onChanged(widget.record!.withDocuments(widget.record!.documents.where((d) => d.id != document.id).toList()));
      _confirmingId = null;
    } catch (error) {
      _error = error;
    }
    if (mounted) setState(() => _deleting = false);
  }

  @override
  Widget build(BuildContext context) {
    final documents = widget.record?.documents ?? const <MedicalRecordDocument>[];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (documents.isEmpty)
          Hint(widget.isDoctor ? 'No documents attached yet.' : 'The doctor has not attached any documents.',
              padding: EdgeInsets.zero),
        for (final document in documents) ...[
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Icon(document.isPdf ? Icons.picture_as_pdf_outlined : Icons.image_outlined, color: AppColors.primary),
            title: Text(document.fileName, style: const TextStyle(fontWeight: FontWeight.w600)),
            subtitle: Text('${formatFileSize(document.fileSize)}, added ${formatDate(document.createdAt)}'),
            onTap: () => openFile(context,
                load: () => MedicalRecordApi.getDocumentFile(widget.appointment.id, document.id),
                fileName: document.fileName,
                contentType: document.contentType),
            trailing: widget.isDoctor
                ? IconButton(
                    tooltip: 'Remove ${document.fileName}',
                    icon: const Icon(Icons.delete_outline),
                    onPressed: () => setState(() => _confirmingId = document.id),
                  )
                : const Icon(Icons.chevron_right),
          ),
          if (_confirmingId == document.id)
            ConfirmBox(
              question: 'Remove this document from the medical record?',
              confirmLabel: 'Remove',
              busyLabel: 'Removing…',
              busy: _deleting,
              onConfirm: () => _remove(document),
              onCancel: () => setState(() => _confirmingId = null),
            ),
        ],
        ErrorMessage(_error),
        if (widget.isDoctor) ...[
          const SizedBox(height: 8),
          OutlinedButton.icon(
            onPressed: _uploading ? null : _attach,
            icon: const Icon(Icons.attach_file),
            label: Text(_uploading ? 'Attaching…' : 'Attach a document (PDF, JPEG or PNG, at most 10 MB)'),
          ),
        ],
      ],
    );
  }
}
