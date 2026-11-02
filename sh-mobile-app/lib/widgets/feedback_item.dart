import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/feedback_api.dart';
import '../api/token_storage.dart';
import '../models/feedback.dart';
import '../theme.dart';
import '../utils/dates.dart';
import 'avatar.dart';
import 'common.dart';

const maxFeedbackLength = 2000;

/// One feedback. On a doctor's page it shows its author; in your own list (showDoctor) the doctor it is about.
/// Its author can edit or delete it in place.
class FeedbackItem extends StatefulWidget {
  const FeedbackItem({super.key, required this.feedback, this.showDoctor = false, required this.onChanged, required this.onDeleted});

  final DoctorFeedbackItem feedback;
  final bool showDoctor;
  final ValueChanged<DoctorFeedbackItem> onChanged;
  final ValueChanged<String> onDeleted;

  @override
  State<FeedbackItem> createState() => _FeedbackItemState();
}

class _FeedbackItemState extends State<FeedbackItem> {
  TextEditingController? _draft;
  bool _confirming = false;
  bool _busy = false;
  Object? _error;

  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action();
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
    if (mounted) setState(() => _busy = false);
  }

  Future<void> _save() => _run(() async {
        widget.onChanged(await FeedbackApi.updateFeedback(widget.feedback.id, _draft!.text));
        setState(() => _draft = null);
      });

  Future<void> _delete() => _run(() async {
        await FeedbackApi.deleteFeedback(widget.feedback.id);
        widget.onDeleted(widget.feedback.id);
      });

  @override
  void dispose() {
    _draft?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final feedback = widget.feedback;
    final isOwn = feedback.authorId == TokenStorage.instance.userId;
    final draft = _draft;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Avatar(
                userId: widget.showDoctor ? feedback.doctorId : feedback.authorId,
                name: widget.showDoctor ? feedback.doctorName : feedback.authorName,
                size: 36,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (widget.showDoctor)
                      InkWell(
                        onTap: () => context.go('/doctors/${feedback.doctorId}'),
                        child: Text('Dr. ${feedback.doctorName}',
                            style: const TextStyle(color: AppColors.primary, fontWeight: FontWeight.w700)),
                      )
                    else
                      Wrap(
                        spacing: 6,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          Text(feedback.authorName, style: const TextStyle(fontWeight: FontWeight.w700)),
                          if (isOwn) const Tag('You', color: AppColors.accent, background: AppColors.accentSoft),
                        ],
                      ),
                    Text('${formatDate(feedback.createdAt)}${feedback.wasEdited ? ' · edited' : ''}',
                        style: const TextStyle(color: AppColors.muted, fontSize: 13)),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          if (draft == null)
            Text(feedback.text)
          else ...[
            TextField(
              controller: draft,
              autofocus: true,
              maxLines: 5,
              minLines: 3,
              maxLength: maxFeedbackLength,
              decoration: const InputDecoration(labelText: 'Your feedback'),
              onChanged: (_) => setState(() {}),
            ),
            Wrap(
              spacing: 8,
              children: [
                FilledButton(
                  onPressed: _busy || draft.text.trim().isEmpty ? null : _save,
                  child: Text(_busy ? 'Saving…' : 'Save'),
                ),
                OutlinedButton(
                  onPressed: _busy ? null : () => setState(() {
                    _draft = null;
                    _error = null;
                  }),
                  child: const Text('Cancel'),
                ),
              ],
            ),
          ],
          ErrorMessage(_error),
          if (isOwn && draft == null)
            _confirming
                ? ConfirmBox(
                    question: 'Delete this feedback? This cannot be undone.',
                    confirmLabel: 'Delete',
                    busyLabel: 'Deleting…',
                    busy: _busy,
                    onConfirm: _delete,
                    onCancel: () => setState(() => _confirming = false),
                  )
                : Row(
                    children: [
                      TextButton(
                        onPressed: () => setState(() => _draft = TextEditingController(text: feedback.text)),
                        child: const Text('Edit'),
                      ),
                      TextButton(
                        style: TextButton.styleFrom(foregroundColor: AppColors.errorText),
                        onPressed: () => setState(() => _confirming = true),
                        child: const Text('Delete'),
                      ),
                    ],
                  ),
        ],
      ),
    );
  }
}
