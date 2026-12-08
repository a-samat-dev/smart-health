import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/doctor_api.dart';
import '../widgets/doctor_form.dart';
import '../i18n/language.dart';

class DoctorRegistrationScreen extends StatelessWidget {
  const DoctorRegistrationScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('Register as a specialist'))),
        body: DoctorForm(
          submitLabel: t('Register'),
          submittingLabel: t('Registering…'),
          onSubmit: (profile, licenseFile) async {
            await DoctorApi.createDoctor(profile, licenseFile!);
            if (context.mounted) _close(context);
          },
          onCancel: () => _close(context),
        ),
      );

  // Opened from the profile, or straight after a doctor's sign-up, when there is nothing to go back to.
  static void _close(BuildContext context) => context.canPop() ? context.pop() : context.go('/profile');
}
