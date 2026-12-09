/// The longest question sh-chatbot-service accepts.
const maxQuestionLength = 2000;

/// The question to send, trimmed, or null when there is nothing to send or it is too long.
String? questionToSend(String text) {
  final question = text.trim();
  return question.isNotEmpty && question.length <= maxQuestionLength ? question : null;
}

/// A patient's conversation with the assistant.
class Conversation {
  const Conversation({required this.id, required this.title, required this.updatedAt});

  factory Conversation.fromJson(Map<String, dynamic> json) => Conversation(
        id: json['id'] as String,
        title: json['title'] as String?,
        updatedAt: DateTime.parse(json['updatedAt'] as String).toLocal(),
      );

  final String id;

  /// The first question; null before one was asked.
  final String? title;
  final DateTime updatedAt;

  /// The conversation once a question was answered: titled after its first question, as the service does.
  Conversation afterAnswer(String question, ChatMessage answer) => Conversation(
        id: id,
        title: title ?? (question.length > 100 ? question.substring(0, 100) : question),
        updatedAt: answer.createdAt,
      );
}

/// A question the user asked or the assistant's answer.
class ChatMessage {
  const ChatMessage({required this.fromUser, required this.content, required this.createdAt});

  factory ChatMessage.fromJson(Map<String, dynamic> json) => ChatMessage(
        fromUser: json['role'] == 'user',
        content: json['content'] as String,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final bool fromUser;
  final String content;
  final DateTime createdAt;
}
