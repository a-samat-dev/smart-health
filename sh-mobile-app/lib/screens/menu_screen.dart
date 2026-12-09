import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/token_storage.dart';
import '../auth/auth.dart';
import '../auth/current_user.dart';
import '../theme.dart';
import '../utils/theme_mode.dart';
import '../widgets/avatar.dart';
import '../i18n/language.dart';

/// The signed-in user's name and their pages, dark mode, language, help and signing out, like the web app's profile menu.
class MenuScreen extends StatelessWidget {
  const MenuScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('Menu'))),
        body: ListenableBuilder(
          listenable: Listenable.merge([CurrentUser.instance, ThemeController.instance]),
          builder: (context, _) {
            final profile = CurrentUser.instance.profile;
            final name = profile == null ? '' : '${profile.firstName} ${profile.lastName}';
            final theme = ThemeController.instance;
            return ListView(
              children: [
                ListTile(
                  contentPadding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
                  leading: Avatar(userId: TokenStorage.instance.userId!, name: name.isEmpty ? '?' : name, size: 52),
                  title: Text(name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 18)),
                  subtitle: Text(profile?.email ?? ''),
                ),
                const Divider(),
                _item(context, Icons.person_outline, t('My profile'), '/profile'),
                // Administrators are not patients: no medical history, reviews or clinics of their own.
                if (CurrentUser.instance.hasRole('ADMIN'))
                  ListTile(
                    leading: const Icon(Icons.admin_panel_settings_outlined),
                    title: Text(t('Activation requests')),
                    trailing: const Icon(Icons.chevron_right),
                    // They have their own tab.
                    onTap: () => context.go('/admin'),
                  )
                else ...[
                  _item(context, Icons.folder_shared_outlined, t('Medical history'), '/visits'),
                  // Doctors do not talk to the assistant, upload documents, review or have guardians and dependents:
                  // patients do.
                  if (CurrentUser.instance.isPatient) ...[
                    _item(context, Icons.chat_outlined, t('Assistant'), '/assistant'),
                    _item(context, Icons.description_outlined, t('My documents'), '/documents'),
                    _item(context, Icons.star_outline, t('My reviews'), '/feedback'),
                    // Patients under 18 ask for guardians; adults manage the dependents they are guardians of.
                    if (CurrentUser.instance.isMinor)
                      _item(context, Icons.family_restroom_outlined, t('My guardians'), '/guardians')
                    else
                      _item(context, Icons.family_restroom_outlined, t('Dependents'), '/dependents'),
                  ],
                  // The clinics you manage; patients register one from the Clinics tab.
                  if (CurrentUser.instance.hasRole('CLINIC_ADMIN'))
                    _item(context, Icons.local_hospital_outlined, t('My clinics'), '/my-clinics'),
                ],
                SwitchListTile(
                  secondary: const Icon(Icons.dark_mode_outlined),
                  title: Text(t('Dark mode')),
                  value: theme.isDark(context),
                  onChanged: theme.setDark,
                ),
                ListTile(
                  leading: const Icon(Icons.language),
                  title: Text(t('Language')),
                  trailing: SegmentedButton<String>(
                    showSelectedIcon: false,
                    segments: [for (final MapEntry(:key, :value) in languages.entries) ButtonSegment(value: key, label: Text(value))],
                    selected: {LanguageController.instance.code},
                    // Kept on the account too; if that fails, the phone still shows the new language.
                    onSelectionChanged: (selection) => CurrentUser.instance.changeLanguage(selection.first).catchError((_) {}),
                  ),
                ),
                const Divider(),
                _item(context, Icons.help_outline, t('Help & Support'), '/about'),
                ListTile(
                  leading: const Icon(Icons.logout, color: AppColors.errorText),
                  title: Text(t('Log out'), style: TextStyle(color: AppColors.errorText)),
                  onTap: Auth.signOut,
                ),
              ],
            );
          },
        ),
      );

  Widget _item(BuildContext context, IconData icon, String title, String path) => ListTile(
        leading: Icon(icon),
        title: Text(title),
        trailing: const Icon(Icons.chevron_right),
        onTap: () => context.push(path),
      );
}
