import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/doctor_api.dart';
import '../api/token_storage.dart';
import '../models/doctor.dart';
import '../widgets/common.dart';
import '../widgets/doctor_form.dart';
import '../i18n/language.dart';

class DoctorEditScreen extends StatefulWidget {
  const DoctorEditScreen({super.key});

  @override
  State<DoctorEditScreen> createState() => _DoctorEditScreenState();
}

class _DoctorEditScreenState extends State<DoctorEditScreen> {
  final String _userId = TokenStorage.instance.userId!;
  late final Future<Doctor> _doctor = DoctorApi.getDoctor(_userId);

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('Edit specialist profile'))),
        body: FutureBuilder<Doctor>(
          future: _doctor,
          builder: (context, snapshot) {
            if (snapshot.hasError) {
              return Padding(padding: const EdgeInsets.all(16), child: ErrorMessage(snapshot.error));
            }
            if (!snapshot.hasData) {
              return Padding(padding: EdgeInsets.all(16), child: Hint(t('Loading your specialist profile…')));
            }
            return DoctorForm(
              doctor: snapshot.data,
              submitLabel: t('Save'),
              submittingLabel: t('Saving…'),
              onSubmit: (profile, licenseFile) async {
                await DoctorApi.updateDoctor(_userId, profile);
                if (licenseFile != null) {
                  await DoctorApi.updateLicenseFile(_userId, licenseFile);
                }
                if (context.mounted) context.pop();
              },
              onCancel: () => context.pop(),
            );
          },
        ),
      );
}
