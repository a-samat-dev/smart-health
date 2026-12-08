import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../theme.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

const _values = [
  ('Trusted specialists', 'Every specialist shows their license, and an administrator approves them before patients can book.'),
  ('Clinics and practices', 'Specialists see patients at their own practice and at the clinics they work at, each with its own hours.'),
  ('Your history in one place', 'Recommendations and documents from every visit stay in your medical history.'),
  ('Honest reviews', 'Patients rate specialists and clinics from 0 to 5 stars and say how their visits went.'),
];

/// What Smart Health is, and how to get help. Open to everyone.
class AboutScreen extends StatelessWidget {
  const AboutScreen({super.key});

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(t('About us'))),
        body: PageBody(
          children: [
            Text(t('Care from trusted specialists, on your schedule'), style: TextStyle(fontSize: 24, fontWeight: FontWeight.w800)),
            Text(
              t('Smart Health connects patients with specialists and clinics: find the right specialist, check their credentials and reviews, book a visit in minutes, and keep the record of every visit.'),
              style: TextStyle(color: AppColors.muted, fontSize: 16),
            ),
            for (final (title, text) in _values) SectionCard(title: t(title), child: Text(t(text))),
            SectionCard(
              title: t('Help & Support'),
              child: DetailsList([
                (t('Patients'), Text(t('Questions about a booking: open it in the calendar, or contact the specialist or clinic from their page.'))),
                (t('Specialists'), Text(t('Register from your profile; an administrator checks your license and approves you, usually within a day.'))),
                (t('Clinics'), Text(t('Register a clinic from the Clinics tab; once approved, invite specialists or accept their requests to join.'))),
                (
                  t('Email'),
                  InkWell(
                    onTap: () => launchUrl(Uri(scheme: 'mailto', path: 'support@smarthealth.example')),
                    child: Text('support@smarthealth.example',
                        style: TextStyle(color: Theme.of(context).colorScheme.primary, decoration: TextDecoration.underline)),
                  )
                ),
              ]),
            ),
          ],
        ),
      );
}
