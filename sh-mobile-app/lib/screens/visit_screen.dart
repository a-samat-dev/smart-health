import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../api/document_api.dart';
import '../api/medical_record_api.dart';
import '../models/appointment.dart';
import '../models/document.dart';
import '../models/medical_record.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../utils/files.dart';
import '../widgets/common.dart';
import '../widgets/document_row.dart';
import '../widgets/document_upload_form.dart';
import '../widgets/file_viewer.dart';
import '../widgets/medical_record_analysis.dart';
import '../i18n/language.dart';

const _maxRecommendationLength = 4000;

/// One visit: its details, its medical record and the documents attached to it. The visit's doctor writes the
/// recommendation and attaches documents to the record; the patient reads them.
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
        appBar: AppBar(title: Text(t('Visit'))),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _error == null ? Hint(t('Loading the visit…')) : ErrorMessage(_error),
        ),
      );
    }
    final userId = currentUserId;
    final isPatient = appointment.isPatient(userId);
    final isDoctor = appointment.doctorId == userId;
    return Scaffold(
      appBar: AppBar(title: Text(t('{specialization} visit', {'specialization': t(appointment.specializationName)}))),
      body: PageBody(
        onRefresh: _load,
        children: [
          SectionCard(
            title: t('With {name}', {'name': appointment.otherParty(userId)}),
            child: DetailsList([
              (t('When'), Text('${formatLongDate(appointment.startTime)}\n${formatTimeRange(appointment.startTime, appointment.endTime)}')),
              (
                t('Specialist'),
                isPatient
                    ? InkWell(
                        onTap: () => context.go('/doctors/${appointment.doctorId}'),
                        child: Text(t('Dr. {name}', {'name': appointment.doctorName}),
                            style: const TextStyle(color: AppColors.primary, decoration: TextDecoration.underline)),
                      )
                    : Text(t('Dr. {name}', {'name': appointment.doctorName}))
              ),
              (t('Patient'), Text(appointment.clientName)),
              (t('Specialization'), Text(appointment.specializationName)),
              (t("Patient's notes"), appointment.notes == null ? EmptyValue(t('None')) : Text(appointment.notes!)),
            ]),
          ),
          if (!appointment.hasStarted)
            Hint(t('The medical record can be filled in once the visit starts.'))
          else ...[
            SectionCard(
              title: t('Recommendation'),
              child: _Recommendation(
                appointment: appointment,
                record: _record,
                isDoctor: isDoctor,
                onSaved: (record) => setState(() => _record = record),
              ),
            ),
            SectionCard(
              title: t('AI recommendation'),
              child: MedicalRecordAnalysisView(
                appointmentId: appointment.id,
                record: _record,
                isPatient: isPatient,
              ),
            ),
            SectionCard(
              title: t('Documents'),
              child: _Documents(
                appointment: appointment,
                record: _record,
                isDoctor: isDoctor,
                onChanged: (record) => setState(() => _record = record),
              ),
            ),
          ],
          SectionCard(title: t('Attached documents'), child: _AttachedDocuments(appointmentId: appointment.id)),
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
          ? Hint(t('Dr. {name} has not written a recommendation yet.', {'name': widget.appointment.doctorName}), padding: EdgeInsets.zero)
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
            labelText: t('Your recommendation for {name}', {'name': widget.appointment.clientName}),
            hintText: t('Treatment, tests to take, when to come back…'),
            alignLabelWithHint: true,
          ),
          onChanged: (_) => setState(() => _saved = false),
        ),
        ErrorMessage(_error),
        Row(
          children: [
            Expanded(child: Hint(_saved ? t('Saved.') : t('The patient sees it in their medical history.'))),
            FilledButton(
              onPressed: _saving || _text.text == (saved ?? '') ? null : _save,
              child: Text(_saving ? t('Saving…') : t('Save')),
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
          Hint(widget.isDoctor ? t('No documents attached yet.') : t('The specialist has not attached any documents.'),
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
                    tooltip: t('Remove {file}', {'file': document.fileName}),
                    icon: const Icon(Icons.delete_outline),
                    onPressed: () => setState(() => _confirmingId = document.id),
                  )
                : const Icon(Icons.chevron_right),
          ),
          if (_confirmingId == document.id)
            ConfirmBox(
              question: t('Remove this document from the medical record?'),
              confirmLabel: t('Remove'),
              busyLabel: t('Removing…'),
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
            label: Text(_uploading ? t('Attaching…') : t('Attach a document (PDF, JPEG or PNG, at most 10 MB)')),
          ),
        ],
      ],
    );
  }
}

/// Documents the patient, a guardian or the doctor attached to the visit, such as earlier test results. Anyone who
/// sees the visit sees them and can attach more; each person deletes their own on the document's screen.
class _AttachedDocuments extends StatefulWidget {
  const _AttachedDocuments({required this.appointmentId});

  final String appointmentId;

  @override
  State<_AttachedDocuments> createState() => _AttachedDocumentsState();
}

class _AttachedDocumentsState extends State<_AttachedDocuments> {
  List<Document>? _documents;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final documents = await DocumentApi.getAppointmentDocuments(widget.appointmentId);
      if (mounted) {
        setState(() {
          _documents = documents;
          _error = null;
        });
      }
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  @override
  Widget build(BuildContext context) {
    final documents = _documents;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ErrorMessage(_error),
        if (documents == null && _error == null) Hint(t('Loading…'), padding: EdgeInsets.zero),
        if (documents != null && documents.isEmpty)
          Hint(t('No documents attached to this visit yet.'), padding: EdgeInsets.zero),
        for (final document in documents ?? const <Document>[])
          DocumentRow(document: document, showVisit: false, onOpened: _load),
        const Divider(height: 24),
        DocumentUploadForm(
          appointmentId: widget.appointmentId,
          onUploaded: (document) => setState(() => _documents = [document, ...?_documents]),
        ),
      ],
    );
  }
}
