import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/feedback_api.dart';
import '../models/feedback.dart';
import '../utils/paged_list.dart';
import '../widgets/common.dart';
import '../widgets/feedback_item.dart';

/// All the feedback the signed-in user wrote, newest first, to read again, edit or delete.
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
        appBar: AppBar(title: const Text('My feedback')),
        body: ListenableBuilder(
          listenable: _list,
          builder: (context, _) {
            final items = _list.items;
            return PageBody(
              onRefresh: _list.reload,
              children: [
                if (items != null)
                  Hint('${_list.totalItems} ${_list.totalItems == 1 ? 'feedback' : 'feedbacks'} you left about doctors',
                      padding: EdgeInsets.zero),
                ErrorMessage(_list.error),
                if (items == null && _list.error == null) const Hint('Loading your feedback…'),
                if (items != null && items.isEmpty)
                  EmptyState(
                    'You have not left any feedback yet.',
                    hint: "Open a doctor's page after a visit to share how it went.",
                    action: OutlinedButton(onPressed: () => context.go('/doctors'), child: const Text('Find a doctor')),
                  ),
                if (items != null && items.isNotEmpty)
                  SectionCard(
                    child: Column(
                      children: [
                        for (final feedback in items)
                          FeedbackItem(
                            key: ValueKey(feedback.id),
                            feedback: feedback,
                            showDoctor: true,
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
