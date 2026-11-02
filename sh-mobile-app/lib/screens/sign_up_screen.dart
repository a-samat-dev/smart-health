import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../auth/auth.dart';
import '../widgets/common.dart';

/// Creates the account and signs in. Doctors sign up the same way and then register their license and
/// practice, which is where the router sends them after /sign-up/doctor.
class SignUpScreen extends StatefulWidget {
  const SignUpScreen({super.key, this.asDoctor = false});

  final bool asDoctor;

  @override
  State<SignUpScreen> createState() => _SignUpScreenState();
}

class _SignUpScreenState extends State<SignUpScreen> {
  final _form = GlobalKey<FormState>();
  final _firstName = TextEditingController();
  final _lastName = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  Object? _error;
  bool _submitting = false;

  Future<void> _submit() async {
    if (!_form.currentState!.validate()) {
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await Auth.signUp(
        firstName: _firstName.text.trim(),
        lastName: _lastName.text.trim(),
        email: _email.text.trim(),
        password: _password.text,
      );
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _submitting = false;
        });
      }
    }
  }

  @override
  void dispose() {
    for (final controller in [_firstName, _lastName, _email, _password]) {
      controller.dispose();
    }
    super.dispose();
  }

  String? _required(String? value, String message) => value!.trim().isEmpty ? message : null;

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Create an account')),
        body: Form(
          key: _form,
          child: AutofillGroup(
            child: PageBody(
              children: [
                SegmentedButton<bool>(
                  segments: const [
                    ButtonSegment(value: false, label: Text('I am a patient')),
                    ButtonSegment(value: true, label: Text('I am a doctor')),
                  ],
                  selected: {widget.asDoctor},
                  showSelectedIcon: false,
                  onSelectionChanged: (selection) =>
                      context.pushReplacement(selection.first ? '/sign-up/doctor' : '/sign-up'),
                ),
                if (widget.asDoctor)
                  const Hint('After creating your account you add your license, specializations and working hours.'),
                TextFormField(
                  controller: _firstName,
                  decoration: const InputDecoration(labelText: 'First name'),
                  maxLength: 100,
                  autofillHints: const [AutofillHints.givenName],
                  textCapitalization: TextCapitalization.words,
                  validator: (value) => _required(value, 'Enter your first name'),
                ),
                TextFormField(
                  controller: _lastName,
                  decoration: const InputDecoration(labelText: 'Last name'),
                  maxLength: 100,
                  autofillHints: const [AutofillHints.familyName],
                  textCapitalization: TextCapitalization.words,
                  validator: (value) => _required(value, 'Enter your last name'),
                ),
                TextFormField(
                  controller: _email,
                  decoration: const InputDecoration(labelText: 'Email'),
                  keyboardType: TextInputType.emailAddress,
                  autofillHints: const [AutofillHints.email],
                  validator: (value) => _required(value, 'Enter your email'),
                ),
                TextFormField(
                  controller: _password,
                  decoration: const InputDecoration(labelText: 'Password (at least 8 characters)'),
                  obscureText: true,
                  maxLength: 72,
                  autofillHints: const [AutofillHints.newPassword],
                  validator: (value) => value!.length < 8 ? 'Use at least 8 characters' : null,
                ),
                ErrorMessage(_error),
                FilledButton(
                  onPressed: _submitting ? null : _submit,
                  child: Text(_submitting ? 'Creating account…' : widget.asDoctor ? 'Continue' : 'Sign up'),
                ),
                TextButton(
                  onPressed: () => context.pushReplacement('/sign-in'),
                  child: const Text('Already have an account? Sign in'),
                ),
              ],
            ),
          ),
        ),
      );
}
