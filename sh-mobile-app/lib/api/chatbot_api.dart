import '../models/conversation.dart';
import 'api_client.dart';

/// The signed-in patient's conversations with the assistant, which answers from their own medical history.
class ChatbotApi {
  static final _client = ApiClient.instance;

  static const _conversationsPath = '/chatbot-service/api/v1/conversations';

  /// Latest first.
  static Future<List<Conversation>> getConversations({int limit = 50}) async =>
      [
        for (final json in await _client.request('GET', withQuery(_conversationsPath, {'limit': limit})) as List)
          Conversation.fromJson(json as Map<String, dynamic>),
      ];

  /// The conversation's messages, oldest first.
  static Future<List<ChatMessage>> getMessages(String id) async => [
        for (final json in (await _client.request('GET', '$_conversationsPath/$id'))['messages'] as List)
          ChatMessage.fromJson(json as Map<String, dynamic>),
      ];

  static Future<Conversation> createConversation() async =>
      Conversation.fromJson(await _client.request('POST', _conversationsPath));

  /// Answers with the assistant's message once it has looked up what it needs, usually within seconds.
  static Future<ChatMessage> ask(String id, String content) async =>
      ChatMessage.fromJson(await _client.request('POST', '$_conversationsPath/$id/messages', body: {'content': content}));

  /// Also deletes everything the assistant remembers of it.
  static Future<void> deleteConversation(String id) => _client.request('DELETE', '$_conversationsPath/$id');
}
