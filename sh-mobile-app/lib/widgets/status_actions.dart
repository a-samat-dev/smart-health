import 'package:flutter/material.dart';

import '../theme.dart';
import 'common.dart';
import '../i18n/language.dart';

/// For administrators: the buttons that change a doctor's or clinic's status. A new one is activated or rejected, an
/// active one deactivated, and a deactivated one reactivated. onSetStatus(status) saves the change.
class StatusActions extends StatefulWidget {
  const StatusActions({super.key, required this.status, required this.onSetStatus});

  final String status;
  final Future<void> Function(String status) onSetStatus;

  @override
  State<StatusActions> createState() => _StatusActionsState();
}

class _StatusActionsState extends State<StatusActions> {
  bool _busy = false;
  Object? _error;

  Future<void> _change(String status) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.onSetStatus(status);
    } catch (error) {
      _error = error;
    }
    // A list may drop the doctor or clinic once its status changes.
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    final status = widget.status;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            if (status != 'ACTIVE')
              FilledButton(
                onPressed: _busy ? null : () => _change('ACTIVE'),
                child: Text(status == 'PENDING' ? t('Activate') : t('Reactivate')),
              ),
            if (status != 'INACTIVE')
              OutlinedButton(
                style: OutlinedButton.styleFrom(foregroundColor: AppColors.errorText),
                onPressed: _busy ? null : () => _change('INACTIVE'),
                child: Text(status == 'PENDING' ? t('Reject') : t('Deactivate')),
              ),
          ],
        ),
        ErrorMessage(_error),
      ],
    );
  }
}
