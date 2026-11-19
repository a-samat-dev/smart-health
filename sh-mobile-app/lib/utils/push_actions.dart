import 'dart:convert';

/// A button on a push notification, as sh-notification-service sends it. One with a path sends that request
/// through the gateway, as the signed-in user; one without only dismisses the notification.
class PushAction {
  const PushAction(this.id, this.label, {this.method, this.path});

  final String id;
  final String label;
  final String? method;
  final String? path;

  bool get sendsRequest => method != null && path != null;
}

/// Android shows at most three buttons on a notification.
const maxPushActions = 3;

/// Notification taps can open a medical record, with authorization still enforced by its API.
String? notificationVisitPath(Object? link) =>
    link is String &&
        RegExp(r'^/visits/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$').hasMatch(link)
    ? link
    : null;

const _allowedMethods = {'POST', 'PUT', 'PATCH', 'DELETE'};

/// A path of one of the services behind the gateway, such as /notification-service/test/yes. The request carries
/// the user's access token, so a push must not be able to send it anywhere else: no other host, no scheme, no
/// query and no way out of the service's prefix.
final _allowedPath = RegExp(r'^/[a-z]+(-[a-z]+)*-service(/[A-Za-z0-9_\-.]+)+$');

bool isAllowedPushRequest(String method, String path) =>
    _allowedMethods.contains(method) && _allowedPath.hasMatch(path) && !path.split('/').contains('..');

/// Reads the buttons from a push's "actions" JSON. Anything malformed, and any button whose request is not
/// allowed, is left out, so a bad push shows fewer buttons rather than calling somewhere it should not.
List<PushAction> parsePushActions(String? json) {
  if (json == null || json.isEmpty) {
    return const [];
  }
  final Object? decoded;
  try {
    decoded = jsonDecode(json);
  } on FormatException {
    return const [];
  }
  if (decoded is! List) {
    return const [];
  }
  final actions = <PushAction>[];
  for (final item in decoded) {
    if (item is! Map || item['id'] is! String || item['label'] is! String) {
      continue;
    }
    final method = item['method'];
    final path = item['path'];
    if (method == null && path == null) {
      actions.add(PushAction(item['id'] as String, item['label'] as String));
    } else if (method is String && path is String && isAllowedPushRequest(method, path)) {
      actions.add(PushAction(item['id'] as String, item['label'] as String, method: method, path: path));
    }
  }
  return actions.take(maxPushActions).toList();
}
