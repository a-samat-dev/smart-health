import 'package:flutter/material.dart';

import '../api/api_error.dart';
import '../theme.dart';
import '../i18n/language.dart';

/// An error from the API, with its details, in a red box. Shows nothing when error is null.
class ErrorMessage extends StatelessWidget {
  const ErrorMessage(this.error, {super.key});

  final Object? error;

  @override
  Widget build(BuildContext context) {
    final error = this.error;
    if (error == null) {
      return const SizedBox.shrink();
    }
    final details = error is ApiError ? error.details : const <String>[];
    return Container(
      width: double.infinity,
      margin: const EdgeInsets.symmetric(vertical: 8),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(color: AppColors.errorBackground, borderRadius: BorderRadius.circular(10)),
      child: Semantics(
        liveRegion: true,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('$error', style: const TextStyle(color: AppColors.errorText, fontWeight: FontWeight.w600)),
            for (final detail in details) Text('• $detail', style: const TextStyle(color: AppColors.errorText)),
          ],
        ),
      ),
    );
  }
}

/// Grey secondary text.
class Hint extends StatelessWidget {
  const Hint(this.text, {super.key, this.padding = const EdgeInsets.symmetric(vertical: 8)});

  final String text;
  final EdgeInsets padding;

  @override
  Widget build(BuildContext context) =>
      Padding(padding: padding, child: Text(text, style: const TextStyle(color: AppColors.muted)));
}

/// A white card with an optional title and a button beside it.
class SectionCard extends StatelessWidget {
  const SectionCard({super.key, this.title, this.subtitle, this.action, required this.child});

  final String? title;
  final String? subtitle;
  final Widget? action;
  final Widget child;

  @override
  Widget build(BuildContext context) => Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (title != null)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(title!, style: Theme.of(context).textTheme.titleMedium!.copyWith(fontWeight: FontWeight.w700)),
                            if (subtitle != null) Text(subtitle!, style: const TextStyle(color: AppColors.muted)),
                          ],
                        ),
                      ),
                      ?action,
                    ],
                  ),
                ),
              child,
            ],
          ),
        ),
      );
}

/// Label and value pairs, one under the other.
class DetailsList extends StatelessWidget {
  const DetailsList(this.rows, {super.key});

  final List<(String, Widget)> rows;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final (label, value) in rows)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  SizedBox(width: 120, child: Text(label, style: const TextStyle(color: AppColors.muted))),
                  Expanded(child: value),
                ],
              ),
            ),
        ],
      );
}

/// "None" or "Not set" in grey, for a value that is empty.
class EmptyValue extends StatelessWidget {
  const EmptyValue(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) =>
      Text(text, style: const TextStyle(color: AppColors.muted, fontStyle: FontStyle.italic));
}

/// A small rounded label, such as a specialization.
class Tag extends StatelessWidget {
  const Tag(this.text, {super.key, this.color = AppColors.primary, this.background = AppColors.primarySoft});

  final String text;
  final Color color;
  final Color background;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
        decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(999)),
        child: Text(text, style: TextStyle(color: color, fontWeight: FontWeight.w600, fontSize: 13)),
      );
}

/// A message in the middle of an empty list.
class EmptyState extends StatelessWidget {
  const EmptyState(this.text, {super.key, this.hint, this.action});

  final String text;
  final String? hint;
  final Widget? action;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 32, horizontal: 16),
        child: Column(
          children: [
            Text(text, textAlign: TextAlign.center, style: const TextStyle(fontWeight: FontWeight.w600)),
            if (hint != null) Hint(hint!),
            ?action,
          ],
        ),
      );
}

/// A question with a red button that does it and a button that keeps things as they are.
class ConfirmBox extends StatelessWidget {
  const ConfirmBox({
    super.key,
    required this.question,
    required this.confirmLabel,
    required this.busyLabel,
    required this.busy,
    required this.onConfirm,
    required this.onCancel,
    this.cancelLabel = 'Keep it',
  });

  final String question;
  final String confirmLabel;
  final String busyLabel;
  final String cancelLabel;
  final bool busy;
  final VoidCallback onConfirm;
  final VoidCallback onCancel;

  @override
  Widget build(BuildContext context) => Container(
        margin: const EdgeInsets.only(top: 8),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(color: AppColors.errorBackground, borderRadius: BorderRadius.circular(10)),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(question),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: AppColors.errorText),
                  onPressed: busy ? null : onConfirm,
                  child: Text(busy ? busyLabel : confirmLabel),
                ),
                OutlinedButton(onPressed: busy ? null : onCancel, child: Text(t(cancelLabel))),
              ],
            ),
          ],
        ),
      );
}

/// "Load more" under a list, or a spinner while the next page loads.
class LoadMoreButton extends StatelessWidget {
  const LoadMoreButton({super.key, required this.loading, required this.onPressed});

  final bool loading;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 12),
        child: OutlinedButton(onPressed: loading ? null : onPressed, child: Text(loading ? t('Loading…') : t('Load more'))),
      );
}

/// Lays a form or a page's sections out one under the other with even gaps, and caps the width on tablets.
class PageBody extends StatelessWidget {
  const PageBody({super.key, required this.children, this.onRefresh});

  final List<Widget> children;
  final Future<void> Function()? onRefresh;

  @override
  Widget build(BuildContext context) {
    final list = ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 720),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (var i = 0; i < children.length; i++) ...[if (i > 0) const SizedBox(height: 16), children[i]],
              ],
            ),
          ),
        ),
      ],
    );
    return onRefresh == null ? list : RefreshIndicator(onRefresh: onRefresh!, child: list);
  }
}

/// For guests, who have no menu yet: an app bar button that shows the app in English or Russian.
class LanguageButton extends StatelessWidget {
  const LanguageButton({super.key});

  @override
  Widget build(BuildContext context) => PopupMenuButton<String>(
        icon: const Icon(Icons.language),
        tooltip: t('Language'),
        initialValue: LanguageController.instance.code,
        onSelected: LanguageController.instance.set,
        itemBuilder: (context) => [
          for (final MapEntry(:key, :value) in languages.entries) PopupMenuItem(value: key, child: Text(value)),
        ],
      );
}
