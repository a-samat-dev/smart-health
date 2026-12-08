import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../api/doctor_api.dart';
import '../models/clinic.dart';
import '../models/doctor.dart';
import '../theme.dart';
import '../utils/paged_list.dart';
import '../widgets/common.dart';
import '../widgets/file_viewer.dart';
import '../widgets/status_actions.dart';
import '../widgets/status_badge.dart';
import '../i18n/language.dart';

const _statuses = [('PENDING', 'Activation requests'), ('ACTIVE', 'Active'), ('INACTIVE', 'Deactivated')];

const _empty = {'PENDING': 'No requests waiting.', 'ACTIVE': 'None active.', 'INACTIVE': 'None deactivated.'};

/// For administrators: the clinics and doctors waiting to be activated, which they activate or reject, and the
/// active and deactivated ones, which they deactivate or reactivate. Changing one's status moves it out of the list.
class AdminScreen extends StatefulWidget {
  const AdminScreen({super.key});

  @override
  State<AdminScreen> createState() => _AdminScreenState();
}

class _AdminScreenState extends State<AdminScreen> {
  String _status = 'PENDING';
  late PagedList<Clinic> _clinics;
  late PagedList<Doctor> _doctors;

  @override
  void initState() {
    super.initState();
    _createLists();
  }

  // New lists for each status, so a late answer for the status shown before cannot fill them.
  void _createLists() {
    final status = _status;
    _clinics = PagedList((page) => ClinicApi.getClinics(status: status, page: page, size: 20), (clinic) => clinic.id);
    _doctors = PagedList((page) => DoctorApi.getDoctors(status: status, page: page, size: 20), (doctor) => doctor.userId);
  }

  void _show(String status) {
    _clinics.dispose();
    _doctors.dispose();
    setState(() {
      _status = status;
      _createLists();
    });
  }

  // The doctor or clinic may be activated or deactivated on its page.
  Future<void> _open(String path, PagedList<Object> list) async {
    await context.push(path);
    list.reload();
  }

  @override
  void dispose() {
    _clinics.dispose();
    _doctors.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final clinics = _clinics;
    final doctors = _doctors;
    return Scaffold(
      appBar: AppBar(title: Text(t('Activation requests'))),
      body: PageBody(
        onRefresh: () => Future.wait([clinics.reload(), doctors.reload()]),
        children: [
          Hint(
              t('New clinics and specialists stay hidden from patients until you activate them. Rejecting or deactivating hides them; their admins or the specialist are notified either way.'),
              padding: EdgeInsets.zero),
          SegmentedButton<String>(
            segments: [for (final (status, label) in _statuses) ButtonSegment(value: status, label: Text(t(label)))],
            selected: {_status},
            showSelectedIcon: false,
            onSelectionChanged: (selection) => _show(selection.first),
          ),
          _ModeratedList(
            title: t('Clinics'),
            list: clinics,
            emptyText: t(_empty[_status]!),
            itemBuilder: (clinic) => _ModeratedItem(
              key: ValueKey(clinic.id),
              title: clinic.name,
              meta: '${clinic.address.city}, ${clinic.address.country} · ${clinic.contactEmail}',
              status: clinic.status,
              onOpen: () => _open('/clinics/${clinic.id}', clinics),
              onSetStatus: (status) async {
                await ClinicApi.updateStatus(clinic.id, status);
                clinics.removed(clinic.id);
              },
              extra: Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Text(clinic.description, maxLines: 4, overflow: TextOverflow.ellipsis),
              ),
            ),
          ),
          _ModeratedList(
            title: t('Specialists'),
            list: doctors,
            emptyText: t(_empty[_status]!),
            itemBuilder: (doctor) => _ModeratedItem(
              key: ValueKey(doctor.userId),
              title: t('Dr. {name}', {'name': doctor.fullName}),
              meta: '${doctor.specializations.map((s) => t(s.name)).join(', ')} · ${doctor.address.city}, ${doctor.address.country} · ${t('license {number}', {'number': doctor.licenseNumber})}',
              status: doctor.status,
              onOpen: () => _open('/doctors/${doctor.userId}', doctors),
              onSetStatus: (status) async {
                await DoctorApi.updateStatus(doctor.userId, status);
                doctors.removed(doctor.userId);
              },
              extra: Align(
                alignment: Alignment.centerLeft,
                child: TextButton(
                  onPressed: () => openFile(context,
                      load: () => DoctorApi.getLicenseFile(doctor.userId),
                      fileName: 'license-${doctor.licenseNumber}.pdf',
                      contentType: 'application/pdf'),
                  child: Text(t('View license')),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// The clinics or doctors with one status and how many there are, a page at a time.
class _ModeratedList<T> extends StatelessWidget {
  const _ModeratedList({required this.title, required this.list, required this.emptyText, required this.itemBuilder});

  final String title;
  final PagedList<T> list;
  final String emptyText;
  final Widget Function(T item) itemBuilder;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: list,
        builder: (context, _) {
          final items = list.items;
          return SectionCard(
            title: items == null ? title : '$title (${list.totalItems})',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                ErrorMessage(list.error),
                if (items == null && list.error == null) Hint(t('Loading…'), padding: EdgeInsets.zero),
                if (items != null && items.isEmpty) Hint(emptyText, padding: EdgeInsets.zero),
                for (final (index, item) in (items ?? <T>[]).indexed) ...[
                  if (index > 0) const Divider(height: 24),
                  itemBuilder(item),
                ],
                if (list.hasMore) LoadMoreButton(loading: list.loadingMore, onPressed: list.loadMore),
              ],
            ),
          );
        },
      );
}

/// A clinic or doctor in a list: tapping it opens its page, and the buttons under it change its status.
class _ModeratedItem extends StatelessWidget {
  const _ModeratedItem({
    super.key,
    required this.title,
    required this.meta,
    required this.status,
    required this.onOpen,
    required this.onSetStatus,
    this.extra,
  });

  final String title;
  final String meta;
  final String status;
  final VoidCallback onOpen;
  final Future<void> Function(String status) onSetStatus;
  final Widget? extra;

  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          InkWell(
            onTap: onOpen,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(child: Text(title, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16))),
                    StatusBadge(status),
                  ],
                ),
                const SizedBox(height: 2),
                Text(meta, style: const TextStyle(color: AppColors.muted)),
              ],
            ),
          ),
          ?extra,
          const SizedBox(height: 8),
          StatusActions(status: status, onSetStatus: onSetStatus),
        ],
      );
}
