// Rules and list updates for the conversations with the assistant.

/** The longest question sh-chatbot-service accepts. */
export const MAX_QUESTION_LENGTH = 2000;

/** The question to send, trimmed, or null when there is nothing to send or it is too long. */
export function questionToSend(text) {
  const question = text.trim();
  return question && question.length <= MAX_QUESTION_LENGTH ? question : null;
}

/** The conversations with this one first, as the service lists them after a question; added when it is new. */
export function movedToTop(conversations, conversation) {
  return [conversation, ...conversations.filter((existing) => existing.id !== conversation.id)];
}

/**
 * The conversation after a question was answered: it gets the first question as its title, as the service gives
 * it, and the answer's time.
 */
export function afterAnswer(conversation, question, answer) {
  return {
    ...conversation,
    title: conversation.title ?? question.slice(0, 100),
    updatedAt: answer.createdAt,
  };
}
