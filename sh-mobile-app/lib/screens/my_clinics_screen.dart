import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../models/clinic.dart';
import '../utils/paged_list.dart';
import '../widgets/common.dart';
import '../widgets/status_badge.dart';
import 'clinics_screen.dart';
import '../i18n/language.dart';

/// The clinics you manage, whatever their status, and registering another.
class MyClinicsScreen extends StatefulWidget {
  const MyClinicsScreen({super.key});

  @override
  State<MyClinicsScreen> createState() => _MyClinicsScreenState();
}

class _MyClinicsScreenState extends State<MyClinicsScreen> {
  final PagedList<Clinic> _list =
      PagedList<Clinic>((page) => ClinicApi.getClinics(managed: true, page: page, size: 20), (clinic) => clinic.id);

  @override
  void dispose() {
    _list.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('My clinics'))),
        // Bottom left: the assistant's button is at the bottom right.
        floatingActionButtonLocation: FloatingActionButtonLocation.startFloat,
        floatingActionButton: FloatingActionButton.extended(
          onPressed: () async {
            await context.push('/clinics/new');
            _list.reload();
          },
          icon: const Icon(Icons.add),
          label: Text(t('Register a clinic')),
        ),
        body: ListenableBuilder(
          listenable: _list,
          builder: (context, _) {
            final items = _list.items;
            return PageBody(
              onRefresh: _list.reload,
              children: [
                Hint(t('Clinics you manage: their profile, specialists and requests to join'), padding: EdgeInsets.zero),
                ErrorMessage(_list.error),
                if (items == null && _list.error == null) Hint(t('Loading your clinics…')),
                if (items != null && items.isEmpty)
                  EmptyState(t('You do not manage any clinics.'),
                      hint: t('Register one: an administrator approves it, and then you can invite specialists.')),
                for (final clinic in items ?? const <Clinic>[])
                  Card(
                    child: ListTile(
                      leading: ClinicMark(clinic.name, size: 40),
                      title: Text(clinic.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                      subtitle: Text('${clinic.address.city} · ${plural(clinic.doctorCount, '{count} specialist', '{count} specialists')}'),
                      trailing: StatusBadge(clinic.status),
                      onTap: () => context.push('/clinics/${clinic.id}'),
                    ),
                  ),
                if (_list.hasMore) LoadMoreButton(loading: _list.loadingMore, onPressed: _list.loadMore),
              ],
            );
          },
        ),
      );
}

