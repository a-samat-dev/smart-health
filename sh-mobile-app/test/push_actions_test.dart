import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/utils/push_actions.dart';

void main() {
  test('notification links only open a visit inside the app', () {
    const path = '/visits/12345678-1234-1234-1234-123456789abc';
    expect(notificationVisitPath(path), path);
    expect(notificationVisitPath('https://evil.example$path'), isNull);
    expect(notificationVisitPath('/visits/../profile'), isNull);
    expect(notificationVisitPath(null), isNull);
  });
  test('reads the buttons the server sends', () {
    final actions = parsePushActions('''
        [{"id":"yes","label":"Yes","method":"POST","path":"/notification-service/test/yes"},
         {"id":"no","label":"No"}]''');

    expect(actions.map((a) => a.label), ['Yes', 'No']);
    expect(actions[0].sendsRequest, isTrue);
    expect(actions[0].path, '/notification-service/test/yes');
    expect(actions[1].sendsRequest, isFalse);
  });

  test('a push without buttons, or with broken ones, shows none', () {
    expect(parsePushActions(null), isEmpty);
    expect(parsePushActions(''), isEmpty);
    expect(parsePushActions('not json'), isEmpty);
    expect(parsePushActions('{"id":"yes"}'), isEmpty);
    expect(parsePushActions('[{"id":"yes"}]'), isEmpty);
  });

  test('only requests to the services behind the gateway are allowed', () {
    expect(isAllowedPushRequest('POST', '/notification-service/test/yes'), isTrue);
    expect(isAllowedPushRequest('PATCH', '/appointment-service/api/v1/appointments/42'), isTrue);

    expect(isAllowedPushRequest('POST', 'https://evil.example/steal'), isFalse);
    expect(isAllowedPushRequest('POST', '//evil.example/steal'), isFalse);
    expect(isAllowedPushRequest('POST', '/notification-service/../user-service/x'), isFalse);
    expect(isAllowedPushRequest('POST', '/notification-service/test?to=x'), isFalse);
    expect(isAllowedPushRequest('POST', '/actuator/health'), isFalse);
    expect(isAllowedPushRequest('POST', '/notification-service'), isFalse);
    expect(isAllowedPushRequest('GET', '/notification-service/test/yes'), isFalse);
  });

  test('a button whose request is not allowed is left out, and at most three are shown', () {
    final actions = parsePushActions('''
        [{"id":"a","label":"A","method":"POST","path":"https://evil.example"},
         {"id":"b","label":"B"}, {"id":"c","label":"C"}, {"id":"d","label":"D"}, {"id":"e","label":"E"}]''');

    expect(actions.map((a) => a.id), ['b', 'c', 'd']);
  });
}
