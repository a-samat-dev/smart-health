import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/feedback_api.dart';
import '../models/feedback.dart';
import '../utils/paged_list.dart';
import '../widgets/common.dart';
import '../widgets/feedback_item.dart';
import '../i18n/language.dart';

/// All the ratings and reviews the signed-in user wrote about doctors and clinics, newest first.
class MyFeedbackScreen extends StatefulWidget {
  const MyFeedbackScreen({super.key});

  @override
  State<MyFeedbackScreen> createState() => _MyFeedbackScreenState();
}

class _MyFeedbackScreenState extends State<MyFeedbackScreen> {
  final PagedList<DoctorFeedbackItem> _list = PagedList((page) => FeedbackApi.getMyFeedback(page: page), (item) => item.id);

  @override
  void dispose() {
    _list.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('My reviews'))),
        body: ListenableBuilder(
          listenable: _list,
          builder: (context, _) {
            final items = _list.items;
            return PageBody(
              onRefresh: _list.reload,
              children: [
                if (items != null)
                  Hint(plural(_list.totalItems, '{count} review you left about specialists and clinics', '{count} reviews you left about specialists and clinics'),
                      padding: EdgeInsets.zero),
                ErrorMessage(_list.error),
                if (items == null && _list.error == null) Hint(t('Loading your feedback…')),
                if (items != null && items.isEmpty)
                  EmptyState(
                    t('You have not rated anyone yet.'),
                    hint: t("Open a specialist's or clinic's page after a visit to share how it went."),
                    action: OutlinedButton(onPressed: () => context.go('/doctors'), child: Text(t('Find a specialist'))),
                  ),
                if (items != null && items.isNotEmpty)
                  SectionCard(
                    child: Column(
                      children: [
                        for (final feedback in items)
                          FeedbackItem(
                            key: ValueKey(feedback.id),
                            feedback: feedback,
                            showSubject: true,
                            onChanged: _list.changed,
                            onDeleted: _list.removed,
                          ),
                      ],
                    ),
                  ),
                if (_list.hasMore) LoadMoreButton(loading: _list.loadingMore, onPressed: _list.loadMore),
              ],
            );
          },
        ),
      );
}
