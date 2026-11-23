import 'package:flutter/material.dart';

import '../theme.dart';
import 'common.dart';
import '../i18n/language.dart';

/// Whether a doctor or clinic is waiting for an administrator, active, or deactivated.
class StatusBadge extends StatelessWidget {
  const StatusBadge(this.status, {super.key});

  final String status;

  @override
  Widget build(BuildContext context) => switch (status) {
        'PENDING' => Tag(t('Awaiting approval'), color: AppColors.current, background: AppColors.currentSoft),
        'INACTIVE' => Tag(t('Deactivated'), color: AppColors.errorText, background: AppColors.errorBackground),
        _ => Tag(t('Active'), color: AppColors.accent, background: AppColors.accentSoft),
      };
}
