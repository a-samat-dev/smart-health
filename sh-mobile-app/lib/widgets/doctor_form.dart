import 'package:flutter/material.dart';

import '../api/api_client.dart';
import '../api/doctor_api.dart';
import '../models/doctor.dart';
import '../utils/dates.dart';
import '../utils/files.dart';
import '../utils/locations.dart';
import '../utils/time_zones.dart';
import 'common.dart';
import 'phone_field.dart';
import 'search_picker.dart';
import '../i18n/language.dart';

/// The doctor profile form, empty for registering or filled from doctor for editing. onSubmit gets the profile
/// and the chosen license PDF, which may be null when editing.
class DoctorForm extends StatefulWidget {
  const DoctorForm({
    super.key,
    this.doctor,
    required this.submitLabel,
    required this.submittingLabel,
    required this.onSubmit,
    required this.onCancel,
  });

  final Doctor? doctor;
  final String submitLabel;
  final String submittingLabel;
  final Future<void> Function(DoctorProfile profile, FilePart? licenseFile) onSubmit;
  final VoidCallback onCancel;

  @override
  State<DoctorForm> createState() => _DoctorFormState();
}

class _DoctorFormState extends State<DoctorForm> {
  final _form = GlobalKey<FormState>();
  late final Doctor? _doctor = widget.doctor;
  late final _licenseNumber = TextEditingController(text: _doctor?.licenseNumber);
  late final _street = TextEditingController(text: _doctor?.address.street);
  late final _houseNumber = TextEditingController(text: _doctor?.address.houseNumber);
  late final _contactEmail = TextEditingController(text: _doctor?.contactEmail);
  late final _city = TextEditingController(text: _doctor?.address.city);
  late Set<int> _specializationIds = {...?_doctor?.specializations.map((s) => s.id)};
  late String _country = _doctor?.address.country ?? '';
  late String _contactPhone = _doctor?.contactPhone ?? '';
  late String _workStart = _doctor?.workStart ?? '09:00';
  late String _workEnd = _doctor?.workEnd ?? '17:00';
  late Set<String> _daysOff = {...(_doctor?.daysOff ?? const ['SATURDAY', 'SUNDAY'])};
  late String _timeZone = _doctor?.timeZone ?? deviceTimeZone;
  FilePart? _licenseFile;
  List<Specialization> _specializations = const [];
  List<CountryInfo> _countries = const [];
  List<String> _cities = const [];
  Object? _error;
  bool _submitting = false;
  bool _tried = false;

  @override
  void initState() {
    super.initState();
    DoctorApi.getSpecializations().then((loaded) {
      if (mounted) setState(() => _specializations = loaded);
    }).catchError((Object error) {
      if (mounted) setState(() => _error = error);
    });
    loadCountries().then((loaded) {
      if (mounted) setState(() => _countries = loaded);
      _loadCities();
    });
  }

  @override
  void dispose() {
    for (final controller in [_licenseNumber, _street, _houseNumber, _contactEmail, _city]) {
      controller.dispose();
    }
    super.dispose();
  }

  /// The code of the chosen country, such as KZ, which also starts the phone number's country code there.
  String? get _countryCode => _countries.where((c) => c.name == _country).firstOrNull?.isoCode;

  Future<void> _loadCities() async {
    final code = _countryCode;
    final cities = code == null ? const <String>[] : await loadCities(code);
    if (mounted) setState(() => _cities = cities);
  }

  Future<void> _chooseCountry() async {
    final chosen = await showSearchPicker<CountryInfo>(context,
        title: t('Country'), options: _countries, label: (c) => '${c.flag} ${c.name}');
    if (chosen != null && chosen.name != _country) {
      setState(() {
        _country = chosen.name;
        _city.clear();
      });
      await _loadCities();
    }
  }

  Future<void> _chooseTimeZone() async {
    final chosen = await showSearchPicker<String>(context, title: t('Time zone'), options: allTimeZones(), label: (z) => z);
    if (chosen != null) setState(() => _timeZone = chosen);
  }

  Future<void> _chooseTime(bool start) async {
    final current = (start ? _workStart : _workEnd).split(':');
    final picked = await showTimePicker(
      context: context,
      initialTime: TimeOfDay(hour: int.parse(current[0]), minute: int.parse(current[1])),
    );
    if (picked != null) {
      final value = '${picked.hour.toString().padLeft(2, '0')}:${picked.minute.toString().padLeft(2, '0')}';
      setState(() => start ? _workStart = value : _workEnd = value);
    }
  }

  Future<void> _chooseLicense() async {
    try {
      final file = await pickFile(field: 'licenseFile', extensions: const ['pdf'], maxBytes: maxFileBytes);
      if (file != null) setState(() => _licenseFile = file);
    } catch (error) {
      setState(() => _error = error);
    }
  }

  Future<void> _submit() async {
    setState(() => _tried = true);
    final fieldsValid = _form.currentState!.validate();
    // These choices are chips and pickers, so they are checked here.
    String? problem;
    if (_doctor == null && _licenseFile == null) {
      problem = t('Choose your license file.');
    } else if (_specializationIds.isEmpty) {
      problem = t('Choose at least one specialization.');
    } else if (_country.isEmpty) {
      problem = t('Choose the country of your practice.');
    } else if (_daysOff.length == daysOfWeek.length) {
      problem = t('Leave at least one working day.');
    } else if (_workEnd.compareTo(_workStart) <= 0) {
      problem = t('Working hours must end after they start.');
    }
    if (!fieldsValid || problem != null) {
      setState(() => _error = problem == null ? null : FileChoiceError(problem));
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await widget.onSubmit(
        DoctorProfile(
          licenseNumber: _licenseNumber.text.trim(),
          specializationIds: _specializationIds.toList(),
          address: Address(
            country: _country,
            city: _city.text.trim(),
            street: _street.text.trim(),
            houseNumber: _houseNumber.text.trim(),
          ),
          contactEmail: _contactEmail.text.trim(),
          contactPhone: _contactPhone,
          workStart: _workStart,
          workEnd: _workEnd,
          daysOff: daysOfWeek.where(_daysOff.contains).toList(),
          timeZone: _timeZone,
        ),
        _licenseFile,
      );
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _submitting = false;
        });
      }
    }
  }

  String? _required(String? value) => value!.trim().isEmpty ? t('Required') : null;

  Widget _section(String title, List<Widget> children) => SectionCard(
        title: title,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [for (var i = 0; i < children.length; i++) ...[if (i > 0) const SizedBox(height: 12), children[i]]],
        ),
      );

  @override
  Widget build(BuildContext context) => Form(
        key: _form,
        child: PageBody(
          children: [
            _section(t('License'), [
              TextFormField(
                controller: _licenseNumber,
                decoration: InputDecoration(labelText: t('License number')),
                maxLength: 50,
                validator: _required,
              ),
              OutlinedButton.icon(
                onPressed: _chooseLicense,
                icon: const Icon(Icons.picture_as_pdf_outlined),
                label: Text(_licenseFile?.fileName ??
                    (_doctor == null ? t('Choose the license file (PDF, at most 10 MB)') : t('Replace the license file (optional)'))),
              ),
            ]),
            _section(t('Specializations'), [
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final specialization in _specializations)
                    FilterChip(
                      label: Text(t(specialization.name)),
                      selected: _specializationIds.contains(specialization.id),
                      onSelected: (selected) => setState(() => _specializationIds = selected
                          ? {..._specializationIds, specialization.id}
                          : (_specializationIds.toSet()..remove(specialization.id))),
                    ),
                ],
              ),
            ]),
            _section(t('Practice address'), [
              PickerField(
                label: t('Country'),
                value: _country.isEmpty ? null : '${_countryCode == null ? '' : '${flagOf(_countryCode!)} '}$_country',
                onTap: _countries.isEmpty ? null : _chooseCountry,
                errorText: _tried && _country.isEmpty ? t('Required') : null,
              ),
              // Suggests the cities the list knows; any other town can still be typed in full.
              Autocomplete<String>(
                initialValue: _city.value,
                optionsBuilder: (value) => value.text.isEmpty
                    ? const Iterable<String>.empty()
                    : _cities.where((city) => city.toLowerCase().startsWith(value.text.toLowerCase())).take(20),
                onSelected: (city) => _city.text = city,
                fieldViewBuilder: (context, controller, focusNode, onSubmitted) => TextFormField(
                  controller: controller,
                  focusNode: focusNode,
                  enabled: _country.isNotEmpty,
                  decoration: InputDecoration(
                    labelText: t('City'),
                    hintText: _country.isEmpty ? t('Choose a country first') : t('Start typing to search'),
                  ),
                  maxLength: 100,
                  onChanged: (value) => _city.text = value,
                  validator: _required,
                ),
              ),
              TextFormField(
                controller: _street,
                decoration: InputDecoration(labelText: t('Street')),
                maxLength: 200,
                autofillHints: const [AutofillHints.streetAddressLine1],
                validator: _required,
              ),
              TextFormField(
                controller: _houseNumber,
                decoration: InputDecoration(labelText: t('House number')),
                maxLength: 20,
                validator: _required,
              ),
              TextFormField(
                controller: _contactEmail,
                decoration: InputDecoration(labelText: t('Contact email')),
                keyboardType: TextInputType.emailAddress,
                maxLength: 255,
                validator: _required,
              ),
              PhoneField(
                label: t('Contact phone'),
                required: true,
                initialValue: _contactPhone,
                defaultCountry: _countryCode,
                onChanged: (value) => _contactPhone = value,
              ),
            ]),
            _section(t('Working hours'), [
              Row(
                children: [
                  Expanded(child: PickerField(label: t('From'), value: _workStart, onTap: () => _chooseTime(true))),
                  const SizedBox(width: 12),
                  Expanded(child: PickerField(label: t('To'), value: _workEnd, onTap: () => _chooseTime(false))),
                ],
              ),
              PickerField(label: t('Time zone'), value: _timeZone, onTap: _chooseTimeZone),
              Text(t('Days off')),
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
            ]),
            ErrorMessage(_error),
            FilledButton(
              onPressed: _submitting ? null : _submit,
              child: Text(_submitting ? widget.submittingLabel : widget.submitLabel),
            ),
            OutlinedButton(onPressed: _submitting ? null : widget.onCancel, child: Text(t('Cancel'))),
          ],
        ),
      );
}
