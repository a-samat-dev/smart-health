import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/doctor_api.dart';
import '../api/token_storage.dart';
import '../auth/current_user.dart';
import '../models/doctor.dart';
import '../models/page.dart';
import '../theme.dart';
import '../utils/dates.dart';
import '../widgets/avatar.dart';
import '../widgets/common.dart';
import '../widgets/search_picker.dart';
import '../i18n/language.dart';

// How long typing in the name box pauses before the list is searched again.
const _searchDelay = Duration(milliseconds: 300);

/// Doctors, searched by name and filtered by specialization, country and city, a page at a time.
class DoctorsScreen extends StatefulWidget {
  const DoctorsScreen({super.key});

  @override
  State<DoctorsScreen> createState() => _DoctorsScreenState();
}

class _DoctorsScreenState extends State<DoctorsScreen> {
  final _nameDraft = TextEditingController();
  Timer? _searchTimer;
  String _name = '';
  Specialization? _specialization;
  String? _country;
  String? _city;
  int _page = 0;
  List<Specialization> _specializations = const [];
  List<DoctorLocation> _locations = const [];
  PageOf<Doctor>? _doctors;
  Object? _error;
  int _request = 0;

  bool get _isFiltered => _name.isNotEmpty || _specialization != null || _country != null || _city != null;

  @override
  void initState() {
    super.initState();
    DoctorApi.getSpecializations().then((loaded) {
      if (mounted) setState(() => _specializations = loaded);
    }).catchError((Object error) {
      if (mounted) setState(() => _error = error);
    });
    DoctorApi.getLocations().then((loaded) {
      if (mounted) setState(() => _locations = loaded);
    }).catchError((Object error) {
      if (mounted) setState(() => _error = error);
    });
    _load();
  }

  @override
  void dispose() {
    _searchTimer?.cancel();
    _nameDraft.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    // Only the answer to the latest request is shown, in case filters change faster than the server answers.
    final request = ++_request;
    setState(() {
      _doctors = null;
      _error = null;
    });
    try {
      final loaded = await DoctorApi.getDoctors(
          name: _name, specializationId: _specialization?.id, country: _country, city: _city, page: _page);
      if (mounted && request == _request) setState(() => _doctors = loaded);
    } catch (error) {
      if (mounted && request == _request) setState(() => _error = error);
    }
  }

  /// Applies a change to the filters and goes back to the first page.
  void _filter(VoidCallback change) {
    setState(() {
      change();
      _page = 0;
    });
    _load();
  }

  void _goToPage(int page) {
    setState(() => _page = page);
    _load();
  }

  void _clearFilters() {
    _nameDraft.clear();
    _filter(() {
      _name = '';
      _specialization = null;
      _country = null;
      _city = null;
    });
  }

  Future<void> _chooseSpecialization() async {
    final chosen = await showSearchPicker<Specialization?>(context,
        title: t('Specialization'), options: [null, ..._specializations], label: (s) => s == null ? t('All specializations') : t(s.name));
    if (!mounted) return;
    _filter(() => _specialization = chosen);
  }

  Future<void> _chooseCountry() async {
    final chosen = await showSearchPicker<String?>(context,
        title: t('Country'), options: [null, ..._locations.map((l) => l.country)], label: (c) => c ?? t('All countries'));
    if (!mounted) return;
    _filter(() {
      _country = chosen;
      _city = null;
    });
  }

  Future<void> _chooseCity() async {
    final cities = _locations.where((l) => l.country == _country).firstOrNull?.cities ?? const <String>[];
    final chosen =
        await showSearchPicker<String?>(context, title: t('City'), options: [null, ...cities], label: (c) => c ?? t('All cities'));
    if (!mounted) return;
    _filter(() => _city = chosen);
  }

  @override
  Widget build(BuildContext context) {
    final doctors = _doctors;
    final userId = TokenStorage.instance.userId;
    return Scaffold(
      appBar: AppBar(title: Text(t('Find a specialist'))),
      body: PageBody(
        onRefresh: _load,
        children: [
          TextField(
            controller: _nameDraft,
            decoration: InputDecoration(labelText: t('Name'), hintText: t('Search by first or last name'), prefixIcon: Icon(Icons.search)),
            maxLength: 100,
            onChanged: (value) {
              // Searches once typing pauses, rather than on every key.
              _searchTimer?.cancel();
              _searchTimer = Timer(_searchDelay, () {
                if (value.trim() != _name) _filter(() => _name = value.trim());
              });
            },
          ),
          PickerField(label: t('Specialization'), value: _specialization == null ? t('All specializations') : t(_specialization!.name), onTap: _chooseSpecialization),
          Row(
            children: [
              Expanded(child: PickerField(label: t('Country'), value: _country ?? t('All countries'), onTap: _chooseCountry)),
              const SizedBox(width: 12),
              Expanded(
                child: PickerField(
                  label: t('City'),
                  value: _country == null ? t('Choose a country first') : _city ?? t('All cities'),
                  onTap: _country == null ? null : _chooseCity,
                ),
              ),
            ],
          ),
          if (_isFiltered) TextButton(onPressed: _clearFilters, child: Text(t('Clear filters'))),
          if (doctors != null)
            Hint(_isFiltered
                ? plural(doctors.totalItems, '{count} specialist matches', '{count} specialists match')
                : plural(doctors.totalItems, '{count} specialist', '{count} specialists')),
          ErrorMessage(_error),
          if (doctors == null && _error == null) Hint(t('Loading specialists…')),
          if (doctors != null && doctors.items.isEmpty) EmptyState(t('No specialists match these filters.')),
          for (final doctor in doctors?.items ?? const <Doctor>[]) DoctorCard(doctor: doctor, isYou: doctor.userId == userId, canBook: CurrentUser.instance.isPatient),
          if (doctors != null && doctors.totalPages > 1)
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                OutlinedButton(
                  onPressed: _page == 0 ? null : () => _goToPage(_page - 1),
                  child: Text(t('Previous')),
                ),
                Text(t('Page {page} of {total}', {'page': _page + 1, 'total': doctors.totalPages})),
                OutlinedButton(
                  onPressed: _page + 1 >= doctors.totalPages ? null : () => _goToPage(_page + 1),
                  child: Text(t('Next')),
                ),
              ],
            ),
        ],
      ),
    );
  }
}

/// A doctor in a list. Tapping the card opens the doctor's page; it also offers booking, unless it is you or
/// canBook is false, such as for an administrator.
class DoctorCard extends StatelessWidget {
  const DoctorCard({super.key, required this.doctor, required this.isYou, this.canBook = true});

  final Doctor doctor;
  final bool isYou;
  final bool canBook;

  @override
  Widget build(BuildContext context) {
    final workingDays =
        daysOfWeek.where((day) => !doctor.daysOff.contains(day)).map((day) => formatDayOfWeek(day, short: true));
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => context.push('/doctors/${doctor.userId}'),
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Avatar(userId: doctor.userId, name: doctor.fullName),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(t('Dr. {name}', {'name': doctor.fullName}), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                        Text('${doctor.address.city}, ${doctor.address.country}', style: const TextStyle(color: AppColors.muted)),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              Wrap(spacing: 6, runSpacing: 6, children: [for (final s in doctor.specializations) Tag(t(s.name))]),
              Hint('${workingDays.join(', ')} · ${doctor.workStart} – ${doctor.workEnd}'),
              if (isYou)
                Text(t('This is you'), style: TextStyle(color: AppColors.accent, fontWeight: FontWeight.w600))
              else if (canBook)
                FilledButton(onPressed: () => context.push('/doctors/${doctor.userId}/book'), child: Text(t('Book an appointment'))),
            ],
          ),
        ),
      ),
    );
  }
}
