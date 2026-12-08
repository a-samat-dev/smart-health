import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/api/token_storage.dart';
import 'package:sh_mobile_app/auth/current_user.dart';
import 'package:sh_mobile_app/models/user.dart';
import 'package:sh_mobile_app/screens/appointments_screen.dart';
import 'package:sh_mobile_app/utils/dates.dart';
import 'package:sh_mobile_app/widgets/appointment_list.dart';
import 'package:sh_mobile_app/widgets/time_grid.dart';

Map<String, Object?> _appointment(String id, DateTime start, {bool asPatient = true}) => {
  'id': id,
  'doctorId': asPatient ? 'doctor' : 'user',
  'doctorName': 'Alice Hart',
  'clientId': asPatient ? 'user' : 'patient',
  'clientName': 'Pat Lee',
  'specializationName': 'Cardiology',
  'clinicId': null,
  'clinicName': null,
  'startTime': start.toUtc().toIso8601String(),
  'endTime': start.add(const Duration(minutes: 30)).toUtc().toIso8601String(),
  'notes': 'Annual checkup',
  'createdAt': DateTime(2026).toUtc().toIso8601String(),
};

User _user(String role) => User(
      id: 'user',
      email: 'user@example.com',
      firstName: 'Pat',
      lastName: 'Lee',
      phoneNumber: null,
      dateOfBirth: null,
      isDoctor: role == 'DOCTOR',
      roles: [role],
      hasProfilePicture: false,
      createdAt: DateTime(2026),
    );

void main() {
  final requests = <Uri>[];
  final focus = AppointmentFocus(DateTime(2032, 2, 29), 'Your appointment was booked.');
  var empty = false;

  setUpAll(() {
    http.runWithClient(
      () => ApiClient.instance,
      () => MockClient((request) async {
        requests.add(request.url);
        final from = request.url.queryParameters['from'];
        final start = from == null ? focus.date : DateTime.parse(from).toLocal();
        return http.Response(
          jsonEncode({
            'items': empty
                ? []
                : [
                    _appointment('first', start.add(const Duration(hours: 9))),
                    _appointment('second', start.add(const Duration(hours: 10)), asPatient: false),
                  ],
            'nextCursor': null,
          }),
          200,
        );
      }),
    );
  });

  setUp(() {
    requests.clear();
    empty = false;
    TokenStorage.instance.userId = 'user';
    CurrentUser.instance.profile = _user('PATIENT');
  });

  tearDown(() {
    TokenStorage.instance.userId = null;
    CurrentUser.instance.profile = null;
  });

  Future<void> open(WidgetTester tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final router = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => AppointmentsScreen(focus: focus),
        ),
        GoRoute(
          path: '/doctors',
          builder: (_, _) => const Scaffold(body: Text('Find a specialist')),
        ),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();
  }

  void expectRange(DateTime from, DateTime to) {
    final query = requests.last.queryParameters;
    expect(DateTime.parse(query['from']!).toLocal(), from);
    expect(DateTime.parse(query['to']!).toLocal(), to);
    expect(query['sort'], 'startTime,asc');
  }

  testWidgets('shows appointment rows at phone width, with the existing buttons and details', (tester) async {
    await open(tester);

    expect(find.byType(TimeGrid), findsNothing);
    expect(find.byType(MonthGrid), findsNothing);
    expect(find.byType(AppointmentRow), findsNWidgets(2));
    expect(find.text('Dr. Alice Hart'), findsOneWidget);
    expect(find.text('Pat Lee'), findsOneWidget);
    expect(find.text('You booked'), findsOneWidget);
    expect(find.text('Your patients'), findsOneWidget);
    for (final label in ['Day', 'Week', 'Month', 'List', 'Today', 'Book']) {
      expect(find.text(label), findsOneWidget);
    }
    expect(find.byTooltip('Previous week'), findsOneWidget);
    expect(find.byTooltip('Next week'), findsOneWidget);
    expect(find.text(focus.message), findsOneWidget);
    expect(tester.takeException(), isNull);

    await tester.tap(find.byType(AppointmentRow).first);
    await tester.pumpAndSettle();
    expect(find.text('Annual checkup'), findsOneWidget);
    expect(find.text('Reschedule'), findsOneWidget);
    expect(find.text('Cancel appointment'), findsOneWidget);
  });

  testWidgets('day, week, month, arrows and Today filter the list by the selected period', (tester) async {
    await open(tester);
    final week = startOfWeek(focus.date);
    expectRange(week, addDays(week, 7));

    await tester.tap(find.byTooltip('Next week'));
    await tester.pumpAndSettle();
    expectRange(addDays(week, 7), addDays(week, 14));

    await tester.tap(find.byTooltip('Previous week'));
    await tester.pumpAndSettle();
    expectRange(week, addDays(week, 7));

    await tester.tap(find.text('Month'));
    await tester.pumpAndSettle();
    expectRange(DateTime(2032, 2), DateTime(2032, 3));
    expect(find.byType(AppointmentRow), findsNWidgets(2));

    await tester.tap(find.byTooltip('Next month'));
    await tester.pumpAndSettle();
    expectRange(DateTime(2032, 3), DateTime(2032, 4));

    await tester.tap(find.text('Day'));
    await tester.pumpAndSettle();
    expectRange(DateTime(2032, 3), DateTime(2032, 3, 2));

    await tester.tap(find.text('Today'));
    await tester.pumpAndSettle();
    final today = startOfDay(DateTime.now());
    expectRange(today, addDays(today, 1));
    expect(tester.takeException(), isNull);
  });

  testWidgets('List keeps search, sorting and date filters', (tester) async {
    await open(tester);
    await tester.tap(find.text('List'));
    await tester.pumpAndSettle();

    for (final label in ['Specialization', 'Sort', 'From', 'To']) {
      expect(find.text(label), findsOneWidget);
    }
    expect(find.byType(AppointmentList), findsOneWidget);
    expect(requests.last.queryParameters.containsKey('from'), isFalse);
    expect(requests.last.queryParameters['sort'], 'createdAt,desc');
    expect(tester.takeException(), isNull);
  });

  testWidgets('an empty period offers booking without showing a table', (tester) async {
    empty = true;
    await open(tester);

    expect(find.text('No appointments this week.'), findsOneWidget);
    expect(find.byType(AppointmentRow), findsNothing);
    expect(find.byType(TimeGrid), findsNothing);
    expect(find.byType(MonthGrid), findsNothing);

    await tester.tap(find.text('Book'));
    await tester.pumpAndSettle();
    expect(find.text('Find a specialist'), findsOneWidget);
  });

  testWidgets('a doctor cannot book', (tester) async {
    empty = true;
    CurrentUser.instance.profile = _user('DOCTOR');
    await open(tester);

    expect(find.text('No appointments this week.'), findsOneWidget);
    expect(find.text('Book'), findsNothing);
    expect(find.text('Find a specialist to book one'), findsNothing);
  });
}
