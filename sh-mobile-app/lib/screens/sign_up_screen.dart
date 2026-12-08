import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../auth/auth.dart';
import '../widgets/birth_date_field.dart';
import '../widgets/common.dart';
import '../widgets/phone_field.dart';
import '../i18n/language.dart';

/// Creates the account, with the phone number and the date of birth, which tells whether the patient is under 18,
/// and signs in. Doctors sign up the same way and then register their license and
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
  String _phoneNumber = '';
  DateTime? _dateOfBirth;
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
        role: widget.asDoctor ? 'DOCTOR' : 'PATIENT',
        firstName: _firstName.text.trim(),
        lastName: _lastName.text.trim(),
        email: _email.text.trim(),
        password: _password.text,
        phoneNumber: _phoneNumber,
        dateOfBirth: _dateOfBirth!,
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
        appBar: AppBar(title: Text(t('Create an account')), actions: const [LanguageButton()]),
        body: Form(
          key: _form,
          child: AutofillGroup(
            child: PageBody(
              children: [
                SegmentedButton<bool>(
                  segments: [
                    ButtonSegment(value: false, label: Text(t('I am a patient'))),
                    ButtonSegment(value: true, label: Text(t('I am a specialist'))),
                  ],
                  selected: {widget.asDoctor},
                  showSelectedIcon: false,
                  onSelectionChanged: (selection) =>
                      context.pushReplacement(selection.first ? '/sign-up/doctor' : '/sign-up'),
                ),
                Hint(t('An account is either a patient or a specialist, and this cannot be changed later.')),
                if (widget.asDoctor)
                  Hint(t('After creating your account you add your license, specializations and working hours.')),
                TextFormField(
                  controller: _firstName,
                  decoration: InputDecoration(labelText: t('First name')),
                  maxLength: 100,
                  autofillHints: const [AutofillHints.givenName],
                  textCapitalization: TextCapitalization.words,
                  validator: (value) => _required(value, t('Enter your first name')),
                ),
                TextFormField(
                  controller: _lastName,
                  decoration: InputDecoration(labelText: t('Last name')),
                  maxLength: 100,
                  autofillHints: const [AutofillHints.familyName],
                  textCapitalization: TextCapitalization.words,
                  validator: (value) => _required(value, t('Enter your last name')),
                ),
                BirthDateField(onChanged: (value) => _dateOfBirth = value),
                PhoneField(
                  label: t('Phone number'),
                  initialValue: '',
                  required: true,
                  onChanged: (value) => _phoneNumber = value,
                ),
                TextFormField(
                  controller: _email,
                  decoration: InputDecoration(labelText: t('Email')),
                  keyboardType: TextInputType.emailAddress,
                  autofillHints: const [AutofillHints.email],
                  validator: (value) => _required(value, t('Enter your email')),
                ),
                TextFormField(
                  controller: _password,
                  decoration: InputDecoration(labelText: t('Password (at least 8 characters)')),
                  obscureText: true,
                  maxLength: 72,
                  autofillHints: const [AutofillHints.newPassword],
                  validator: (value) => value!.length < 8 ? t('Use at least 8 characters') : null,
                ),
                ErrorMessage(_error),
                FilledButton(
                  onPressed: _submitting ? null : _submit,
                  child: Text(_submitting ? t('Creating account…') : widget.asDoctor ? t('Continue') : t('Sign up')),
                ),
                TextButton(
                  onPressed: () => context.pushReplacement('/sign-in'),
                  child: Text(t('Already have an account? Sign in')),
                ),
              ],
            ),
          ),
        ),
      );
}
