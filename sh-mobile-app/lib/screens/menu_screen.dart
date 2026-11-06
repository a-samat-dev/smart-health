import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/token_storage.dart';
import '../auth/auth.dart';
import '../auth/current_user.dart';
import '../theme.dart';
import '../utils/theme_mode.dart';
import '../widgets/avatar.dart';

/// The signed-in user's name and their pages, dark mode, help and signing out, like the web app's profile menu.
class MenuScreen extends StatelessWidget {
  const MenuScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Menu')),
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
                _item(context, Icons.person_outline, 'My profile', '/profile'),
                // Administrators only administer: no medical history, reviews or clinics of their own.
                if (CurrentUser.instance.hasRole('ADMIN'))
                  ListTile(
                    leading: const Icon(Icons.admin_panel_settings_outlined),
                    title: const Text('Activation requests'),
                    trailing: const Icon(Icons.chevron_right),
                    // They have their own tab.
                    onTap: () => context.go('/admin'),
                  )
                else ...[
                  _item(context, Icons.folder_shared_outlined, 'Medical history', '/visits'),
                  _item(context, Icons.star_outline, 'My reviews', '/feedback'),
                  ListTile(
                    leading: const Icon(Icons.local_hospital_outlined),
                    title: const Text('My clinics'),
                    trailing: CurrentUser.instance.hasRole('CLINIC_ADMIN') ? const Text('Admin') : const Icon(Icons.chevron_right),
                    onTap: () => context.push('/my-clinics'),
                  ),
                ],
                SwitchListTile(
                  secondary: const Icon(Icons.dark_mode_outlined),
                  title: const Text('Dark mode'),
                  value: theme.isDark(context),
                  onChanged: theme.setDark,
                ),
                const Divider(),
                _item(context, Icons.help_outline, 'Help & Support', '/about'),
                ListTile(
                  leading: const Icon(Icons.logout, color: AppColors.errorText),
                  title: const Text('Log out', style: TextStyle(color: AppColors.errorText)),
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
