import 'package:flutter/material.dart';

import '../api/chatbot_api.dart';
import '../api/token_storage.dart';
import '../i18n/language.dart';
import '../models/conversation.dart';
import '../theme.dart';
import '../utils/dates.dart';
import 'common.dart';

const _suggestions = [
  'What did the specialist recommend at my last visit?',
  'When is my next appointment?',
  'Explain my latest test results.',
];

/// The patient's chat with the assistant. It lives outside the sheet that shows it, so closing the sheet, even while
/// an answer is on its way, keeps the conversation; it starts over when another user signs in.
class AssistantController extends ChangeNotifier {
  AssistantController._();

  static final AssistantController instance = AssistantController._();

  String? _userId;
  List<Conversation>? conversations;
  Object? listError;
  Conversation? active;
  List<ChatMessage> messages = [];
  bool loadingMessages = false;
  bool sending = false;
  Object? error;

  /// Forgets everything; for another user and for tests.
  void reset() {
    _userId = null;
    conversations = null;
    listError = null;
    active = null;
    messages = [];
    loadingMessages = false;
    sending = false;
    error = null;
    notifyListeners();
  }

  /// Loads the conversations the first time the assistant opens for this user.
  Future<void> opened() async {
    final userId = TokenStorage.instance.userId;
    if (userId != _userId) {
      reset();
      _userId = userId;
    }
    if (conversations != null) return;
    listError = null;
    try {
      conversations = await ChatbotApi.getConversations();
    } catch (loadError) {
      listError = loadError;
    }
    notifyListeners();
  }

  void startNew() {
    if (sending) return;
    active = null;
    messages = [];
    error = null;
    notifyListeners();
  }

  Future<void> open(Conversation conversation) async {
    active = conversation;
    messages = [];
    error = null;
    loadingMessages = true;
    notifyListeners();
    try {
      final loaded = await ChatbotApi.getMessages(conversation.id);
      if (active?.id == conversation.id) messages = loaded;
    } catch (loadError) {
      error = loadError;
    } finally {
      loadingMessages = false;
      notifyListeners();
    }
  }

  /// Whether the question was sent and answered; when it was not, error says why.
  Future<bool> send(String text) async {
    final question = questionToSend(text);
    if (question == null || sending) return false;
    // The question shows at once; it is taken back if it could not be answered.
    final asked = ChatMessage(fromUser: true, content: question, createdAt: DateTime.now());
    sending = true;
    error = null;
    messages = [...messages, asked];
    notifyListeners();
    try {
      final conversation = active ?? await ChatbotApi.createConversation();
      active = conversation;
      final answer = await ChatbotApi.ask(conversation.id, question);
      final answered = conversation.afterAnswer(question, answer);
      messages = [...messages, answer];
      active = answered;
      conversations = [answered, ...?conversations?.where((existing) => existing.id != answered.id)];
      return true;
    } catch (sendError) {
      messages = messages.where((message) => message != asked).toList();
      error = sendError;
      return false;
    } finally {
      sending = false;
      notifyListeners();
    }
  }

  Future<void> deleteActive() async {
    final conversation = active!;
    try {
      await ChatbotApi.deleteConversation(conversation.id);
      conversations = conversations?.where((existing) => existing.id != conversation.id).toList();
      startNew();
    } catch (deleteError) {
      error = deleteError;
      notifyListeners();
    }
  }
}

/// The button that opens the assistant over the current screen, for patients.
class AssistantButton extends StatelessWidget {
  const AssistantButton({super.key});

  @override
  Widget build(BuildContext context) => FloatingActionButton(
        heroTag: 'assistant',
        tooltip: t('Open the assistant'),
        onPressed: () => showModalBottomSheet<void>(
          context: context,
          isScrollControlled: true,
          useSafeArea: true,
          showDragHandle: true,
          builder: (context) => FractionallySizedBox(heightFactor: 0.9, child: const AssistantPanel()),
        ),
        child: const Icon(Icons.chat_outlined),
      );
}

/// The chat: the open conversation or the list of past ones, and a box to ask in.
class AssistantPanel extends StatefulWidget {
  const AssistantPanel({super.key, this.showTitle = true});

  /// Off on the assistant's screen, whose app bar has the title.
  final bool showTitle;

  @override
  State<AssistantPanel> createState() => _AssistantPanelState();
}

class _AssistantPanelState extends State<AssistantPanel> {
  final _chat = AssistantController.instance;
  final _input = TextEditingController();
  final _scroll = ScrollController();
  bool _showingHistory = false;
  bool _confirmingDelete = false;
  bool _deleting = false;

  @override
  void initState() {
    super.initState();
    _input.addListener(() => setState(() {}));
    _chat.addListener(_scrollToEnd);
    _chat.opened();
    _scrollToEnd();
  }

  @override
  void dispose() {
    _chat.removeListener(_scrollToEnd);
    _input.dispose();
    _scroll.dispose();
    super.dispose();
  }

  void _scrollToEnd() => WidgetsBinding.instance.addPostFrameCallback((_) {
        if (_scroll.hasClients) _scroll.jumpTo(_scroll.position.maxScrollExtent);
      });

  Future<void> _send(String text) async {
    final question = questionToSend(text);
    if (question == null) return;
    _input.clear();
    setState(() => _confirmingDelete = false);
    if (!await _chat.send(question) && mounted) _input.text = question;
  }

  Future<void> _delete() async {
    setState(() => _deleting = true);
    await _chat.deleteActive();
    if (mounted) {
      setState(() {
        _deleting = false;
        _confirmingDelete = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
        listenable: _chat,
        builder: (context, _) => Column(
          children: [
            _header(context),
            if (_confirmingDelete)
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: ConfirmBox(
                  question: t('Delete this conversation? The assistant will forget it.'),
                  confirmLabel: t('Delete'),
                  busyLabel: t('Deleting…'),
                  cancelLabel: 'Cancel',
                  busy: _deleting,
                  onConfirm: _delete,
                  onCancel: () => setState(() => _confirmingDelete = false),
                ),
              ),
            Expanded(child: _showingHistory ? _history() : _messageList()),
            if (!_showingHistory) _inputArea(),
          ],
        ),
      );

  Widget _header(BuildContext context) => Padding(
        padding: EdgeInsets.fromLTRB(16, widget.showTitle ? 0 : 8, 8, 4),
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (widget.showTitle) Text(t('Assistant'), style: Theme.of(context).textTheme.titleMedium),
                  Text(
                    _showingHistory ? t('Conversations') : _chat.active?.title ?? t('New conversation'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: AppColors.muted, fontSize: 13),
                  ),
                ],
              ),
            ),
            IconButton(
              tooltip: t('Conversations'),
              isSelected: _showingHistory,
              icon: const Icon(Icons.history),
              onPressed: _chat.sending ? null : () => setState(() => _showingHistory = !_showingHistory),
            ),
            IconButton(
              tooltip: t('New conversation'),
              icon: const Icon(Icons.add_comment_outlined),
              onPressed: _chat.sending
                  ? null
                  : () {
                      _chat.startNew();
                      setState(() {
                        _showingHistory = false;
                        _confirmingDelete = false;
                      });
                    },
            ),
            if (_chat.active != null && !_showingHistory)
              IconButton(
                tooltip: t('Delete conversation'),
                icon: const Icon(Icons.delete_outline),
                onPressed: _chat.sending ? null : () => setState(() => _confirmingDelete = true),
              ),
          ],
        ),
      );

  Widget _history() {
    final conversations = _chat.conversations;
    return ListView(
      children: [
        if (_chat.listError != null) Padding(padding: const EdgeInsets.all(16), child: ErrorMessage(_chat.listError)),
        if (conversations == null && _chat.listError == null)
          Padding(padding: const EdgeInsets.all(16), child: Hint(t('Loading…'))),
        if (conversations?.isEmpty ?? false) Padding(padding: const EdgeInsets.all(16), child: Hint(t('No conversations yet.'))),
        for (final conversation in conversations ?? const <Conversation>[])
          ListTile(
            selected: conversation.id == _chat.active?.id,
            title: Text(conversation.title ?? t('New conversation'), maxLines: 1, overflow: TextOverflow.ellipsis),
            subtitle: Text(formatDateTime(conversation.updatedAt)),
            onTap: () {
              setState(() => _showingHistory = false);
              _chat.open(conversation);
            },
          ),
      ],
    );
  }

  Widget _messageList() {
    if (_chat.loadingMessages) {
      return Center(child: Hint(t('Loading…')));
    }
    if (_chat.messages.isEmpty) {
      return ListView(
        padding: const EdgeInsets.all(16),
        children: [
          EmptyState(
            t('What would you like to know about your health records?'),
            hint: t("Ask about your visits, specialists' recommendations, documents and appointments."),
            action: Wrap(
              alignment: WrapAlignment.center,
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final suggestion in _suggestions)
                  ActionChip(label: Text(t(suggestion)), onPressed: _chat.sending ? null : () => _send(t(suggestion))),
              ],
            ),
          ),
        ],
      );
    }
    return ListView(
      controller: _scroll,
      padding: const EdgeInsets.all(16),
      children: [
        for (final message in _chat.messages) _Bubble(message),
        if (_chat.sending)
          Align(
            alignment: Alignment.centerLeft,
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 8),
              child: Text(t('Looking through your records…'),
                  style: const TextStyle(color: AppColors.muted, fontStyle: FontStyle.italic)),
            ),
          ),
      ],
    );
  }

  Widget _inputArea() => Padding(
        // Above the keyboard when it is open.
        padding: EdgeInsets.fromLTRB(16, 0, 16, 8 + MediaQuery.viewInsetsOf(context).bottom),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            ErrorMessage(_chat.error),
            Row(
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Expanded(
                  child: TextField(
                    controller: _input,
                    minLines: 1,
                    maxLines: 5,
                    maxLength: maxQuestionLength,
                    textCapitalization: TextCapitalization.sentences,
                    decoration: InputDecoration(hintText: t('Ask a question…'), counterText: ''),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton.filled(
                  tooltip: t('Send'),
                  icon: const Icon(Icons.send),
                  onPressed: _chat.sending || questionToSend(_input.text) == null ? null : () => _send(_input.text),
                ),
              ],
            ),
            Hint(
              t('The assistant can make mistakes and does not diagnose or prescribe. Ask your specialist about diagnoses and treatment; in an emergency call 103 or 112.'),
              padding: const EdgeInsets.only(top: 6),
            ),
          ],
        ),
      );
}

class _Bubble extends StatelessWidget {
  const _Bubble(this.message);

  final ChatMessage message;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final fromUser = message.fromUser;
    return Align(
      alignment: fromUser ? Alignment.centerRight : Alignment.centerLeft,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: MediaQuery.sizeOf(context).width * 0.85),
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Column(
            crossAxisAlignment: fromUser ? CrossAxisAlignment.end : CrossAxisAlignment.start,
            children: [
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                decoration: BoxDecoration(
                  color: fromUser ? colors.primary : colors.surfaceContainerHighest,
                  borderRadius: BorderRadius.only(
                    topLeft: const Radius.circular(16),
                    topRight: const Radius.circular(16),
                    bottomLeft: Radius.circular(fromUser ? 16 : 4),
                    bottomRight: Radius.circular(fromUser ? 4 : 16),
                  ),
                ),
                child: SelectableText(message.content,
                    style: TextStyle(color: fromUser ? colors.onPrimary : colors.onSurface, height: 1.4)),
              ),
              const SizedBox(height: 2),
              Text(formatDateTime(message.createdAt), style: const TextStyle(color: AppColors.muted, fontSize: 11)),
            ],
          ),
        ),
      ),
    );
  }
}
