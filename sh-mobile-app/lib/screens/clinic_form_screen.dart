import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../auth/current_user.dart';
import '../models/clinic.dart';
import '../models/doctor.dart';
import '../utils/files.dart';
import '../utils/locations.dart';
import '../utils/time_zones.dart';
import '../widgets/common.dart';
import '../widgets/phone_field.dart';
import '../widgets/search_picker.dart';
import '../i18n/language.dart';

/// Registering a clinic, or editing one you manage (clinicId).
class ClinicFormScreen extends StatefulWidget {
  const ClinicFormScreen({super.key, this.clinicId});

  final String? clinicId;

  @override
  State<ClinicFormScreen> createState() => _ClinicFormScreenState();
}

class _ClinicFormScreenState extends State<ClinicFormScreen> {
  final _form = GlobalKey<FormState>();
  final _name = TextEditingController();
  final _description = TextEditingController();
  final _street = TextEditingController();
  final _houseNumber = TextEditingController();
  final _contactEmail = TextEditingController();
  final _website = TextEditingController();
  final _city = TextEditingController();
  String _country = '';
  String _contactPhone = '';
  String _timeZone = deviceTimeZone;
  List<CountryInfo> _countries = const [];
  List<String> _cities = const [];
  bool _loaded = false;
  bool _tried = false;
  bool _saving = false;
  Object? _error;

  bool get _editing => widget.clinicId != null;

  @override
  void initState() {
    super.initState();
    loadCountries().then((loaded) {
      if (mounted) setState(() => _countries = loaded);
      _loadCities();
    });
    if (_editing) {
      ClinicApi.getClinic(widget.clinicId!).then(_fill).catchError((Object error) {
        if (mounted) setState(() => _error = error);
      });
    } else {
      _loaded = true;
    }
  }

  void _fill(Clinic clinic) {
    if (!mounted) return;
    setState(() {
      _name.text = clinic.name;
      _description.text = clinic.description;
      _street.text = clinic.address.street;
      _houseNumber.text = clinic.address.houseNumber;
      _contactEmail.text = clinic.contactEmail;
      _website.text = clinic.website ?? '';
      _city.text = clinic.address.city;
      _country = clinic.address.country;
      _contactPhone = clinic.contactPhone;
      _timeZone = clinic.timeZone;
      _loaded = true;
    });
    _loadCities();
  }

  @override
  void dispose() {
    for (final controller in [_name, _description, _street, _houseNumber, _contactEmail, _website, _city]) {
      controller.dispose();
    }
    super.dispose();
  }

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

  Future<void> _save() async {
    setState(() => _tried = true);
    if (!_form.currentState!.validate() || _country.isEmpty) {
      setState(() => _error = _country.isEmpty ? FileChoiceError(t('Choose the country of the clinic.')) : null);
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    final profile = ClinicProfile(
      name: _name.text.trim(),
      description: _description.text.trim(),
      address: Address(country: _country, city: _city.text.trim(), street: _street.text.trim(), houseNumber: _houseNumber.text.trim()),
      contactEmail: _contactEmail.text.trim(),
      contactPhone: _contactPhone,
      website: _website.text.trim().isEmpty ? null : _website.text.trim(),
      timeZone: _timeZone,
    );
    try {
      final saved = _editing ? await ClinicApi.updateClinic(widget.clinicId!, profile) : await ClinicApi.createClinic(profile);
      // Registering a clinic makes you a clinic admin.
      await CurrentUser.instance.reload();
      if (!mounted) return;
      if (_editing) {
        context.pop();
      } else {
        context.pushReplacement('/clinics/${saved.id}');
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _saving = false;
        });
      }
    }
  }

  String? _required(String? value) => value!.trim().isEmpty ? t('Required') : null;

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(_editing ? t('Edit clinic') : t('Register a clinic'))),
        body: !_loaded
            ? Padding(
                padding: const EdgeInsets.all(16),
                child: _error == null ? Hint(t('Loading the clinic…')) : ErrorMessage(_error),
              )
            : Form(
                key: _form,
                child: PageBody(
                  children: [
                    if (!_editing)
                      Hint(t('You manage the clinic. An administrator approves it before patients can find it and specialists can join.'), padding: EdgeInsets.zero),
                    TextFormField(
                      controller: _name,
                      decoration: InputDecoration(labelText: t('Name')),
                      maxLength: 200,
                      validator: _required,
                    ),
                    TextFormField(
                      controller: _description,
                      decoration: InputDecoration(
                          labelText: t('Description'), hintText: t('What the clinic offers, its equipment, languages spoken…')),
                      minLines: 3,
                      maxLines: 8,
                      maxLength: 2000,
                      validator: _required,
                    ),
                    PickerField(
                      label: t('Country'),
                      value: _country.isEmpty ? null : _country,
                      onTap: _countries.isEmpty ? null : _chooseCountry,
                      errorText: _tried && _country.isEmpty ? t('Required') : null,
                    ),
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
                    TextFormField(controller: _street, decoration: InputDecoration(labelText: t('Street')), maxLength: 200, validator: _required),
                    TextFormField(
                        controller: _houseNumber, decoration: InputDecoration(labelText: t('House number')), maxLength: 20, validator: _required),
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
                    TextFormField(
                      controller: _website,
                      decoration: InputDecoration(labelText: t('Website (optional)'), hintText: 'https://'),
                      keyboardType: TextInputType.url,
                      maxLength: 300,
                      validator: (value) => value!.trim().isEmpty || RegExp(r'^https?://\S+$').hasMatch(value.trim())
                          ? null
                          : t('Start with http:// or https://'),
                    ),
                    PickerField(label: t("Time zone, for specialists' hours at the clinic"), value: _timeZone, onTap: _chooseTimeZone),
                    ErrorMessage(_error),
                    FilledButton(
                      onPressed: _saving ? null : _save,
                      child: Text(_saving ? t('Saving…') : _editing ? t('Save') : t('Register clinic')),
                    ),
                    OutlinedButton(onPressed: _saving ? null : () => context.pop(), child: Text(t('Cancel'))),
                  ],
                ),
              ),
      );
}
