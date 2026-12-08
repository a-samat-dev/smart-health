import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../api/feedback_api.dart';
import '../auth/current_user.dart';
import '../models/clinic.dart';
import '../models/feedback.dart';
import '../models/page.dart';
import '../theme.dart';
import '../widgets/common.dart';
import '../widgets/stars.dart';
import '../i18n/language.dart';

const _searchDelay = Duration(milliseconds: 300);

/// Active clinics, searched by name and city, a page at a time.
class ClinicsScreen extends StatefulWidget {
  const ClinicsScreen({super.key});

  @override
  State<ClinicsScreen> createState() => _ClinicsScreenState();
}

class _ClinicsScreenState extends State<ClinicsScreen> {
  Timer? _searchTimer;
  String _name = '';
  String _city = '';
  int _page = 0;
  PageOf<Clinic>? _clinics;
  Object? _error;
  int _request = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _searchTimer?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    final request = ++_request;
    setState(() {
      _clinics = null;
      _error = null;
    });
    try {
      final loaded = await ClinicApi.getClinics(name: _name, city: _city, page: _page);
      if (mounted && request == _request) setState(() => _clinics = loaded);
    } catch (error) {
      if (mounted && request == _request) setState(() => _error = error);
    }
  }

  void _goToPage(int page) {
    setState(() => _page = page);
    _load();
  }

  // Searches once typing pauses, rather than on every key.
  void _search(VoidCallback change) {
    _searchTimer?.cancel();
    _searchTimer = Timer(_searchDelay, () {
      change();
      _page = 0;
      _load();
    });
  }

  @override
  Widget build(BuildContext context) {
    final clinics = _clinics;
    return Scaffold(
      appBar: AppBar(
        title: Text(t('Clinics')),
        actions: [
          // Administrators are not patients, so they cannot register a clinic of their own; nor can patients under 18.
          if (!CurrentUser.instance.hasRole('ADMIN') && !CurrentUser.instance.isMinor)
            TextButton.icon(onPressed: () => context.push('/clinics/new'), icon: Icon(Icons.add), label: Text(t('Register'))),
        ],
      ),
      body: PageBody(
        onRefresh: _load,
        children: [
          TextField(
            decoration: InputDecoration(labelText: t('Name'), prefixIcon: Icon(Icons.search)),
            maxLength: 100,
            onChanged: (value) => _search(() => _name = value.trim()),
          ),
          TextField(
            decoration: InputDecoration(labelText: t('City'), hintText: t('Any city')),
            maxLength: 100,
            onChanged: (value) => _search(() => _city = value.trim()),
          ),
          if (CurrentUser.instance.hasRole('DOCTOR')) Hint(t('Open a clinic to ask to join it.'), padding: EdgeInsets.zero),
          ErrorMessage(_error),
          if (clinics == null && _error == null) Hint(t('Loading clinics…')),
          if (clinics != null && clinics.items.isEmpty) EmptyState(t('No clinics match.')),
          for (final clinic in clinics?.items ?? const <Clinic>[]) ClinicCard(clinic: clinic),
          if (clinics != null && clinics.totalPages > 1)
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                OutlinedButton(
                  onPressed: _page == 0 ? null : () => _goToPage(_page - 1),
                  child: Text(t('Previous')),
                ),
                Text(t('Page {page} of {total}', {'page': _page + 1, 'total': clinics.totalPages})),
                OutlinedButton(
                  onPressed: _page + 1 >= clinics.totalPages ? null : () => _goToPage(_page + 1),
                  child: Text(t('Next')),
                ),
              ],
            ),
        ],
      ),
    );
  }
}

/// A clinic in a list; tapping it opens the clinic.
class ClinicCard extends StatefulWidget {
  const ClinicCard({super.key, required this.clinic});

  final Clinic clinic;

  @override
  State<ClinicCard> createState() => _ClinicCardState();
}

class _ClinicCardState extends State<ClinicCard> {
  late final Future<Rating> _rating = FeedbackApi.getClinicRating(widget.clinic.id);

  @override
  Widget build(BuildContext context) {
    final clinic = widget.clinic;
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => context.push('/clinics/${clinic.id}'),
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              ClinicMark(clinic.name),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(clinic.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                    Text('${clinic.address.city}, ${clinic.address.country} · ${plural(clinic.doctorCount, '{count} specialist', '{count} specialists')}', style: const TextStyle(color: AppColors.muted)),
                    FutureBuilder<Rating>(
                      future: _rating,
                      builder: (context, snapshot) => snapshot.hasData
                          ? Stars(value: snapshot.data!.average, count: snapshot.data!.count, size: 16)
                          : const SizedBox.shrink(),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right, color: AppColors.muted),
            ],
          ),
        ),
      ),
    );
  }
}

/// A clinic's initial in a rounded square, where a doctor has their picture.
class ClinicMark extends StatelessWidget {
  const ClinicMark(this.name, {super.key, this.size = 48});

  final String name;
  final double size;

  @override
  Widget build(BuildContext context) => Container(
        width: size,
        height: size,
        alignment: Alignment.center,
        decoration: BoxDecoration(color: AppColors.accentSoft, borderRadius: BorderRadius.circular(size / 3.5)),
        child: Text(name.isEmpty ? '?' : name[0].toUpperCase(),
            style: TextStyle(color: AppColors.accent, fontWeight: FontWeight.w800, fontSize: size * 0.42)),
      );
}
