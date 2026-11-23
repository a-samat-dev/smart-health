import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../i18n/language.dart';

/// A required date of birth, picked from a calendar; fails validation while none is picked.
class BirthDateField extends FormField<DateTime> {
  BirthDateField({super.key, super.initialValue, required ValueChanged<DateTime> onChanged})
      : super(
          validator: (value) => value == null ? t('Enter your date of birth') : null,
          builder: (field) {
            Future<void> pick() async {
              final now = DateTime.now();
              final picked = await showDatePicker(
                context: field.context,
                initialDate: field.value ?? DateTime(now.year - 30),
                firstDate: DateTime(1900),
                lastDate: now,
              );
              if (picked != null) {
                field.didChange(picked);
                onChanged(picked);
              }
            }

            return InkWell(
              onTap: pick,
              child: InputDecorator(
                decoration: InputDecoration(
                  labelText: t('Date of birth'),
                  suffixIcon: const Icon(Icons.calendar_today),
                  errorText: field.errorText,
                ),
                isEmpty: field.value == null,
                child: Text(field.value == null ? '' : DateFormat.yMMMMd().format(field.value!)),
              ),
            );
          },
        );
}
