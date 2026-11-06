import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../theme.dart';
import '../widgets/common.dart';

const _features = [
  (
    Icons.search,
    'Find the right specialist',
    'Browse doctors by specialization and see their practice, working hours and medical license.',
  ),
  (
    Icons.event_available,
    'Book in a few taps',
    "Pick a free slot from the doctor's week, then move or cancel it whenever plans change.",
  ),
  (
    Icons.local_hospital_outlined,
    'Visit trusted clinics',
    'See the clinics on Smart Health, their doctors and hours, and book a doctor at the clinic that suits you.',
  ),
  (
    Icons.star_outline,
    'Read honest reviews',
    'Patients rate doctors and clinics from 0 to 5 stars and share how their visits went.',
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
            const Row(
              children: [
                Icon(Icons.add_box_rounded, color: AppColors.primary, size: 32),
                SizedBox(width: 8),
                Text('Smart Health', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800)),
              ],
            ),
            ClipRRect(
              borderRadius: BorderRadius.circular(20),
              child: Image.asset('assets/images/doctor.jpeg',
                  semanticLabel: "A doctor listening to a patient's heart with a stethoscope"),
            ),
            Text.rich(
              TextSpan(children: [
                const TextSpan(text: 'Care from trusted doctors, '),
                TextSpan(text: 'on your schedule', style: TextStyle(color: AppColors.primary)),
              ]),
              style: text.headlineMedium!.copyWith(fontWeight: FontWeight.w800, color: Theme.of(context).colorScheme.onSurface),
            ),
            const Text(
              "Find a doctor who fits your needs, check their credentials and what other patients say, and book a "
              'visit in minutes.',
              style: TextStyle(color: AppColors.muted, fontSize: 16),
            ),
            FilledButton(onPressed: () => context.push('/sign-up'), child: const Text('Get started')),
            OutlinedButton(onPressed: () => context.push('/sign-in'), child: const Text('Sign in')),
            for (final (icon, title, description) in _features)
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
              title: 'Run a clinic?',
              subtitle: 'Register it, invite your doctors, and patients can book them at your clinic.',
              child: Padding(
                padding: const EdgeInsets.only(top: 8),
                child: FilledButton.tonal(onPressed: () => context.push('/sign-up'), child: const Text('Register a clinic')),
              ),
            ),
            TextButton(onPressed: () => context.push('/about'), child: const Text('About us · Help & Support')),
            SectionCard(
              title: 'Are you a doctor?',
              subtitle: 'Add your license and working hours, and patients can book with you.',
              child: Padding(
                padding: const EdgeInsets.only(top: 8),
                child: FilledButton.tonal(
                  onPressed: () => context.push('/sign-up/doctor'),
                  child: const Text('Join as a doctor'),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
