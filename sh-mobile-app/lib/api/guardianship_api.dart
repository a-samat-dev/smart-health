import '../models/guardianship.dart';
import 'api_client.dart';

/// Guardians of patients under 18. Such a patient finds an adult and asks them; once the adult accepts, they book
/// the dependent's appointments and see their medical history and notifications.
class GuardianshipApi {
  static final _client = ApiClient.instance;

  static const _guardianshipsPath = '/user-service/api/v1/guardianships';

  /// For patients under 18: adults with this exact email, or whose name starts with the query.
  static Future<List<Person>> findCandidates(String query) async =>
      (await _client.request('GET', withQuery('/user-service/api/v1/guardian-candidates', {'query': query})) as List<dynamic>)
          .map((item) => Person.fromJson(item as Map<String, dynamic>))
          .toList();

  /// Your guardians and dependents, with requests not answered yet.
  static Future<List<Guardianship>> getGuardianships() async =>
      (await _client.request('GET', _guardianshipsPath) as List<dynamic>)
          .map((item) => Guardianship.fromJson(item as Map<String, dynamic>))
          .toList();

  static Future<void> requestGuardian(String guardianId) =>
      _client.request('POST', _guardianshipsPath, body: {'guardianId': guardianId});

  static Future<void> accept(String id) => _client.request('PATCH', '$_guardianshipsPath/$id', body: {'status': 'ACCEPTED'});

  /// Declines or ends a guardianship, or withdraws your request.
  static Future<void> remove(String id) => _client.request('DELETE', '$_guardianshipsPath/$id');

  /// The dependents the user acts for: accepted guardianships where they are the guardian.
  static Future<List<Person>> getDependents(String userId) async => [
        for (final item in await getGuardianships())
          if (item.isAccepted && item.guardian.id == userId) item.dependent,
      ];
}
