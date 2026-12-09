import { authRequest, withQuery } from './client';

const CONVERSATIONS_PATH = '/chatbot-service/api/v1/conversations';

/** The signed-in patient's conversations with the assistant, which answers from their own medical history. */
export const chatbotApi = {
  /** Latest first: { id, title, createdAt, updatedAt }; the title is the first question, null before one. */
  getConversations: (limit = 50) => authRequest(withQuery(CONVERSATIONS_PATH, { limit })),

  /** The conversation with its messages, oldest first: { role: 'user' | 'assistant', content, createdAt }. */
  getConversation: (id) => authRequest(`${CONVERSATIONS_PATH}/${id}`),

  createConversation: () => authRequest(CONVERSATIONS_PATH, { method: 'POST' }),

  /** Answers with the assistant's message once it has looked up what it needs, usually within seconds. */
  ask: (id, content) => authRequest(`${CONVERSATIONS_PATH}/${id}/messages`, { method: 'POST', body: { content } }),

  /** Also deletes everything the assistant remembers of it. */
  deleteConversation: (id) => authRequest(`${CONVERSATIONS_PATH}/${id}`, { method: 'DELETE' }),
};
