import 'package:flutter/material.dart';

import '../api/feedback_api.dart';
import '../models/feedback.dart';
import '../utils/paged_list.dart';
import 'common.dart';
import 'feedback_item.dart';
import 'stars.dart';
import '../i18n/language.dart';

/// Everyone's ratings and reviews of a doctor (doctorId) or a clinic (clinicId), newest first, with the average, and
/// a form to add yours unless canReview is false, such as on your own page.
class Reviews extends StatefulWidget {
  const Reviews(
      {super.key, this.doctorId, this.clinicId, required this.name, required this.canReview, this.canModerate = false});

  final String? doctorId;
  final String? clinicId;
  final String name;
  final bool canReview;

  /// For administrators, who can delete anyone's review.
  final bool canModerate;

  @override
  State<Reviews> createState() => _ReviewsState();
}

class _ReviewsState extends State<Reviews> {
  late final PagedList<DoctorFeedbackItem> _list = PagedList(
      (page) => widget.clinicId != null
          ? FeedbackApi.getClinicFeedback(widget.clinicId!, page: page)
          : FeedbackApi.getDoctorFeedback(widget.doctorId!, page: page),
      (item) => item.id);
  late Future<Rating> _rating = _loadRating();
  final _text = TextEditingController();
  int? _stars;
  bool _posting = false;
  Object? _postError;

  Future<Rating> _loadRating() =>
      widget.clinicId != null ? FeedbackApi.getClinicRating(widget.clinicId!) : FeedbackApi.getDoctorRating(widget.doctorId!);

  void _refreshRating() => setState(() => _rating = _loadRating());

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
      _list.added(await FeedbackApi.createFeedback(
          doctorId: widget.doctorId, clinicId: widget.clinicId, rating: _stars!, text: _text.text));
      _text.clear();
      _stars = null;
      _refreshRating();
    } catch (error) {
      _postError = error;
    }
    if (mounted) setState(() => _posting = false);
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: _list,
        builder: (context, _) => SectionCard(
          title: '${t('Ratings and reviews')}${_list.items == null ? '' : ' (${_list.totalItems})'}',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              FutureBuilder<Rating>(
                future: _rating,
                builder: (context, snapshot) => snapshot.hasData
                    ? Stars(value: snapshot.data!.average, count: snapshot.data!.count, size: 22)
                    : const SizedBox.shrink(),
              ),
              if (widget.canReview) ...[
                const SizedBox(height: 12),
                Text(t('Your rating of {name}', {'name': widget.name})),
                StarInput(value: _stars, onChanged: (stars) => setState(() => _stars = stars)),
                TextField(
                  controller: _text,
                  minLines: 3,
                  maxLines: 6,
                  maxLength: maxFeedbackLength,
                  decoration: InputDecoration(
                    labelText: t('Your review (optional)'),
                    hintText: t('How was your visit? What went well, what could be better?'),
                    alignLabelWithHint: true,
                  ),
                ),
                FilledButton(
                  onPressed: _posting || _stars == null ? null : _post,
                  child: Text(_posting ? t('Posting…') : t('Post review')),
                ),
                ErrorMessage(_postError),
              ],
              ErrorMessage(_list.error),
              if (_list.items == null && _list.error == null) Hint(t('Loading reviews…')),
              if (_list.items?.isEmpty ?? false)
                Hint(widget.canReview ? t('No reviews yet. Be the first to rate.') : t('No reviews yet.')),
              for (final feedback in _list.items ?? const <DoctorFeedbackItem>[])
                FeedbackItem(
                  key: ValueKey(feedback.id),
                  feedback: feedback,
                  canModerate: widget.canModerate,
                  onChanged: (changed) {
                    _list.changed(changed);
                    _refreshRating();
                  },
                  onDeleted: (id) {
                    _list.removed(id);
                    _refreshRating();
                  },
                ),
              if (_list.hasMore) LoadMoreButton(loading: _list.loadingMore, onPressed: _list.loadMore),
            ],
          ),
        ),
      );
}
