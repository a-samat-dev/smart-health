import 'package:flutter/material.dart';

import '../theme.dart';
import '../i18n/language.dart';

const _starColor = Color(0xFFF5A623);

/// Read-only stars for a rating from 0 to 5, such as an average of 4.3, with the number and how many rated.
class Stars extends StatelessWidget {
  const Stars({super.key, required this.value, this.count, this.size = 18});

  final double? value;
  final int? count;
  final double size;

  @override
  Widget build(BuildContext context) {
    final value = this.value;
    if (value == null) {
      return Text(t('No ratings yet'), style: TextStyle(color: AppColors.muted));
    }
    return Semantics(
      label: count == null
          ? t('Rated {value} out of 5', {'value': value.toStringAsFixed(1)})
          : t('Rated {value} out of 5 by {count}', {'value': value.toStringAsFixed(1), 'count': count}),
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          for (var star = 1; star <= 5; star++)
            Icon(
              value >= star ? Icons.star_rounded : value >= star - 0.5 ? Icons.star_half_rounded : Icons.star_outline_rounded,
              size: size,
              color: _starColor,
            ),
          const SizedBox(width: 6),
          Text(value.toStringAsFixed(1), style: const TextStyle(fontWeight: FontWeight.w700)),
          if (count != null) Text(' ($count)', style: const TextStyle(color: AppColors.muted)),
        ],
      ),
    );
  }
}

/// Choosing 0 to 5 stars: tapping a star picks it, and "0" clears them.
class StarInput extends StatelessWidget {
  const StarInput({super.key, required this.value, required this.onChanged});

  final int? value;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) => Row(
        children: [
          OutlinedButton(
            style: OutlinedButton.styleFrom(
              minimumSize: const Size(40, 40),
              padding: EdgeInsets.zero,
              side: BorderSide(color: value == 0 ? Theme.of(context).colorScheme.primary : AppColors.border),
            ),
            onPressed: () => onChanged(0),
            child: const Text('0'),
          ),
          for (var star = 1; star <= 5; star++)
            IconButton(
              tooltip: plural(star, '{count} star', '{count} stars'),
              icon: Icon((value ?? 0) >= star ? Icons.star_rounded : Icons.star_outline_rounded, color: _starColor, size: 32),
              onPressed: () => onChanged(star),
            ),
        ],
      );
}
