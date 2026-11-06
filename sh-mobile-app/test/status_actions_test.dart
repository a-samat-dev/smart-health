import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/widgets/status_actions.dart';

Widget _onScreen(Widget child) => MaterialApp(home: Scaffold(body: child));

void main() {
  testWidgets('a new doctor or clinic is activated or rejected', (tester) async {
    final saved = <String>[];
    await tester.pumpWidget(_onScreen(StatusActions(status: 'PENDING', onSetStatus: (status) async => saved.add(status))));

    expect(find.text('Activate'), findsOneWidget);
    await tester.tap(find.text('Reject'));
    await tester.pump();

    expect(saved, ['INACTIVE']);
  });

  testWidgets('an active one is deactivated, and a deactivated one reactivated', (tester) async {
    await tester.pumpWidget(_onScreen(StatusActions(status: 'ACTIVE', onSetStatus: (_) async {})));

    expect(find.text('Deactivate'), findsOneWidget);
    expect(find.text('Activate'), findsNothing);

    await tester.pumpWidget(_onScreen(StatusActions(status: 'INACTIVE', onSetStatus: (_) async {})));

    expect(find.text('Reactivate'), findsOneWidget);
    expect(find.text('Deactivate'), findsNothing);
  });

  testWidgets('shows why the change failed', (tester) async {
    await tester.pumpWidget(
        _onScreen(StatusActions(status: 'PENDING', onSetStatus: (_) async => throw Exception('Access denied'))));

    await tester.tap(find.text('Activate'));
    await tester.pump();

    expect(find.text('Exception: Access denied'), findsOneWidget);
  });
}
