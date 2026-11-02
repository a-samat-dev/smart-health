import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'api/token_storage.dart';
import 'screens/appointments_screen.dart';
import 'screens/booking_screen.dart';
import 'screens/doctor_edit_screen.dart';
import 'screens/doctor_registration_screen.dart';
import 'screens/doctor_screen.dart';
import 'screens/doctors_screen.dart';
import 'screens/home_screen.dart';
import 'screens/my_feedback_screen.dart';
import 'screens/profile_screen.dart';
import 'screens/sign_in_screen.dart';
import 'screens/sign_up_screen.dart';
import 'screens/visit_screen.dart';
import 'screens/visits_screen.dart';
import 'theme.dart';

// Open to everyone; every other screen needs the user to be signed in.
const _guestPaths = {'/', '/sign-in', '/sign-up', '/sign-up/doctor'};

final _router = GoRouter(
  initialLocation: '/',
  refreshListenable: TokenStorage.instance,
  redirect: (context, state) {
    final signedIn = TokenStorage.instance.hasTokens;
    final path = state.matchedLocation;
    if (!signedIn && !_guestPaths.contains(path)) {
      return Uri(path: '/sign-in', queryParameters: {'from': state.uri.toString()}).toString();
    }
    if (signedIn && _guestPaths.contains(path)) {
      // Doctors sign up first and then register their license and practice.
      if (path == '/sign-up/doctor') {
        return '/profile/doctor-registration';
      }
      return state.uri.queryParameters['from'] ?? '/appointments';
    }
    return null;
  },
  routes: [
    GoRoute(path: '/', builder: (context, state) => const HomeScreen()),
    GoRoute(path: '/sign-in', builder: (context, state) => const SignInScreen()),
    GoRoute(path: '/sign-up', builder: (context, state) => const SignUpScreen()),
    GoRoute(path: '/sign-up/doctor', builder: (context, state) => const SignUpScreen(asDoctor: true)),
    StatefulShellRoute.indexedStack(
      builder: (context, state, shell) => _TabsScaffold(shell: shell),
      branches: [
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/appointments',
            builder: (context, state) => AppointmentsScreen(focus: state.extra as AppointmentFocus?),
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
                    ),
                  ),
                ],
              ),
            ],
          ),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/visits',
            builder: (context, state) => const VisitsScreen(),
            routes: [
              GoRoute(
                path: ':appointmentId',
                builder: (context, state) => VisitScreen(appointmentId: state.pathParameters['appointmentId']!),
              ),
            ],
          ),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(path: '/feedback', builder: (context, state) => const MyFeedbackScreen()),
        ]),
        StatefulShellBranch(routes: [
          GoRoute(
            path: '/profile',
            builder: (context, state) => const ProfileScreen(),
            routes: [
              GoRoute(path: 'doctor-registration', builder: (context, state) => const DoctorRegistrationScreen()),
              GoRoute(path: 'doctor-edit', builder: (context, state) => const DoctorEditScreen()),
            ],
          ),
        ]),
      ],
    ),
  ],
);

class SmartHealthApp extends StatelessWidget {
  const SmartHealthApp({super.key});

  @override
  Widget build(BuildContext context) =>
      MaterialApp.router(title: 'Smart Health', theme: buildTheme(), routerConfig: _router, debugShowCheckedModeBanner: false);
}

/// The signed-in app: one tab per area, each keeping its own back stack.
class _TabsScaffold extends StatelessWidget {
  const _TabsScaffold({required this.shell});

  final StatefulNavigationShell shell;

  @override
  Widget build(BuildContext context) => Scaffold(
        body: shell,
        bottomNavigationBar: NavigationBar(
          selectedIndex: shell.currentIndex,
          // Tapping the open tab again goes back to its first screen.
          onDestinationSelected: (index) => shell.goBranch(index, initialLocation: index == shell.currentIndex),
          labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
          destinations: const [
            NavigationDestination(icon: Icon(Icons.calendar_month_outlined), selectedIcon: Icon(Icons.calendar_month), label: 'Calendar'),
            NavigationDestination(icon: Icon(Icons.search), label: 'Doctors'),
            NavigationDestination(icon: Icon(Icons.folder_shared_outlined), selectedIcon: Icon(Icons.folder_shared), label: 'History'),
            NavigationDestination(icon: Icon(Icons.chat_bubble_outline), selectedIcon: Icon(Icons.chat_bubble), label: 'Feedback'),
            NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: 'Profile'),
          ],
        ),
      );
}
