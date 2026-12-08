import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';

import '../models/session.dart';
import 'api_error.dart';
import 'token_storage.dart';

/// The gateway's address: --dart-define=API_URL=..., or else the development machine. The Android emulator
/// reaches the machine at 10.0.2.2; the iOS simulator and the browser at localhost.
final String apiUrl = const String.fromEnvironment('API_URL').isNotEmpty
    ? const String.fromEnvironment('API_URL')
    : !kIsWeb && defaultTargetPlatform == TargetPlatform.android
        ? 'http://10.0.2.2:8080'
        : 'http://localhost:8080';

/// A file to upload as one part of a multipart request.
class FilePart {
  const FilePart(this.field, this.fileName, this.bytes, this.contentType);

  final String field;
  final String fileName;
  final Uint8List bytes;
  final String contentType;
}

/// Sends requests to sh-api-gateway. Requests with the access token refresh it once when the gateway
/// rejects it, because it expired after an hour, and are then sent again.
class ApiClient {
  ApiClient._();

  static final ApiClient instance = ApiClient._();

  final http.Client _http = http.Client();
  final TokenStorage _tokens = TokenStorage.instance;
  Future<void>? _refreshInFlight;

  /// Sends a request without an access token: for sign-up, sign-in, token refresh and public data.
  Future<dynamic> publicRequest(String method, String path, {Object? body}) async =>
      _parse(await _send(method, path, body: body));

  /// Sends a request with the access token and returns the JSON body, or null for 204.
  Future<dynamic> request(String method, String path,
          {Object? body, List<FilePart>? files, Map<String, Object?>? jsonParts, Map<String, String>? fields}) async =>
      _parse(await _authorized(() => _send(method, path,
          body: body, files: files, jsonParts: jsonParts, fields: fields, token: _tokens.accessToken)));

  /// Fetches a file with the access token, such as a license PDF or a profile picture.
  Future<Uint8List> download(String path) async {
    final response = await _authorized(() => _send('GET', path, token: _tokens.accessToken));
    if (response.statusCode >= 400) {
      _parse(response);
    }
    return response.bodyBytes;
  }

  Future<http.Response> _authorized(Future<http.Response> Function() send) async {
    final accessToken = _tokens.accessToken;
    var response = await send();
    if (response.statusCode == 401 && _tokens.hasTokens) {
      // Skip the refresh if another request already replaced the token while this one was in flight.
      if (_tokens.accessToken == accessToken) {
        await _refreshTokens();
      }
      response = await send();
    }
    return response;
  }

  /// Concurrent callers share one refresh, because each refresh token can be used only once.
  Future<void> _refreshTokens() => _refreshInFlight ??= _exchangeRefreshToken().whenComplete(() => _refreshInFlight = null);

  Future<void> _exchangeRefreshToken() async {
    final refreshToken = _tokens.refreshToken;
    try {
      final session = await publicRequest('POST', '/user-service/api/v1/sessions/${_tokens.sessionId}/tokens',
          body: {'refreshToken': refreshToken});
      await _tokens.save(Session.fromJson(session));
    } on ApiError catch (error) {
      // A rejected refresh token ends the session, which signs the user out. The tokens stay when the
      // server was only unreachable.
      if (error.status == 401 && _tokens.refreshToken == refreshToken) {
        await _tokens.clear();
      }
      rethrow;
    }
  }

  // A request with files is sent as multipart/form-data, with jsonParts as application/json parts and fields as
  // plain text fields beside them.
  Future<http.Response> _send(String method, String path,
      {Object? body, List<FilePart>? files, Map<String, Object?>? jsonParts, Map<String, String>? fields, String? token}) async {
    final uri = Uri.parse('$apiUrl$path');
    final headers = <String, String>{if (token != null) 'Authorization': 'Bearer $token'};
    try {
      if (files != null) {
        final request = http.MultipartRequest(method, uri)..headers.addAll(headers);
        if (fields != null) request.fields.addAll(fields);
        jsonParts?.forEach((name, value) => request.files.add(http.MultipartFile.fromBytes(
            name, utf8.encode(jsonEncode(value)), contentType: MediaType('application', 'json'))));
        for (final file in files) {
          request.files.add(http.MultipartFile.fromBytes(file.field, file.bytes,
              filename: file.fileName, contentType: MediaType.parse(file.contentType)));
        }
        return await http.Response.fromStream(await _http.send(request));
      }
      final request = http.Request(method, uri)..headers.addAll(headers);
      if (body != null) {
        request.headers['Content-Type'] = 'application/json';
        request.body = jsonEncode(body);
      }
      return await http.Response.fromStream(await _http.send(request));
    } on Exception {
      throw const ApiError(0, 'Cannot reach the server. Check your connection and try again.');
    }
  }

  dynamic _parse(http.Response response) {
    if (response.statusCode == 204) {
      return null;
    }
    Object? body;
    try {
      body = response.bodyBytes.isEmpty ? null : jsonDecode(utf8.decode(response.bodyBytes));
    } on FormatException {
      body = null;
    }
    if (response.statusCode >= 400) {
      final error = body is Map<String, dynamic> ? body : const <String, dynamic>{};
      throw ApiError(
        response.statusCode,
        error['message'] as String? ?? 'Request failed with status ${response.statusCode}',
        (error['details'] as List<dynamic>? ?? const []).cast<String>(),
      );
    }
    return body;
  }
}

/// Adds the parameters that have a value to the path as a query string.
String withQuery(String path, Map<String, Object?> params) {
  final query = {
    for (final entry in params.entries)
      if (entry.value != null && entry.value != '') entry.key: '${entry.value}',
  };
  return query.isEmpty ? path : '$path?${Uri(queryParameters: query).query}';
}
