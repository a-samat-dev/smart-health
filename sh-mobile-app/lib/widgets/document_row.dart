import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../i18n/language.dart';
import '../models/document.dart';
import '../theme.dart';
import '../utils/dates.dart';
import 'common.dart';

/// A document in a list: its title, when it was added, its pages, and the visit it is attached to. onOpened runs
/// when the user comes back from the document, which they may have analyzed or deleted.
class DocumentRow extends StatelessWidget {
  const DocumentRow({super.key, required this.document, this.showVisit = true, this.onOpened});

  final Document document;
  final bool showVisit;
  final VoidCallback? onOpened;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.description_outlined, color: AppColors.primary),
            title: Text(document.title, style: const TextStyle(fontWeight: FontWeight.w600)),
            subtitle: Text('${t('Added {date}', {'date': formatDate(document.createdAt)})} · '
                '${plural(document.pages.length, '{count} page', '{count} pages')}'),
            trailing: document.isAnalyzed ? Tag(t('AI analysis')) : const Icon(Icons.chevron_right),
            onTap: () async {
              await context.push('/documents/${document.id}');
              onOpened?.call();
            },
          ),
          if (showVisit && document.appointmentId != null)
            Padding(
              padding: const EdgeInsets.only(left: 56),
              child: TextButton.icon(
                style: TextButton.styleFrom(padding: EdgeInsets.zero, visualDensity: VisualDensity.compact),
                onPressed: () => context.push('/visits/${document.appointmentId}'),
                icon: const Icon(Icons.event_note_outlined, size: 18),
                label: Text(t('Attached to a visit')),
              ),
            ),
        ],
      );
}
