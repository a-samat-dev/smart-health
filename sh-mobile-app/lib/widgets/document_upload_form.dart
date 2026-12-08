import 'package:flutter/material.dart';

import '../api/api_client.dart';
import '../api/document_api.dart';
import '../i18n/language.dart';
import '../models/document.dart';
import '../utils/documents.dart';
import '../utils/files.dart';
import 'common.dart';

/// Uploads one document of one or more pages, which the user can put in order first. With an appointmentId, the
/// document is attached to that visit.
class DocumentUploadForm extends StatefulWidget {
  const DocumentUploadForm({super.key, this.appointmentId, required this.onUploaded});

  final String? appointmentId;
  final ValueChanged<Document> onUploaded;

  @override
  State<DocumentUploadForm> createState() => _DocumentUploadFormState();
}

class _DocumentUploadFormState extends State<DocumentUploadForm> {
  final _title = TextEditingController();
  List<FilePart> _pages = const [];
  bool _picking = false;
  bool _uploading = false;
  Object? _error;

  @override
  void dispose() {
    _title.dispose();
    super.dispose();
  }

  Future<void> _addPages() async {
    setState(() {
      _picking = true;
      _error = null;
    });
    try {
      final added = await pickPages();
      if (mounted) setState(() => _pages = addPages(_pages, added));
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _picking = false);
  }

  Future<void> _upload() async {
    final problem = pagesError(_pages);
    if (problem != null) {
      setState(() => _error = t(problem));
      return;
    }
    setState(() {
      _uploading = true;
      _error = null;
    });
    try {
      final document =
          await DocumentApi.createDocument(_pages, title: _title.text.trim(), appointmentId: widget.appointmentId);
      if (!mounted) return;
      setState(() {
        _pages = const [];
        _title.clear();
      });
      widget.onUploaded(document);
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _uploading = false);
  }

  @override
  Widget build(BuildContext context) {
    final busy = _picking || _uploading;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TextField(
          controller: _title,
          maxLength: 255,
          enabled: !_uploading,
          decoration: InputDecoration(labelText: t('Title (optional)'), hintText: t('Such as Blood test, November')),
        ),
        for (var index = 0; index < _pages.length; index++)
          ListTile(
            contentPadding: EdgeInsets.zero,
            dense: true,
            title: Text(t('Page {number}: {name}', {'number': index + 1, 'name': _pages[index].fileName}),
                overflow: TextOverflow.ellipsis),
            subtitle: Text(formatFileSize(_pages[index].bytes.length)),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconButton(
                  tooltip: t('Move up'),
                  icon: const Icon(Icons.arrow_upward),
                  onPressed: busy || index == 0 ? null : () => setState(() => _pages = movePage(_pages, index, -1)),
                ),
                IconButton(
                  tooltip: t('Move down'),
                  icon: const Icon(Icons.arrow_downward),
                  onPressed: busy || index == _pages.length - 1
                      ? null
                      : () => setState(() => _pages = movePage(_pages, index, 1)),
                ),
                IconButton(
                  tooltip: t('Remove'),
                  icon: const Icon(Icons.close),
                  onPressed: busy ? null : () => setState(() => _pages = [..._pages]..removeAt(index)),
                ),
              ],
            ),
          ),
        ErrorMessage(_error),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            OutlinedButton.icon(
              onPressed: busy || _pages.length >= maxDocumentPages ? null : _addPages,
              icon: const Icon(Icons.attach_file),
              label: Text(_pages.isEmpty ? t('Choose pages') : t('Add pages')),
            ),
            FilledButton(
              onPressed: busy || _pages.isEmpty ? null : _upload,
              child: Text(_uploading ? t('Uploading…') : t('Upload')),
            ),
          ],
        ),
        Hint(t('PDF, JPEG or PNG: up to 20 pages, at most 10 MB each.')),
      ],
    );
  }
}
