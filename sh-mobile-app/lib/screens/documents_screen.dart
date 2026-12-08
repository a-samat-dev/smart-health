import 'package:flutter/material.dart';

import '../api/document_api.dart';
import '../i18n/language.dart';
import '../models/document.dart';
import '../widgets/common.dart';
import '../widgets/document_row.dart';
import '../widgets/document_upload_form.dart';

/// The user's documents, newest first, and a form to upload one; those attached to a visit link to it.
class DocumentsScreen extends StatefulWidget {
  const DocumentsScreen({super.key});

  @override
  State<DocumentsScreen> createState() => _DocumentsScreenState();
}

class _DocumentsScreenState extends State<DocumentsScreen> {
  List<Document>? _documents;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final documents = await DocumentApi.getMyDocuments();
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
    return Scaffold(
      appBar: AppBar(title: Text(t('My documents'))),
      body: PageBody(
        onRefresh: _load,
        children: [
          Hint(t('Test results and other medical documents you uploaded, newest first.'), padding: EdgeInsets.zero),
          SectionCard(
            title: t('Upload a document'),
            child: DocumentUploadForm(
              onUploaded: (document) => setState(() => _documents = [document, ...?_documents]),
            ),
          ),
          SectionCard(
            title: t('Documents'),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                ErrorMessage(_error),
                if (documents == null && _error == null) Hint(t('Loading your documents…'), padding: EdgeInsets.zero),
                if (documents != null && documents.isEmpty)
                  EmptyState(t('You have no documents yet.'),
                      hint: t('Upload one above, or attach one to a visit from its page.')),
                for (final document in documents ?? const <Document>[])
                  DocumentRow(document: document, onOpened: _load),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
