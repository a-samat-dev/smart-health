import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/screens/notifications_screen.dart';

void main() {
  testWidgets('opens with Unread selected and still allows switching to All', (tester) async {
    final requests = <Uri>[];
    http.runWithClient(() => ApiClient.instance, () => MockClient((request) async {
      requests.add(request.url);
      return http.Response(jsonEncode({
        'items': [], 'page': 0, 'totalPages': 0, 'unreadCount': 0,
      }), 200, headers: {'content-type': 'application/json'});
    }));

    await tester.pumpWidget(const MaterialApp(home: NotificationsScreen()));
    await tester.pumpAndSettle();

    expect(requests.single.queryParameters['unread'], 'true');
    expect(tester.widget<SegmentedButton<bool>>(find.byType(SegmentedButton<bool>)).selected, {true});
    expect(find.text('Nothing unread.'), findsOneWidget);

    await tester.tap(find.text('All'));
    await tester.pumpAndSettle();

    expect(requests.last.queryParameters['unread'], 'false');
    expect(tester.widget<SegmentedButton<bool>>(find.byType(SegmentedButton<bool>)).selected, {false});
    expect(find.text('No notifications yet.'), findsOneWidget);
  });
}
