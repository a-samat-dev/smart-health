import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { chatbotApi } from '../api/chatbotApi';
import { formatDateTime } from '../utils/dates';
import { MAX_QUESTION_LENGTH, afterAnswer, movedToTop, questionToSend } from '../utils/chat';
import { t } from '../i18n';
import ErrorMessage from './ErrorMessage';

const SUGGESTIONS = [
  'What did the specialist recommend at my last visit?',
  'When is my next appointment?',
  'Explain my latest test results.',
];

const ICONS = {
  chat: 'M4 5h16v11H9l-5 4zM8 9h8M8 12h5',
  history: 'M3 12a9 9 0 1 0 3-6.7M3 4v4h4M12 7v5l3 2',
  add: 'M12 5v14M5 12h14',
  trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13',
  close: 'M6 6l12 12M18 6L6 18',
};

export function AssistantIcon({ name }) {
  return <svg className="assistant-icon" viewBox="0 0 24 24" aria-hidden="true"><path d={ICONS[name]} /></svg>;
}

const AssistantContext = createContext(null);

/**
 * The patient's chat with the assistant, shared by the assistant page and the panel the button on every other page
 * opens, so both show the same conversation, and it stays while the patient moves between pages.
 */
export function AssistantProvider({ children }) {
  const [conversations, setConversations] = useState(null);
  const [listError, setListError] = useState(null);
  const [active, setActive] = useState(null);
  const [messages, setMessages] = useState([]);
  const [loadingMessages, setLoadingMessages] = useState(false);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(null);
  const loadStarted = useRef(false);

  /** Loads the conversations once, when the assistant is first shown, not on every page. */
  const loadConversations = useCallback(() => {
    if (loadStarted.current) return;
    loadStarted.current = true;
    chatbotApi.getConversations().then(setConversations).catch(setListError);
  }, []);

  const startNew = useCallback(() => {
    setActive(null);
    setMessages([]);
    setError(null);
  }, []);

  const openConversation = useCallback(async (conversation) => {
    setActive(conversation);
    setMessages([]);
    setError(null);
    setLoadingMessages(true);
    try {
      setMessages((await chatbotApi.getConversation(conversation.id)).messages);
    } catch (loadError) {
      setError(loadError);
    } finally {
      setLoadingMessages(false);
    }
  }, []);

  const send = useCallback(async (text) => {
    const question = questionToSend(text);
    if (!question || sending) return;
    setSending(true);
    setError(null);
    setDraft('');
    // The question shows at once; it is taken back if it could not be answered.
    const asked = { role: 'user', content: question, createdAt: new Date().toISOString() };
    setMessages((existing) => [...existing, asked]);
    try {
      const conversation = active ?? await chatbotApi.createConversation();
      setActive(conversation);
      const answer = await chatbotApi.ask(conversation.id, question);
      setMessages((existing) => [...existing, answer]);
      const answered = afterAnswer(conversation, question, answer);
      setActive(answered);
      setConversations((existing) => movedToTop(existing ?? [], answered));
    } catch (sendError) {
      setMessages((existing) => existing.filter((message) => message !== asked));
      setDraft(question);
      setError(sendError);
    } finally {
      setSending(false);
    }
  }, [active, sending]);

  /** Deletes the open conversation; true when it is gone. */
  const remove = useCallback(async () => {
    setError(null);
    try {
      await chatbotApi.deleteConversation(active.id);
      setConversations((existing) => existing?.filter((conversation) => conversation.id !== active.id) ?? existing);
      startNew();
      return true;
    } catch (deleteError) {
      setError(deleteError);
      return false;
    }
  }, [active, startNew]);

  const value = useMemo(() => ({
    conversations, listError, active, messages, loadingMessages, draft, setDraft, sending, error,
    loadConversations, startNew, openConversation, send, remove,
  }), [conversations, listError, active, messages, loadingMessages, draft, sending, error,
    loadConversations, startNew, openConversation, send, remove]);

  return <AssistantContext.Provider value={value}>{children}</AssistantContext.Provider>;
}

/**
 * The chat: its header with buttons, the open conversation or the past ones, and the box to ask in. In the panel
 * (onClose given) the past conversations replace the chat when shown; on the page (wide) they are always beside it.
 */
export default function AssistantChat({ wide = false, onClose }) {
  const chat = useContext(AssistantContext);
  const [showingHistory, setShowingHistory] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const endRef = useRef(null);
  const inputRef = useRef(null);
  const historyShown = wide || showingHistory;
  const chatShown = wide || !showingHistory;

  const { loadConversations } = chat;
  useEffect(() => loadConversations(), [loadConversations]);

  useEffect(() => {
    if (chatShown && !chat.sending) inputRef.current?.focus();
  }, [chatShown, chat.sending]);

  useEffect(() => {
    if (chatShown) endRef.current?.scrollIntoView?.({ block: 'end' });
  }, [chatShown, chat.messages, chat.sending]);

  function startNew() {
    chat.startNew();
    setShowingHistory(false);
    setConfirmingDelete(false);
  }

  function open(conversation) {
    setShowingHistory(false);
    setConfirmingDelete(false);
    chat.openConversation(conversation);
  }

  async function remove() {
    await chat.remove();
    setConfirmingDelete(false);
  }

  function send(text) {
    setConfirmingDelete(false);
    chat.send(text);
  }

  function onKeyDown(event) {
    // Enter sends; Shift+Enter starts a new line.
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      send(chat.draft);
    }
  }

  const history = (
    <nav className="assistant-body assistant-history" aria-label={t('Conversations')}>
      <ErrorMessage error={chat.listError} />
      {!chat.conversations && !chat.listError && <p className="hint">{t('Loading…')}</p>}
      {chat.conversations?.length === 0 && <p className="hint">{t('No conversations yet.')}</p>}
      {chat.conversations?.map((conversation) => (
        <button key={conversation.id} type="button" disabled={chat.sending}
                className={`assistant-history-item${conversation.id === chat.active?.id ? ' is-active' : ''}`}
                aria-current={conversation.id === chat.active?.id ? 'true' : undefined}
                onClick={() => open(conversation)}>
          <span className="assistant-history-title">{conversation.title ?? t('New conversation')}</span>
          <span className="assistant-time">{formatDateTime(conversation.updatedAt)}</span>
        </button>
      ))}
    </nav>
  );

  const conversation = (
    <div className="assistant-conversation">
      {confirmingDelete && (
        <div className="assistant-confirm" role="alert">
          <span>{t('Delete this conversation? The assistant will forget it.')}</span>
          <div className="actions">
            <button type="button" className="button button-danger" onClick={remove}>{t('Delete')}</button>
            <button type="button" className="button button-secondary" onClick={() => setConfirmingDelete(false)}>
              {t('Cancel')}
            </button>
          </div>
        </div>
      )}
      <div className="assistant-body assistant-messages" aria-live="polite">
        {chat.loadingMessages && <p className="hint">{t('Loading…')}</p>}
        {!chat.loadingMessages && chat.messages.length === 0 && (
          <div className="assistant-welcome">
            <p>{t('What would you like to know about your health records?')}</p>
            <p className="hint-flush">{t('Ask about your visits, specialists\' recommendations, documents and appointments.')}</p>
            <div className="chips assistant-suggestions">
              {SUGGESTIONS.map((suggestion) => (
                <button key={suggestion} type="button" className="chip" disabled={chat.sending}
                        onClick={() => send(t(suggestion))}>
                  {t(suggestion)}
                </button>
              ))}
            </div>
          </div>
        )}
        {chat.messages.map((message, index) => (
          <div key={`${index}-${message.createdAt}`} className={`assistant-message assistant-message-${message.role}`}>
            <p className="assistant-bubble">{message.content}</p>
            <span className="assistant-time">{formatDateTime(message.createdAt)}</span>
          </div>
        ))}
        {chat.sending && (
          <div className="assistant-message assistant-message-assistant">
            <p className="assistant-bubble assistant-thinking">{t('Looking through your records…')}</p>
          </div>
        )}
        <div ref={endRef} />
      </div>
      <footer className="assistant-footer">
        <ErrorMessage error={chat.error} />
        <form className="assistant-form" onSubmit={(event) => { event.preventDefault(); send(chat.draft); }}>
          <textarea ref={inputRef} className="field-input assistant-input" rows={2} value={chat.draft}
                    maxLength={MAX_QUESTION_LENGTH} aria-label={t('Your question')} placeholder={t('Ask a question…')}
                    onChange={(event) => chat.setDraft(event.target.value)} onKeyDown={onKeyDown} />
          <button type="submit" className="button" disabled={chat.sending || !questionToSend(chat.draft)}>{t('Send')}</button>
        </form>
        <p className="assistant-disclaimer">
          {t('The assistant can make mistakes and does not diagnose or prescribe. Ask your specialist about diagnoses and treatment; in an emergency call 103 or 112.')}
        </p>
      </footer>
    </div>
  );

  return (
    <div className={`assistant-chat${wide ? ' assistant-chat-wide' : ''}`}
         onKeyDown={(event) => onClose && event.key === 'Escape' && onClose()}>
      <header className="assistant-header">
        <div className="assistant-heading">
          {wide ? <h1>{t('Assistant')}</h1> : <strong>{t('Assistant')}</strong>}
          <span>{showingHistory ? t('Conversations') : (chat.active?.title ?? t('New conversation'))}</span>
        </div>
        {!wide && (
          <button type="button" className="icon-button" title={t('Conversations')} aria-label={t('Conversations')}
                  aria-pressed={showingHistory} disabled={chat.sending} onClick={() => setShowingHistory(!showingHistory)}>
            <AssistantIcon name="history" />
          </button>
        )}
        <button type="button" className="icon-button" title={t('New conversation')} aria-label={t('New conversation')}
                disabled={chat.sending} onClick={startNew}>
          <AssistantIcon name="add" />
        </button>
        {chat.active && chatShown && (
          <button type="button" className="icon-button" title={t('Delete conversation')}
                  aria-label={t('Delete conversation')} disabled={chat.sending} onClick={() => setConfirmingDelete(true)}>
            <AssistantIcon name="trash" />
          </button>
        )}
        {onClose && (
          <button type="button" className="icon-button" title={t('Close')} aria-label={t('Close')} onClick={onClose}>
            <AssistantIcon name="close" />
          </button>
        )}
      </header>
      <div className="assistant-columns">
        {historyShown && history}
        {chatShown && conversation}
      </div>
    </div>
  );
}
