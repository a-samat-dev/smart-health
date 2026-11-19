import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:timezone/data/latest.dart' as tz;
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/api/token_storage.dart';
import 'package:sh_mobile_app/models/clinic.dart';
import 'package:sh_mobile_app/utils/time_zones.dart';
import 'package:sh_mobile_app/widgets/configured_notifications.dart';

void main() {
  const appointmentId = '12345678-1234-1234-1234-123456789abc';
  final requests = <http.Request>[];
  late List<Map<String, Object?>> reminders;

  Map<String, Object?> row(String id, {String? appointment, String? series}) => {
    'id': id,
    'title': 'Reminder $id',
    'message': 'Take an evening walk.',
    'read': false,
    'createdAt': '2026-11-14T10:00:00Z',
    'scheduledAt': '2032-01-01T10:00:00Z',
    'sentAt': null,
    'timeZone': 'Asia/Almaty',
    'appointmentId': appointment,
    'seriesId': series,
    'link': appointment == null ? null : '/visits/$appointment',
  };

  setUpAll(() {
    tz.initializeTimeZones();
    http.runWithClient(
      () => ApiClient.instance,
      () => MockClient((request) async {
        requests.add(request);
        Object? response;
        int status = 200;
        if (request.url.path.endsWith('/reminders') && request.method == 'GET') {
          response = {'items': reminders, 'page': 0, 'totalPages': 1, 'totalItems': reminders.length, 'unreadCount': 0};
        } else if (request.url.path.contains('/appointment-service/')) {
          response = {
            'id': appointmentId,
            'doctorId': 'doctor',
            'doctorName': 'Alice Hart',
            'clientId': 'user',
            'clientName': 'Pat Lee',
            'specializationName': 'Cardiology',
            'clinicId': null,
            'clinicName': null,
            'startTime': '2026-11-14T10:00:00Z',
            'endTime': '2026-11-14T10:30:00Z',
            'notes': null,
            'createdAt': '2026-11-01T10:00:00Z',
          };
        } else if (request.method == 'DELETE') {
          reminders.removeWhere((item) => item['id'] == request.url.pathSegments.last);
          status = 204;
        } else if (request.method == 'PUT') {
          response = [];
        } else if (request.method == 'POST') {
          response = [];
        }
        return http.Response(
          status == 204 ? '' : jsonEncode(response),
          status,
          headers: {'content-type': 'application/json; charset=utf-8'},
        );
      }),
    );
  });

  setUp(() {
    requests.clear();
    reminders = [
      row('one', appointment: appointmentId, series: 'series'),
      row('two', appointment: appointmentId, series: 'series'),
      row('personal'),
    ];
    TokenStorage.instance.userId = 'user';
    deviceTimeZone = 'Asia/Almaty';
  });

  tearDown(() {
    TokenStorage.instance.userId = null;
    deviceTimeZone = 'UTC';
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
          builder: (_, _) => const Scaffold(body: ConfiguredNotifications()),
        ),
        GoRoute(
          path: '/visits/:id',
          builder: (_, _) => const Scaffold(body: Text('Medical record opened')),
        ),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();
  }

  Future<void> menu(WidgetTester tester, String action) async {
    final button = find.byTooltip('Notification actions').first;
    await tester.ensureVisible(button);
    await tester.tap(button);
    await tester.pumpAndSettle();
    await tester.tap(find.text(action));
    await tester.pumpAndSettle();
  }

  testWidgets('groups configured reminders by appointment and opens the linked medical record', (tester) async {
    await open(tester);
    expect(find.text('Reminder one'), findsOneWidget);
    await tester.tap(find.byType(SwitchListTile));
    await tester.pumpAndSettle();
    expect(
      requests.lastWhere((r) => r.url.path.endsWith('/reminders')).url.queryParameters['groupByAppointment'],
      'true',
    );
    expect(find.textContaining('Cardiology · Dr. Alice Hart'), findsOneWidget);
    expect(find.text('Personal notifications'), findsOneWidget);
    expect(find.text('Open medical record'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.tap(find.text('Open medical record'));
    await tester.pumpAndSettle();
    expect(find.text('Medical record opened'), findsOneWidget);
  });

  testWidgets('series edits ask which occurrences to change and send that choice', (tester) async {
    await open(tester);
    await menu(tester, 'Edit');
    expect(find.text('Only this notification'), findsOneWidget);
    expect(find.text('All remaining in this series'), findsOneWidget);
    await tester.tap(find.text('All remaining in this series'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, 'Updated reminder');
    await tester.ensureVisible(find.text('Save notification'));
    await tester.tap(find.text('Save notification'));
    await tester.pumpAndSettle();
    final request = requests.singleWhere((r) => r.method == 'PUT');
    expect(request.url.queryParameters['scope'], 'SERIES');
    expect(jsonDecode(request.body)['title'], 'Updated reminder');
    expect(jsonDecode(request.body)['appointmentId'], appointmentId);
    expect(tester.takeException(), isNull);
  });

  testWidgets('deletion confirms a single occurrence and removes it from the list', (tester) async {
    await open(tester);
    await menu(tester, 'Delete');
    await tester.tap(find.text('Only this notification'));
    await tester.pumpAndSettle();
    expect(find.text('Delete notification?'), findsOneWidget);
    await tester.tap(find.text('Delete'));
    await tester.pumpAndSettle();
    final request = requests.singleWhere((r) => r.method == 'DELETE');
    expect(request.url.queryParameters['scope'], 'ONE');
    expect(find.text('Reminder one'), findsNothing);
  });

  testWidgets('creates a repeating notification with text, local time zone and an inclusive end date', (tester) async {
    await open(tester);
    await tester.tap(find.text('New notification'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextFormField).first, 'Walk');
    await tester.enterText(find.byType(TextFormField).last, 'Walk outside.');
    await tester.ensureVisible(find.text('Once'));
    await tester.tap(find.text('Once'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Daily').last);
    await tester.pumpAndSettle();
    expect(find.text('Repeat through'), findsOneWidget);
    await tester.ensureVisible(find.text('Save notification'));
    await tester.tap(find.text('Save notification'));
    await tester.pumpAndSettle();
    final values = jsonDecode(requests.singleWhere((r) => r.method == 'POST').body);
    expect(values['repeatEveryDays'], 1);
    expect(values['repeatUntil'], isNotNull);
    expect(values['timeZone'], 'Asia/Almaty');
    expect(values['appointmentId'], isNull);
    expect(values['title'], 'Walk');
    expect(tester.takeException(), isNull);
  });

  test('marking a reminder read retains its appointment and series metadata', () {
    final notification = AppNotification.fromJson(
      row('one', appointment: appointmentId, series: 'series'),
    ).markedRead();
    expect(notification.seriesId, 'series');
    expect(notification.appointmentId, appointmentId);
    expect(notification.scheduledAt, isNotNull);
    expect(notification.read, isTrue);
  });
}
