import 'package:flutter/material.dart';
import 'package:phone_numbers_parser/phone_numbers_parser.dart';

import '../utils/locations.dart';
import 'search_picker.dart';
import '../i18n/language.dart';

IsoCode? _isoCode(String code) {
  try {
    return IsoCode.values.byName(code.toUpperCase());
  } on ArgumentError {
    return null;
  }
}

/// The number typed after the country code, if it has a valid length for the country, the check the web app
/// makes too. A trunk prefix typed out of habit, such as the 8 in "8 701 589 6111", is dropped.
PhoneNumber? _parse(String typed, IsoCode country) {
  final digits = typed.replaceAll(RegExp(r'\D'), '');
  if (digits.isEmpty) {
    return null;
  }
  try {
    final phone = PhoneNumber.parse(digits, destinationCountry: country);
    return phone.isValidLength() ? phone : null;
  } on Exception {
    return null;
  }
}

/// A phone number as a country code, chosen from the list, plus the rest of the number after it. Gives
/// onChanged the number in international format, such as "+7 701 589 6111", or '' when it is empty, and fails
/// validation while the number is not a valid one for the country.
class PhoneField extends StatefulWidget {
  const PhoneField({
    super.key,
    required this.label,
    required this.initialValue,
    required this.onChanged,
    this.required = false,
    this.defaultCountry,
  });

  final String label;
  final String initialValue;
  final ValueChanged<String> onChanged;
  final bool required;

  /// Such as the practice's country; followed until the user picks a code or types a number.
  final String? defaultCountry;

  @override
  State<PhoneField> createState() => _PhoneFieldState();
}

class _PhoneFieldState extends State<PhoneField> {
  late IsoCode _country;
  late final TextEditingController _number;
  bool _countryChosen = false;

  @override
  void initState() {
    super.initState();
    PhoneNumber? initial;
    try {
      initial = widget.initialValue.isEmpty ? null : PhoneNumber.parse(widget.initialValue);
    } on Exception {
      initial = null;
    }
    _countryChosen = initial != null;
    _country = initial?.isoCode ??
        _isoCode(widget.defaultCountry ?? '') ??
        _isoCode(deviceCountry() ?? '') ??
        IsoCode.KZ;
    _number = TextEditingController(text: initial?.formatNsn(format: NsnFormat.international) ?? '');
  }

  @override
  void didUpdateWidget(PhoneField oldWidget) {
    super.didUpdateWidget(oldWidget);
    final followed = _isoCode(widget.defaultCountry ?? '');
    if (followed != null && !_countryChosen && _number.text.isEmpty) {
      setState(() => _country = followed);
    }
  }

  @override
  void dispose() {
    _number.dispose();
    super.dispose();
  }

  String get _code => PhoneNumber(isoCode: _country, nsn: '').countryCode;

  // Saves "+7 701 589 6111"; a number that is not valid yet is kept as typed, and the form will not submit.
  void _emit() {
    final typed = _number.text.trim();
    final phone = _parse(typed, _country);
    if (typed.isEmpty) {
      widget.onChanged('');
    } else if (phone != null) {
      widget.onChanged('+${phone.countryCode} ${phone.formatNsn(format: NsnFormat.international)}');
    } else {
      widget.onChanged('+$_code $typed');
    }
  }

  Future<void> _chooseCountry() async {
    final countries = (await loadCountries()).where((country) => _isoCode(country.isoCode) != null).toList();
    if (!mounted) {
      return;
    }
    final chosen = await showSearchPicker<CountryInfo>(context,
        title: t('Country code'), options: countries, label: (c) => '${c.flag} ${c.name} +${c.phoneCode}');
    if (chosen != null) {
      setState(() {
        _country = _isoCode(chosen.isoCode)!;
        _countryChosen = true;
      });
      _emit();
    }
  }

  @override
  Widget build(BuildContext context) => Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 112,
            child: PickerField(label: t('Code'), value: '${flagOf(_country.name)} +$_code', onTap: _chooseCountry),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: TextFormField(
              controller: _number,
              decoration: InputDecoration(labelText: widget.label),
              keyboardType: TextInputType.phone,
              autofillHints: const [AutofillHints.telephoneNumberNational],
              onChanged: (_) => _emit(),
              onEditingComplete: () {
                // Once the number is complete, it is shown the way it is written, such as "701 589 6111".
                final phone = _parse(_number.text, _country);
                if (phone != null) {
                  _number.text = phone.formatNsn(format: NsnFormat.international);
                }
                FocusScope.of(context).nextFocus();
              },
              validator: (value) {
                if (value!.trim().isEmpty) {
                  return widget.required ? t('Enter a phone number') : null;
                }
                return _parse(value, _country) == null ? t('Not a valid number for this country code') : null;
              },
            ),
          ),
        ],
      );
}
