import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/appointment_api.dart';
import '../api/document_api.dart';
import '../i18n/language.dart';
import '../models/appointment.dart';
import '../models/document.dart';
import '../theme.dart';
import '../utils/appointments.dart';
import '../utils/dates.dart';
import '../utils/files.dart';
import '../widgets/common.dart';
import '../widgets/file_viewer.dart';

/// How often the screen checks whether a running analysis has finished.
const analysisPollInterval = Duration(seconds: 3);

const _flagLabels = {'LOW': 'Low', 'NORMAL': 'Normal', 'HIGH': 'High', 'ABNORMAL': 'Abnormal'};

/// One document: its pages, its AI analysis, which its owner starts, and deleting it.
class DocumentScreen extends StatefulWidget {
  const DocumentScreen({super.key, required this.documentId});

  final String documentId;

  @override
  State<DocumentScreen> createState() => _DocumentScreenState();
}

class _DocumentScreenState extends State<DocumentScreen> {
  Document? _document;
  Appointment? _appointment;
  Object? _error;
  Object? _actionError;
  Timer? _poll;
  bool _requesting = false;
  bool _confirming = false;
  bool _deleting = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _poll?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final document = await DocumentApi.getDocument(widget.documentId);
      if (!mounted) return;
      setState(() {
        _document = document;
        _error = null;
      });
      _schedulePoll();
      final appointmentId = document.appointmentId;
      if (appointmentId != null && _appointment == null) {
        // Only names the visit; the link works without it.
        AppointmentApi.getAppointment(appointmentId)
            .then((visit) => mounted ? setState(() => _appointment = visit) : null)
            .catchError((_) {});
      }
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  /// Checks again while the analysis runs, until it is COMPLETED or FAILED.
  void _schedulePoll() {
    _poll?.cancel();
    if (_document?.isAnalyzing ?? false) {
      _poll = Timer(analysisPollInterval, _refresh);
    }
  }

  Future<void> _refresh() async {
    try {
      final document = await DocumentApi.getDocument(widget.documentId);
      if (mounted) setState(() => _document = document);
    } catch (_) {
      // Tried again on the next check.
    }
    if (mounted) _schedulePoll();
  }

  Future<void> _analyze() async {
    setState(() {
      _requesting = true;
      _actionError = null;
    });
    try {
      final document = await DocumentApi.analyzeDocument(widget.documentId);
      if (mounted) setState(() => _document = document);
      _schedulePoll();
    } catch (error) {
      if (mounted) setState(() => _actionError = error);
    }
    if (mounted) setState(() => _requesting = false);
  }

  Future<void> _delete() async {
    setState(() {
      _deleting = true;
      _actionError = null;
    });
    try {
      await DocumentApi.deleteDocument(widget.documentId);
      if (!mounted) return;
      if (context.canPop()) {
        context.pop();
      } else {
        context.go('/documents');
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _actionError = error;
          _deleting = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final document = _document;
    if (document == null) {
      return Scaffold(
        appBar: AppBar(title: Text(t('Document'))),
        body: Padding(
          padding: const EdgeInsets.all(16),
          child: _error == null ? Hint(t('Loading the document…')) : ErrorMessage(_error),
        ),
      );
    }
    final isOwner = document.ownerId == currentUserId;
    final appointment = _appointment;
    final appointmentId = document.appointmentId;
    final analyzing = document.isAnalyzing;
    return Scaffold(
      appBar: AppBar(title: Text(document.title, overflow: TextOverflow.ellipsis)),
      body: PageBody(
        onRefresh: _load,
        children: [
          SectionCard(
            child: DetailsList([
              (t('Added'), Text(formatDate(document.createdAt))),
              (t('Pages'), Text('${document.pages.length}')),
              (
                t('Visit'),
                appointmentId == null
                    ? EmptyValue(t('Not attached to a visit'))
                    : InkWell(
                        onTap: () => context.push('/visits/$appointmentId'),
                        child: Text(
                          appointment == null
                              ? t('Open the visit')
                              : t('{specialization} visit, {date}', {
                                  'specialization': t(appointment.specializationName),
                                  'date': formatDate(appointment.startTime),
                                }),
                          style: const TextStyle(color: AppColors.primary, decoration: TextDecoration.underline),
                        ),
                      ),
              ),
            ]),
          ),
          SectionCard(
            title: t('AI analysis'),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (analyzing)
                  Hint(t('Analyzing every page… This usually takes under a minute; the result appears here.'),
                      padding: EdgeInsets.zero),
                if (document.analysisStatus == 'FAILED')
                  ErrorMessage(t('The document could not be analyzed. Try again later.')),
                if (document.analysis != null) ...[
                  if (document.analyzedAt != null)
                    Hint(t('Analyzed {date}', {'date': formatDate(document.analyzedAt!)}), padding: EdgeInsets.zero),
                  DocumentAnalysisView(analysis: document.analysis!),
                ],
                if (document.analysis == null && !analyzing && document.analysisStatus != 'FAILED')
                  Hint(
                    isOwner
                        ? t('AI can read the pages and explain what the document says, such as test results and their reference ranges.')
                        : t('This document has not been analyzed.'),
                    padding: EdgeInsets.zero,
                  ),
                if (isOwner) ...[
                  const SizedBox(height: 8),
                  FilledButton.icon(
                    onPressed: analyzing || _requesting ? null : _analyze,
                    icon: const Icon(Icons.auto_awesome),
                    label: Text(analyzing || _requesting
                        ? t('Analyzing…')
                        : document.analysis != null
                            ? t('Analyze again using AI')
                            : t('Analyze using AI')),
                  ),
                ],
              ],
            ),
          ),
          SectionCard(
            title: t('Pages'),
            child: Column(
              children: [
                for (final page in document.pages)
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: Icon(page.isPdf ? Icons.picture_as_pdf_outlined : Icons.image_outlined, color: AppColors.primary),
                    title: Text(t('Page {number}', {'number': page.pageNumber}),
                        style: const TextStyle(fontWeight: FontWeight.w600)),
                    subtitle: Text('${page.fileName} · ${formatFileSize(page.fileSize)}', overflow: TextOverflow.ellipsis),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => openFile(context,
                        load: () => DocumentApi.getPageFile(document.id, page.pageNumber),
                        fileName: page.fileName,
                        contentType: page.contentType),
                  ),
              ],
            ),
          ),
          ErrorMessage(_actionError),
          if (isOwner)
            _confirming
                ? ConfirmBox(
                    question: t('Delete this document and all its pages? This cannot be undone.'),
                    confirmLabel: t('Delete'),
                    busyLabel: t('Deleting…'),
                    busy: _deleting,
                    onConfirm: _delete,
                    onCancel: () => setState(() => _confirming = false),
                  )
                : OutlinedButton.icon(
                    style: OutlinedButton.styleFrom(foregroundColor: AppColors.errorText),
                    onPressed: () => setState(() => _confirming = true),
                    icon: const Icon(Icons.delete_outline),
                    label: Text(t('Delete document')),
                  ),
        ],
      ),
    );
  }
}

/// What the AI read in the document: its kind, date, a summary and the values it lists.
class DocumentAnalysisView extends StatelessWidget {
  const DocumentAnalysisView({super.key, required this.analysis});

  final DocumentAnalysis analysis;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          DetailsList([
            (t('Kind'), Text(analysis.documentType)),
            (t('Title'), Text(analysis.title)),
            (
              t('Issued'),
              analysis.documentDate == null ? EmptyValue(t('Not stated')) : Text(formatDate(analysis.documentDate!))
            ),
          ]),
          const SizedBox(height: 8),
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(color: AppColors.accentSoft, borderRadius: BorderRadius.circular(10)),
            child: SelectableText(analysis.summary),
          ),
          if (analysis.findings.isNotEmpty) ...[
            const SizedBox(height: 8),
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: DataTable(
                columnSpacing: 16,
                horizontalMargin: 0,
                columns: [
                  DataColumn(label: Text(t('Result'))),
                  DataColumn(label: Text(t('Value'))),
                  DataColumn(label: Text(t('Reference range'))),
                  DataColumn(label: Text(t('Flag'))),
                ],
                rows: [
                  for (final finding in analysis.findings)
                    DataRow(cells: [
                      DataCell(ConstrainedBox(constraints: const BoxConstraints(maxWidth: 180), child: Text(finding.name))),
                      DataCell(Text(finding.valueWithUnit ?? '—')),
                      DataCell(Text(finding.referenceRange ?? '—')),
                      DataCell(_Flag(finding)),
                    ]),
                ],
              ),
            ),
          ],
          Hint(t('Generated by AI from the document. It can make mistakes and is not a diagnosis: discuss the results with your specialist.')),
        ],
      );
}

/// Low and high values stand out in red.
class _Flag extends StatelessWidget {
  const _Flag(this.finding);

  final DocumentFinding finding;

  @override
  Widget build(BuildContext context) {
    final label = _flagLabels[finding.flag];
    if (label == null) return const Text('—');
    return finding.isOutOfRange
        ? Tag(t(label), color: AppColors.errorText, background: AppColors.errorBackground)
        : Tag(t(label), color: AppColors.accent, background: AppColors.accentSoft);
  }
}
