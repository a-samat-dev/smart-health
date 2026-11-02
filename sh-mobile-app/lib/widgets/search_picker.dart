import 'package:flutter/material.dart';

/// A full-height sheet listing the options with a search box on top, for long lists such as countries or
/// time zones. Returns the chosen option, or null when closed.
Future<T?> showSearchPicker<T>(
  BuildContext context, {
  required String title,
  required List<T> options,
  required String Function(T option) label,
}) =>
    showModalBottomSheet<T>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (context) => _SearchPicker<T>(title: title, options: options, label: label),
    );

class _SearchPicker<T> extends StatefulWidget {
  const _SearchPicker({super.key, required this.title, required this.options, required this.label});

  final String title;
  final List<T> options;
  final String Function(T option) label;

  @override
  State<_SearchPicker<T>> createState() => _SearchPickerState<T>();
}

class _SearchPickerState<T> extends State<_SearchPicker<T>> {
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final query = _query.toLowerCase();
    final matches = widget.options.where((option) => widget.label(option).toLowerCase().contains(query)).toList();
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
            child: TextField(
              autofocus: true,
              decoration: InputDecoration(labelText: widget.title, prefixIcon: const Icon(Icons.search)),
              onChanged: (value) => setState(() => _query = value),
            ),
          ),
          Expanded(
            child: ListView.builder(
              itemCount: matches.length,
              itemBuilder: (context, index) => ListTile(
                title: Text(widget.label(matches[index])),
                onTap: () => Navigator.of(context).pop(matches[index]),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// Looks like a text field; tapping it opens a picker.
class PickerField extends StatelessWidget {
  const PickerField({super.key, required this.label, required this.value, required this.onTap, this.errorText, this.hint});

  final String label;
  final String? value;
  final VoidCallback? onTap;
  final String? errorText;
  final String? hint;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(10),
        child: InputDecorator(
          decoration: InputDecoration(
            labelText: label,
            hintText: hint,
            errorText: errorText,
            enabled: onTap != null,
            suffixIcon: const Icon(Icons.arrow_drop_down),
          ),
          isEmpty: value == null || value!.isEmpty,
          child: Text(value ?? ''),
        ),
      );
}
