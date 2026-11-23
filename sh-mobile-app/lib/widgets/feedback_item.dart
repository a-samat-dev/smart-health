import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/feedback_api.dart';
import '../api/token_storage.dart';
import '../models/feedback.dart';
import '../theme.dart';
import '../utils/dates.dart';
import 'avatar.dart';
import 'common.dart';
import 'stars.dart';
import '../i18n/language.dart';

const maxFeedbackLength = 2000;

/// One rating and review. On a doctor's or clinic's page it shows its author; in your own list (showSubject) the
/// doctor or clinic it is about. Its author can edit or delete it in place.
class FeedbackItem extends StatefulWidget {
  const FeedbackItem(
      {super.key,
      required this.feedback,
      this.showSubject = false,
      this.canModerate = false,
      required this.onChanged,
      required this.onDeleted});

  final DoctorFeedbackItem feedback;
  final bool showSubject;

  /// Lets an administrator delete it, whoever wrote it; only its author edits it.
  final bool canModerate;
  final ValueChanged<DoctorFeedbackItem> onChanged;
  final ValueChanged<String> onDeleted;

  @override
  State<FeedbackItem> createState() => _FeedbackItemState();
}

class _FeedbackItemState extends State<FeedbackItem> {
  TextEditingController? _draft;
  int? _draftStars;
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
        widget.onChanged(await FeedbackApi.updateFeedback(widget.feedback.id, _draftStars!, _draft!.text));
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
    final subject = feedback.isAboutClinic ? feedback.clinicName! : t('Dr. {name}', {'name': feedback.doctorName});
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              if (widget.showSubject && feedback.isAboutClinic)
                CircleAvatar(
                  radius: 18,
                  backgroundColor: AppColors.accentSoft,
                  child: Text(feedback.clinicName![0], style: const TextStyle(color: AppColors.accent)),
                )
              else
                Avatar(
                  userId: widget.showSubject ? feedback.doctorId! : feedback.authorId,
                  name: widget.showSubject ? feedback.doctorName! : feedback.authorName,
                  size: 36,
                ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (widget.showSubject)
                      InkWell(
                        onTap: () => context.push(
                            feedback.isAboutClinic ? '/clinics/${feedback.clinicId}' : '/doctors/${feedback.doctorId}'),
                        child: Text(subject,
                            style: TextStyle(color: Theme.of(context).colorScheme.primary, fontWeight: FontWeight.w700)),
                      )
                    else
                      Wrap(
                        spacing: 6,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          Text(feedback.authorName, style: const TextStyle(fontWeight: FontWeight.w700)),
                          if (isOwn) Tag(t('You'), color: AppColors.accent, background: AppColors.accentSoft),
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
          if (draft == null) ...[
            if (feedback.rating != null) Stars(value: feedback.rating!.toDouble(), size: 16),
            if (feedback.text != null) Padding(padding: const EdgeInsets.only(top: 4), child: Text(feedback.text!)),
          ] else ...[
            StarInput(value: _draftStars, onChanged: (stars) => setState(() => _draftStars = stars)),
            TextField(
              controller: draft,
              autofocus: true,
              maxLines: 5,
              minLines: 3,
              maxLength: maxFeedbackLength,
              decoration: InputDecoration(labelText: t('Your review (optional)')),
            ),
            Wrap(
              spacing: 8,
              children: [
                FilledButton(
                  onPressed: _busy || _draftStars == null ? null : _save,
                  child: Text(_busy ? t('Saving…') : t('Save')),
                ),
                OutlinedButton(
                  onPressed: _busy ? null : () => setState(() {
                    _draft = null;
                    _error = null;
                  }),
                  child: Text(t('Cancel')),
                ),
              ],
            ),
          ],
          ErrorMessage(_error),
          if ((isOwn || widget.canModerate) && draft == null)
            _confirming
                ? ConfirmBox(
                    question: t('Delete this review? This cannot be undone.'),
                    confirmLabel: t('Delete'),
                    busyLabel: t('Deleting…'),
                    busy: _busy,
                    onConfirm: _delete,
                    onCancel: () => setState(() => _confirming = false),
                  )
                : Row(
                    children: [
                      if (isOwn)
                        TextButton(
                          onPressed: () => setState(() {
                            _draft = TextEditingController(text: feedback.text);
                            _draftStars = feedback.rating;
                          }),
                          child: Text(t('Edit')),
                        ),
                      TextButton(
                        style: TextButton.styleFrom(foregroundColor: AppColors.errorText),
                        onPressed: () => setState(() => _confirming = true),
                        child: Text(t('Delete')),
                      ),
                    ],
                  ),
        ],
      ),
    );
  }
}
