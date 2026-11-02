/// A signed-in session, as the sessions API returns it.
class Session {
  const Session({required this.id, required this.userId, required this.accessToken, required this.refreshToken});

  factory Session.fromJson(Map<String, dynamic> json) => Session(
        id: json['id'] as String,
        userId: json['userId'] as String,
        accessToken: json['accessToken'] as String,
        refreshToken: json['refreshToken'] as String,
      );

  final String id;
  final String userId;
  final String accessToken;
  final String refreshToken;
}
