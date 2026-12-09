import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:go_router/go_router.dart';

import 'api/token_storage.dart';
import 'auth/current_user.dart';
import 'screens/about_screen.dart';
import 'screens/admin_screen.dart';
import 'screens/appointments_screen.dart';
import 'screens/booking_screen.dart';
import 'screens/clinic_form_screen.dart';
import 'screens/clinic_screen.dart';
import 'screens/clinics_screen.dart';
import 'screens/dependents_screen.dart';
import 'screens/doctor_edit_screen.dart';
import 'screens/doctor_registration_screen.dart';
import 'screens/doctor_screen.dart';
import 'screens/doctors_screen.dart';
import 'screens/document_screen.dart';
import 'screens/assistant_screen.dart';
import 'screens/documents_screen.dart';
import 'screens/guardians_screen.dart';
import 'screens/home_screen.dart';
import 'screens/menu_screen.dart';
import 'screens/my_clinics_screen.dart';
import 'screens/my_feedback_screen.dart';
import 'screens/notifications_screen.dart';
import 'screens/profile_screen.dart';
import 'screens/sign_in_screen.dart';
import 'screens/sign_up_screen.dart';
import 'screens/visit_screen.dart';
import 'screens/visits_screen.dart';
import 'i18n/language.dart';
import 'theme.dart';
import 'utils/theme_mode.dart';
import 'utils/unread_notifications.dart';
import 'widgets/assistant.dart';

// For guests only: signed-in users are sent on from these.
const _guestPaths = {'/', '/sign-in', '/sign-up', '/sign-up/doctor'};

// Open to everyone; every other screen needs the user to be signed in.
const _publicPaths = {..._guestPaths, '/about'};

// Administrators are not patients: every other screen, such as booking, appointments or registering a clinic, sends
// them to the activation requests. They find and manage any clinic or doctor, as a clinic's admins would.
const _adminPaths = {
  '/admin',
  '/notifications',
  '/menu',
  '/profile',
  '/about',
  '/clinics',
  '/clinics/:clinicId',
  '/clinics/:clinicId/edit',
  '/doctors',
  '/doctors/:doctorId',
};

// Only patients book, review, talk to the assistant and have guardians or dependents; doctors are sent to their
// appointments.
const _patientPaths = {
  '/assistant',
  '/doctors/:doctorId/book',
  '/documents',
  '/documents/:documentId',
  '/feedback',
  '/dependents',
  '/guardians',
};

final _router = GoRouter(
  initialLocation: '/',
  // The roles arrive after signing in, with the user's profile.
  refreshListenable: Listenable.merge([TokenStorage.instance, CurrentUser.instance]),
  redirect: (context, state) {
    final signedIn = TokenStorage.instance.hasTokens;
    final path = state.matchedLocation;
    if (!signedIn && !_publicPaths.contains(path)) {
      return Uri(path: '/sign-in', queryParameters: {'from': state.uri.toString()}).toString();
    }
    if (signedIn && _guestPaths.contains(path)) {
      // Doctors sign up first and then register their license and practice.
      if (path == '/sign-up/doctor') {
        return '/profile/doctor-registration';
      }
      return state.uri.queryParameters['from'] ?? '/appointments';
    }
    final user = CurrentUser.instance.profile;
    if (user != null && user.isAdmin && !_adminPaths.contains(state.fullPath)) {
      return '/admin';
    }
    // Such as after an administrator signed out here and someone else signed in.
    if (user != null && !user.isAdmin && path == '/admin') {
      return '/appointments';
    }
    // An account is a patient's or a doctor's from sign-up: doctors do not book, review or have guardians and
    // dependents, and patients cannot register as doctors.
    if (user != null && !user.isAdmin) {
      final isDoctor = user.roles.contains('DOCTOR');
      if (isDoctor && _patientPaths.contains(state.fullPath)) {
        return '/appointments';
      }
      if (!isDoctor && state.fullPath == '/profile/doctor-registration') {
        return '/profile';
      }
    }
    return null;
  },
  routes: [
    GoRoute(path: '/', builder: (context, state) => const HomeScreen()),
    GoRoute(path: '/sign-in', builder: (context, state) => const SignInScreen()),
    GoRoute(path: '/sign-up', builder: (context, state) => const SignUpScreen()),
    GoRoute(path: '/sign-up/doctor', builder: (context, state) => const SignUpScreen(asDoctor: true)),
    GoRoute(path: '/about', builder: (context, state) => const AboutScreen()),
    StatefulShellRoute.indexedStack(
      builder: (context, state, shell) => _TabsScaffold(shell: shell, path: state.uri.path),
      branches: [
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/appointments',
            builder: (context, state) => AppointmentsScreen(focus: state.extra as AppointmentFocus?),
          ),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/clinics',
            builder: (context, state) => const ClinicsScreen(),
            routes: [
              GoRoute(path: 'new', builder: (context, state) => const ClinicFormScreen()),
              GoRoute(
                path: ':clinicId',
                builder: (context, state) => ClinicScreen(clinicId: state.pathParameters['clinicId']!),
                routes: [
                  GoRoute(
                    path: 'edit',
                    builder: (context, state) => ClinicFormScreen(clinicId: state.pathParameters['clinicId']),
                  ),
                ],
              ),
            ],
          ),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/doctors',
            builder: (context, state) => const DoctorsScreen(),
            routes: [
              GoRoute(
                path: ':doctorId',
                builder: (context, state) => DoctorScreen(doctorId: state.pathParameters['doctorId']!),
                routes: [
                  GoRoute(
                    path: 'book',
                    builder: (context, state) => BookingScreen(
                      doctorId: state.pathParameters['doctorId']!,
                      rescheduleId: state.uri.queryParameters['appointment'],
                      clinicId: state.uri.queryParameters['clinic'],
                    ),
                  ),
                ],
              ),
            ],
          ),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(path: '/notifications', builder: (context, state) => const NotificationsScreen()),
        ]),
        // The menu's pages open in its tab.
        StatefulShellBranch(routes: [
          GoRoute(path: '/menu', builder: (context, state) => const MenuScreen()),
          GoRoute(
            path: '/profile',
            builder: (context, state) => const ProfileScreen(),
            routes: [
              GoRoute(path: 'doctor-registration', builder: (context, state) => const DoctorRegistrationScreen()),
              GoRoute(path: 'doctor-edit', builder: (context, state) => const DoctorEditScreen()),
            ],
          ),
          GoRoute(
            path: '/visits',
            builder: (context, state) => VisitsScreen(
              patientId: state.uri.queryParameters['patient'],
              upcoming: state.uri.queryParameters['upcoming'] == 'true',
            ),
            routes: [
              GoRoute(
                path: ':appointmentId',
                builder: (context, state) => VisitScreen(appointmentId: state.pathParameters['appointmentId']!),
              ),
            ],
          ),
          GoRoute(
            path: '/documents',
            builder: (context, state) => const DocumentsScreen(),
            routes: [
              GoRoute(
                path: ':documentId',
                builder: (context, state) => DocumentScreen(documentId: state.pathParameters['documentId']!),
              ),
            ],
          ),
          GoRoute(path: '/assistant', builder: (context, state) => const AssistantScreen()),
          GoRoute(path: '/feedback', builder: (context, state) => const MyFeedbackScreen()),
          GoRoute(path: '/my-clinics', builder: (context, state) => const MyClinicsScreen()),
          GoRoute(path: '/dependents', builder: (context, state) => const DependentsScreen()),
          GoRoute(path: '/guardians', builder: (context, state) => const GuardiansScreen()),
        ]),
        // Only administrators have this tab, in place of the calendar, clinics and doctors.
        StatefulShellBranch(routes: [
          GoRoute(path: '/admin', builder: (context, state) => const AdminScreen()),
        ]),
      ],
    ),
  ],
);

/// Used by a push tap after startup; the visit endpoint checks that this is the user's own record.
void openNotificationVisit(String path) => _router.go(path);

class SmartHealthApp extends StatelessWidget {
  const SmartHealthApp({super.key});

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: Listenable.merge([ThemeController.instance, LanguageController.instance]),
        builder: (context, _) => MaterialApp.router(
          title: t('Smart Health'),
          theme: buildTheme(),
          darkTheme: buildDarkTheme(),
          themeMode: ThemeController.instance.mode,
          // Date pickers and other built-in texts follow the app's language.
          locale: LanguageController.instance.locale,
          supportedLocales: [for (final code in languages.keys) Locale(code)],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          routerConfig: _router,
          debugShowCheckedModeBanner: false,
        ),
      );
}

/// The signed-in app: one tab per area, each keeping its own back stack; the menu's pages open in the Menu tab.
/// Administrators get the activation requests in place of the calendar, clinics and doctors.
class _TabsScaffold extends StatelessWidget {
  const _TabsScaffold({required this.shell, required this.path});

  final StatefulNavigationShell shell;

  /// The screen shown, such as /assistant.
  final String path;

  @override
  Widget build(BuildContext context) => Scaffold(
        body: shell,
        // Patients have the assistant's button on every screen but its own; it opens over the screen they are on.
        floatingActionButton: ListenableBuilder(
          listenable: CurrentUser.instance,
          builder: (context, _) => CurrentUser.instance.isPatient && path != '/assistant'
              ? const AssistantButton()
              : const SizedBox.shrink(),
        ),
        bottomNavigationBar: ListenableBuilder(
          listenable: Listenable.merge([UnreadNotifications.instance, CurrentUser.instance]),
          builder: (context, _) {
            final unread = UnreadNotifications.instance.count;
            final alerts = NavigationDestination(
              icon: Badge(isLabelVisible: unread > 0, label: Text('$unread'), child: const Icon(Icons.notifications_none)),
              selectedIcon: Badge(isLabelVisible: unread > 0, label: Text('$unread'), child: const Icon(Icons.notifications)),
              label: t('Alerts'),
            );
            final menu = NavigationDestination(icon: Icon(Icons.menu), label: t('Menu'));
            // Each tab with the index of its branch in the routes above.
            final tabs = CurrentUser.instance.hasRole('ADMIN')
                ? [
                    (
                      5,
                      NavigationDestination(
                          icon: Icon(Icons.admin_panel_settings_outlined),
                          selectedIcon: Icon(Icons.admin_panel_settings),
                          label: t('Requests')),
                    ),
                    (
                      1,
                      NavigationDestination(
                          icon: Icon(Icons.local_hospital_outlined), selectedIcon: Icon(Icons.local_hospital), label: t('Clinics')),
                    ),
                    (2, NavigationDestination(icon: Icon(Icons.search), label: t('Specialists'))),
                    (3, alerts),
                    (4, menu),
                  ]
                : [
                    (
                      0,
                      NavigationDestination(
                          icon: Icon(Icons.calendar_month_outlined), selectedIcon: Icon(Icons.calendar_month), label: t('Calendar')),
                    ),
                    (
                      1,
                      NavigationDestination(
                          icon: Icon(Icons.local_hospital_outlined), selectedIcon: Icon(Icons.local_hospital), label: t('Clinics')),
                    ),
                    (2, NavigationDestination(icon: Icon(Icons.search), label: t('Specialists'))),
                    (3, alerts),
                    (4, menu),
                  ];
            // A doctor or clinic an administrator opened from the requests is in a branch without a tab of theirs.
            final selected = tabs.indexWhere((tab) => tab.$1 == shell.currentIndex);
            return NavigationBar(
              selectedIndex: selected < 0 ? 0 : selected,
              // Tapping the open tab again goes back to its first screen.
              onDestinationSelected: (index) {
                final branch = tabs[index].$1;
                shell.goBranch(branch, initialLocation: branch == shell.currentIndex);
                UnreadNotifications.instance.refresh();
              },
              labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
              destinations: [for (final (_, destination) in tabs) destination],
            );
          },
        ),
      );
}
