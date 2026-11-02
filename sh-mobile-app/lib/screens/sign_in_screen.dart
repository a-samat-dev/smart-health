import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../auth/auth.dart';
import '../widgets/common.dart';

class SignInScreen extends StatefulWidget {
  const SignInScreen({super.key});

  @override
  State<SignInScreen> createState() => _SignInScreenState();
}

class _SignInScreenState extends State<SignInScreen> {
  final _form = GlobalKey<FormState>();
  final _email = TextEditingController();
  final _password = TextEditingController();
  Object? _error;
  bool _submitting = false;

  // On success the router moves the user on, so this screen only has to handle failures.
  Future<void> _submit() async {
    if (!_form.currentState!.validate()) {
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      await Auth.signIn(_email.text.trim(), _password.text);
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
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Sign in')),
        body: Form(
          key: _form,
          child: AutofillGroup(
            child: PageBody(
              children: [
                TextFormField(
                  controller: _email,
                  decoration: const InputDecoration(labelText: 'Email'),
                  keyboardType: TextInputType.emailAddress,
                  autofillHints: const [AutofillHints.email],
                  textInputAction: TextInputAction.next,
                  validator: (value) => value!.trim().isEmpty ? 'Enter your email' : null,
                ),
                TextFormField(
                  controller: _password,
                  decoration: const InputDecoration(labelText: 'Password'),
                  obscureText: true,
                  autofillHints: const [AutofillHints.password],
                  onFieldSubmitted: (_) => _submit(),
                  validator: (value) => value!.isEmpty ? 'Enter your password' : null,
                ),
                ErrorMessage(_error),
                FilledButton(onPressed: _submitting ? null : _submit, child: Text(_submitting ? 'Signing in…' : 'Sign in')),
                TextButton(onPressed: () => context.pushReplacement('/sign-up'), child: const Text('No account yet? Sign up')),
              ],
            ),
          ),
        ),
      );
}
