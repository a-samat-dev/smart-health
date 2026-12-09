import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/models/conversation.dart';
import 'package:sh_mobile_app/api/token_storage.dart';
import 'package:sh_mobile_app/screens/assistant_screen.dart';
import 'package:sh_mobile_app/widgets/assistant.dart';

const _path = '/chatbot-service/api/v1/conversations';

void main() {
  final requests = <String>[];
  final conversations = <Map<String, Object?>>[];
  var failAnswers = false;

  http.Response json(Object? body, [int status = 200]) =>
      http.Response(jsonEncode(body), status, headers: {'content-type': 'application/json'});

  setUpAll(() {
    http.runWithClient(
      () => ApiClient.instance,
      () => MockClient((request) async {
        final path = request.url.path;
        requests.add('${request.method} $path');
        final now = DateTime.utc(2026, 12, 9, 10).toIso8601String();
        if (path == _path && request.method == 'GET') return json(conversations);
        if (path == _path && request.method == 'POST') {
          final conversation = {'id': 'c${conversations.length + 1}', 'title': null, 'createdAt': now, 'updatedAt': now};
          conversations.add(conversation);
          return json(conversation, 201);
        }
        if (path.endsWith('/messages')) {
          if (failAnswers) {
            return json({'status': 502, 'error': 'Bad Gateway', 'message': 'The assistant failed, please try again'}, 502);
          }
          final question = jsonDecode(request.body)['content'];
          return json({'role': 'assistant', 'content': 'You asked: $question', 'createdAt': now}, 201);
        }
        if (request.method == 'DELETE') {
          conversations.removeWhere((conversation) => path.endsWith('/${conversation['id']}'));
          return http.Response('', 204);
        }
        return json({'id': 'c1', 'title': 'Old', 'createdAt': now, 'updatedAt': now, 'messages': []});
      }),
    );
  });

  setUp(() {
    TokenStorage.instance.userId = 'user';
    AssistantController.instance.reset();
    requests.clear();
    conversations.clear();
    failAnswers = false;
  });

  // The assistant's button on a screen, opened.
  Future<void> pump(WidgetTester tester) async {
    await tester.pumpWidget(const MaterialApp(home: Scaffold(body: Text('A screen'), floatingActionButton: AssistantButton())));
    await tester.tap(find.byTooltip('Open the assistant'));
    await tester.pumpAndSettle();
  }

  testWidgets('asks the first question in a new conversation and shows the answer', (tester) async {
    await pump(tester);
    expect(find.text('What would you like to know about your health records?'), findsOneWidget);

    await tester.enterText(find.byType(TextField), '  When is my next appointment?  ');
    await tester.pump();
    await tester.tap(find.byTooltip('Send'));
    await tester.pumpAndSettle();

    expect(requests, ['GET $_path', 'POST $_path', 'POST $_path/c1/messages']);
    expect(find.widgetWithText(SelectableText, 'When is my next appointment?'), findsOneWidget);
    expect(find.text('You asked: When is my next appointment?'), findsOneWidget);
    expect(find.byTooltip('Delete conversation'), findsOneWidget);
  });

  testWidgets('opens over the screen and keeps the conversation after the sheet is closed', (tester) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'Hello');
    await tester.pump();
    await tester.tap(find.byTooltip('Send'));
    await tester.pumpAndSettle();

    Navigator.of(tester.element(find.byType(AssistantPanel))).pop();
    await tester.pumpAndSettle();
    expect(find.byType(AssistantPanel), findsNothing);
    expect(find.text('A screen'), findsOneWidget);

    await tester.tap(find.byTooltip('Open the assistant'));
    await tester.pumpAndSettle();
    expect(find.text('You asked: Hello'), findsOneWidget);
    expect(requests.where((request) => request == 'GET $_path'), hasLength(1));
  });

  testWidgets('the screen of its own shows the same chat, with its title only in the app bar', (tester) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'Hello');
    await tester.pump();
    await tester.tap(find.byTooltip('Send'));
    await tester.pumpAndSettle();

    // A new app, without the sheet opened above.
    await tester.pumpWidget(MaterialApp(key: UniqueKey(), home: const AssistantScreen()));
    await tester.pumpAndSettle();

    expect(find.text('You asked: Hello'), findsOneWidget);
    expect(find.text('Assistant'), findsOneWidget);
    expect(find.byTooltip('Open the assistant'), findsNothing);
  });

  testWidgets('puts a question that failed back into the box and shows why', (tester) async {
    failAnswers = true;
    await pump(tester);

    await tester.tap(find.text('Explain my latest test results.'));
    await tester.pumpAndSettle();

    expect(find.text('The assistant failed, please try again'), findsOneWidget);
    expect(find.widgetWithText(TextField, 'Explain my latest test results.'), findsOneWidget);
    expect(find.byType(SelectableText), findsNothing);
  });

  testWidgets('deletes the open conversation after asking to confirm', (tester) async {
    await pump(tester);
    await tester.enterText(find.byType(TextField), 'Hello');
    await tester.pump();
    await tester.tap(find.byTooltip('Send'));
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Delete conversation'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Delete'));
    await tester.pumpAndSettle();

    expect(requests.last, 'DELETE $_path/c1');
    expect(conversations, isEmpty);
    expect(find.text('What would you like to know about your health records?'), findsOneWidget);
  });

  test('sends a trimmed question, nothing blank or too long, and titles a conversation after its first one', () {
    expect(questionToSend('  Hi\n'), 'Hi');
    expect(questionToSend('  '), isNull);
    expect(questionToSend('x' * (maxQuestionLength + 1)), isNull);

    final answer = ChatMessage(fromUser: false, content: 'A', createdAt: DateTime(2026, 12, 9));
    final fresh = Conversation(id: 'c', title: null, updatedAt: DateTime(2026)).afterAnswer('q' * 150, answer);
    expect(fresh.title, 'q' * 100);
    expect(fresh.updatedAt, answer.createdAt);
    expect(Conversation(id: 'c', title: 'First', updatedAt: DateTime(2026)).afterAnswer('Second', answer).title, 'First');
  });
}
