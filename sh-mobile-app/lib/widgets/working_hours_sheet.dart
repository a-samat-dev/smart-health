import 'package:flutter/material.dart';

import '../models/clinic.dart';
import '../utils/dates.dart';
import 'common.dart';
import 'search_picker.dart';
import '../i18n/language.dart';

/// Such as "Mon, Tue, Wed, Thu, Fri · 09:00 – 17:00".
String describeHours(ClinicDoctor membership) {
  final workingDays =
      daysOfWeek.where((day) => !membership.daysOff.contains(day)).map((day) => formatDayOfWeek(day, short: true));
  return '${workingDays.join(', ')} · ${membership.workStart} – ${membership.workEnd}';
}

/// Edits a doctor's hours at one clinic, in the clinic's time zone. save gets start, end and days off, and the
/// sheet closes with the result once it succeeds.
Future<T?> showWorkingHoursSheet<T>(BuildContext context, ClinicDoctor membership,
        Future<T> Function(String start, String end, List<String> daysOff) save) =>
    showModalBottomSheet<T>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => _WorkingHoursSheet<T>(membership: membership, save: save),
    );

class _WorkingHoursSheet<T> extends StatefulWidget {
  const _WorkingHoursSheet({super.key, required this.membership, required this.save});

  final ClinicDoctor membership;
  final Future<T> Function(String start, String end, List<String> daysOff) save;

  @override
  State<_WorkingHoursSheet<T>> createState() => _WorkingHoursSheetState<T>();
}

class _WorkingHoursSheetState<T> extends State<_WorkingHoursSheet<T>> {
  late String _start = widget.membership.workStart;
  late String _end = widget.membership.workEnd;
  late Set<String> _daysOff = {...widget.membership.daysOff};
  bool _saving = false;
  Object? _error;

  Future<void> _pick(bool start) async {
    final current = (start ? _start : _end).split(':');
    final picked = await showTimePicker(
        context: context, initialTime: TimeOfDay(hour: int.parse(current[0]), minute: int.parse(current[1])));
    if (picked != null) {
      final value = '${picked.hour.toString().padLeft(2, '0')}:${picked.minute.toString().padLeft(2, '0')}';
      setState(() => start ? _start = value : _end = value);
    }
  }

  Future<void> _save() async {
    if (_daysOff.length == daysOfWeek.length) {
      setState(() => _error = t('Leave at least one working day.'));
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      final result = await widget.save(_start, _end, daysOfWeek.where(_daysOff.contains).toList());
      if (mounted) Navigator.of(context).pop(result);
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _saving = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(t('Hours at {clinic}', {'clinic': widget.membership.clinicName}), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
            Hint(t("In the clinic's time zone, {zone}.", {'zone': widget.membership.timeZone})),
            Row(
              children: [
                Expanded(child: PickerField(label: t('From'), value: _start, onTap: () => _pick(true))),
                const SizedBox(width: 12),
                Expanded(child: PickerField(label: t('To'), value: _end, onTap: () => _pick(false))),
              ],
            ),
            const SizedBox(height: 12),
            Text(t('Days off')),
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final day in daysOfWeek)
                  FilterChip(
                    label: Text(formatDayOfWeek(day)),
                    selected: _daysOff.contains(day),
                    onSelected: (selected) =>
                        setState(() => _daysOff = selected ? {..._daysOff, day} : (_daysOff.toSet()..remove(day))),
                  ),
              ],
            ),
            ErrorMessage(_error),
            const SizedBox(height: 12),
            FilledButton(onPressed: _saving ? null : _save, child: Text(_saving ? t('Saving…') : t('Save hours'))),
            const SizedBox(height: 8),
            OutlinedButton(onPressed: _saving ? null : () => Navigator.of(context).pop(), child: Text(t('Cancel'))),
          ],
        ),
      );
}
