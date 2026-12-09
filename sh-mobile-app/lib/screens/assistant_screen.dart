import 'package:flutter/material.dart';

import '../i18n/language.dart';
import '../widgets/assistant.dart';

/// The assistant on a screen of its own, from the menu. It is the same chat as the sheet the assistant's button on the
/// other screens opens, which this screen does not show.
class AssistantScreen extends StatelessWidget {
  const AssistantScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('Assistant'))),
        body: const SafeArea(child: AssistantPanel(showTitle: false)),
      );
}
