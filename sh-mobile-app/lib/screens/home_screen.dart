import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../theme.dart';
import '../widgets/common.dart';
import '../i18n/language.dart';

const _features = [
  (
    Icons.search,
    'Find the right specialist',
    'Browse specialists by specialization and see their practice, working hours and medical license.',
  ),
  (
    Icons.event_available,
    'Book in a few taps',
    "Pick a free slot from the specialist's week, then move or cancel it whenever plans change.",
  ),
  (
    Icons.local_hospital_outlined,
    'Visit trusted clinics',
    'See the clinics on Smart Health, their specialists and hours, and book a specialist at the clinic that suits you.',
  ),
  (
    Icons.star_outline,
    'Read honest reviews',
    'Patients rate specialists and clinics from 0 to 5 stars and share how their visits went.',
  ),
];

/// The welcome screen for guests. Signed-in users go straight to their appointments.
class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Scaffold(
      body: SafeArea(
        child: PageBody(
          children: [
            Row(
              children: [
                Icon(Icons.add_box_rounded, color: AppColors.primary, size: 32),
                SizedBox(width: 8),
                Text(t('Smart Health'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
                const Spacer(),
                const LanguageButton(),
              ],
            ),
            ClipRRect(
              borderRadius: BorderRadius.circular(20),
              child: Image.asset('assets/images/doctor.jpeg',
                  semanticLabel: t("A specialist listening to a patient's heart with a stethoscope")),
            ),
            Text.rich(
              TextSpan(children: [
                TextSpan(text: t('Care from trusted specialists, ')),
                TextSpan(text: t('on your schedule'), style: TextStyle(color: AppColors.primary)),
              ]),
              style: text.headlineMedium!.copyWith(fontWeight: FontWeight.w800, color: Theme.of(context).colorScheme.onSurface),
            ),
            Text(
              t('Find a specialist who fits your needs, check their credentials and what other patients say, and book a visit in minutes.'),
              style: TextStyle(color: AppColors.muted, fontSize: 16),
            ),
            FilledButton(onPressed: () => context.push('/sign-up'), child: Text(t('Get started'))),
            OutlinedButton(onPressed: () => context.push('/sign-in'), child: Text(t('Sign in'))),
            for (final (icon, title, description) in [for (final (i, a, b) in _features) (i, t(a), t(b))])
              SectionCard(
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    CircleAvatar(
                      backgroundColor: AppColors.primarySoft,
                      child: Icon(icon, color: AppColors.primary),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(title, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                          Hint(description, padding: const EdgeInsets.only(top: 4)),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            SectionCard(
              title: t('Run a clinic?'),
              subtitle: t('Register it, invite your specialists, and patients can book them at your clinic.'),
              child: Padding(
                padding: const EdgeInsets.only(top: 8),
                child: FilledButton.tonal(onPressed: () => context.push('/sign-up'), child: Text(t('Register a clinic'))),
              ),
            ),
            TextButton(onPressed: () => context.push('/about'), child: Text(t('About us · Help & Support'))),
            SectionCard(
              title: t('Are you a specialist?'),
              subtitle: t('Add your license and working hours, and patients can book with you.'),
              child: Padding(
                padding: const EdgeInsets.only(top: 8),
                child: FilledButton.tonal(
                  onPressed: () => context.push('/sign-up/doctor'),
                  child: Text(t('Join as a specialist')),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
