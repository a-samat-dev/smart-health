import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/api/notification_api.dart';
import 'package:sh_mobile_app/models/medical_record.dart';
import 'package:sh_mobile_app/utils/time_zones.dart';
import 'package:sh_mobile_app/widgets/medical_record_analysis.dart';

void main() {
  final requests = <http.Request>[];
  Map<String, Object?>? analysis;

  setUpAll(() {
    http.runWithClient(
      () => ApiClient.instance,
      () => MockClient((request) async {
        requests.add(request);
        if (request.method == 'POST') analysis = {'status': 'REQUESTED', 'recommendation': null};
        return http.Response(
          jsonEncode(analysis ?? {}),
          analysis == null ? 404 : 200,
          headers: {'content-type': 'application/json; charset=utf-8'},
        );
      }),
    );
  });

  setUp(() {
    requests.clear();
    analysis = null;
    deviceTimeZone = 'Asia/Almaty';
  });

  tearDown(() => deviceTimeZone = 'UTC');

  Future<void> open(WidgetTester tester, {bool isPatient = true, String? aiRecommendation}) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: MedicalRecordAnalysisView(
            appointmentId: 'visit-123',
            record: MedicalRecord(
              recommendation: 'Walk every evening.',
              documents: const [],
              aiRecommendation: aiRecommendation,
            ),
            isPatient: isPatient,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('Yes requests analysis with the patient time zone and shows the completed result', (tester) async {
    await open(tester);
    expect(find.text('Yes'), findsOneWidget);
    expect(find.text('No'), findsOneWidget);

    await tester.tap(find.text('Yes'));
    await tester.pumpAndSettle();
    final sent = requests.singleWhere((request) => request.method == 'POST');
    expect(sent.url.path, '/medical-record-service/api/v1/appointments/visit-123/medical-record/analysis');
    expect(jsonDecode(sent.body), {'timeZone': 'Asia/Almaty'});
    expect(find.text('Analyzing the recommendation. We will notify you when it is ready.'), findsOneWidget);

    analysis = {'status': 'COMPLETED', 'recommendation': 'Follow the doctor’s evening walk instruction.'};
    await tester.pump(const Duration(seconds: 5));
    await tester.pumpAndSettle();
    expect(requests.map((request) => request.method), ['GET', 'POST', 'GET']);
    expect(find.text('Follow the doctor’s evening walk instruction.'), findsOneWidget);
    expect(find.text('Yes'), findsNothing);
  });

  testWidgets('No dismisses the offer without sending any analysis request', (tester) async {
    await open(tester);
    await tester.tap(find.text('No'));
    await tester.pumpAndSettle();
    expect(requests.where((request) => request.method == 'POST'), isEmpty);
    expect(find.text('Yes'), findsNothing);
  });

  testWidgets('the doctor can read AI text but cannot request the analysis', (tester) async {
    await open(tester, isPatient: false, aiRecommendation: 'Walk as advised.');
    expect(find.text('Walk as advised.'), findsOneWidget);
    expect(find.text('Yes'), findsNothing);
  });

  test('the push Yes action also uses the medical-record API and supplies the device time zone', () async {
    await NotificationApi.sendPushAction(
      'POST',
      '/medical-record-service/api/v1/appointments/visit-123/medical-record/analysis',
    );
    expect(requests, hasLength(1));
    expect(jsonDecode(requests.single.body), {'timeZone': 'Asia/Almaty'});
  });

  test('AI text survives document-only changes to the local model', () {
    final record = MedicalRecord.fromJson({
      'recommendation': 'Walk.',
      'aiRecommendation': 'Walk as advised.',
      'documents': [],
    });
    expect(record.withDocuments([]).aiRecommendation, 'Walk as advised.');
  });
}
