import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../api/api_client.dart';
import '../api/api_error.dart';
import '../api/doctor_api.dart';
import '../api/user_api.dart';
import '../auth/auth.dart';
import '../auth/current_user.dart';
import '../models/doctor.dart';
import '../models/user.dart';
import '../utils/dates.dart';
import '../utils/files.dart';
import '../utils/profile_pictures.dart';
import '../widgets/avatar.dart';
import '../widgets/birth_date_field.dart';
import '../widgets/common.dart';
import '../widgets/doctor_clinics.dart';
import '../widgets/file_viewer.dart';
import '../widgets/phone_field.dart';
import '../widgets/status_badge.dart';
import '../i18n/language.dart';

/// Your account, with editing, your picture, and your doctor profile or a way to become a doctor.
class ProfileScreen extends StatefulWidget {
  const ProfileScreen({super.key});

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  User? _profile;
  Object? _loadError;
  bool _editing = false;
  // Changes after every picture upload or removal, so the avatar loads the picture again.
  int _pictureVersion = 0;
  // Changes when the doctor profile may have changed, so it loads again.
  int _doctorVersion = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final profile = await UserApi.getProfile();
      if (mounted) {
        setState(() {
          _profile = profile;
          _loadError = null;
          _doctorVersion++;
        });
      }
    } catch (error) {
      if (mounted) {
        setState(() => _loadError = error);
      }
    }
  }

  void _pictureChanged(User profile) {
    forgetProfilePicture(profile.id);
    setState(() {
      _profile = profile;
      _pictureVersion++;
    });
  }

  Future<void> _openDoctorScreen(String path) async {
    await context.push(path);
    // Registering makes the account a doctor's; editing changes the doctor profile.
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    final profile = _profile;
    return Scaffold(
      appBar: AppBar(
        title: Text(_editing ? t('Edit profile') : t('Profile')),
        actions: [if (!_editing) TextButton(onPressed: Auth.signOut, child: Text(t('Sign out')))],
      ),
      body: profile == null
          ? Padding(
              padding: const EdgeInsets.all(16),
              child: _loadError == null ? Hint(t('Loading your profile…')) : ErrorMessage(_loadError),
            )
          : _editing
              ? _ProfileForm(
                  profile: profile,
                  onSaved: (updated) {
                    setState(() {
                      _profile = updated;
                      _editing = false;
                    });
                    // The menu shows the name too.
                    CurrentUser.instance.reload();
                  },
                  onCancel: () => setState(() => _editing = false),
                )
              : PageBody(
                  onRefresh: _load,
                  children: [
                    SectionCard(
                      title: '${profile.firstName} ${profile.lastName}',
                      action: OutlinedButton(onPressed: () => setState(() => _editing = true), child: Text(t('Edit'))),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          // Accounts made before both were required add them on their next save.
                          if (profile.phoneNumber == null || profile.dateOfBirth == null)
                            Padding(
                              padding: const EdgeInsets.only(bottom: 12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.stretch,
                                children: [
                                  Hint(t('Add your phone number and date of birth: they are required now.'), padding: EdgeInsets.zero),
                                  FilledButton(onPressed: () => setState(() => _editing = true), child: Text(t('Edit profile'))),
                                ],
                              ),
                            ),
                          _PictureEditor(key: ValueKey(_pictureVersion), profile: profile, onChanged: _pictureChanged),
                          const Divider(height: 24),
                          DetailsList([
                            (t('Email'), Text(profile.email)),
                            (t('Phone number'), profile.phoneNumber == null ? EmptyValue(t('Not set')) : Text(profile.phoneNumber!)),
                            (
                              t('Date of birth'),
                              profile.dateOfBirth == null ? EmptyValue(t('Not set')) : Text(formatDate(profile.dateOfBirth!))
                            ),
                            (
                              t('Account type'),
                              Text(profile.isAdmin
                                  ? t('Administrator')
                                  : [profile.isDoctor ? t('Specialist') : t('Patient'), if (profile.isClinicAdmin) t('Clinic admin')]
                                      .join(', '))
                            ),
                            (t('Member since'), Text(formatDate(profile.createdAt))),
                          ]),
                        ],
                      ),
                    ),
                    // An account is a patient's or a doctor's from sign-up, so patients have no doctor section.
                    if (profile.isAdmin)
                      SectionCard(
                        title: t('You are an administrator'),
                        subtitle: t('You manage the platform: you activate and deactivate specialists and clinics, manage any clinic and its specialists, and remove reviews.'),
                        child: Padding(
                          padding: const EdgeInsets.only(top: 8),
                          child: FilledButton(onPressed: () => context.go('/admin'), child: Text(t('Activation requests'))),
                        ),
                      )
                    else if (profile.isDoctor) ...[
                      _DoctorDetails(
                        key: ValueKey(_doctorVersion),
                        userId: profile.id,
                        onEdit: () => _openDoctorScreen('/profile/doctor-edit'),
                        onRegister: () => _openDoctorScreen('/profile/doctor-registration'),
                      ),
                      DoctorClinics(key: ValueKey('clinics$_doctorVersion')),
                    ],
                  ],
                ),
    );
  }
}

class _ProfileForm extends StatefulWidget {
  const _ProfileForm({required this.profile, required this.onSaved, required this.onCancel});

  final User profile;
  final ValueChanged<User> onSaved;
  final VoidCallback onCancel;

  @override
  State<_ProfileForm> createState() => _ProfileFormState();
}

class _ProfileFormState extends State<_ProfileForm> {
  final _form = GlobalKey<FormState>();
  late final _firstName = TextEditingController(text: widget.profile.firstName);
  late final _lastName = TextEditingController(text: widget.profile.lastName);
  late String _phoneNumber = widget.profile.phoneNumber ?? '';
  late DateTime? _dateOfBirth = widget.profile.dateOfBirth;
  Object? _error;
  bool _saving = false;

  // The API replaces every editable field; the phone number and the date of birth are required.
  Future<void> _save() async {
    if (!_form.currentState!.validate()) {
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      widget.onSaved(await UserApi.updateProfile(
        firstName: _firstName.text.trim(),
        lastName: _lastName.text.trim(),
        phoneNumber: _phoneNumber.trim(),
        dateOfBirth: _dateOfBirth!,
      ));
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _saving = false;
        });
      }
    }
  }

  @override
  void dispose() {
    _firstName.dispose();
    _lastName.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Form(
        key: _form,
        child: PageBody(
          children: [
            TextFormField(
              controller: _firstName,
              decoration: InputDecoration(labelText: t('First name')),
              maxLength: 100,
              validator: (value) => value!.trim().isEmpty ? t('Enter your first name') : null,
            ),
            TextFormField(
              controller: _lastName,
              decoration: InputDecoration(labelText: t('Last name')),
              maxLength: 100,
              validator: (value) => value!.trim().isEmpty ? t('Enter your last name') : null,
            ),
            PhoneField(
              label: t('Phone number'),
              initialValue: _phoneNumber,
              required: true,
              onChanged: (value) => _phoneNumber = value,
            ),
            BirthDateField(initialValue: _dateOfBirth, onChanged: (value) => _dateOfBirth = value),
            ErrorMessage(_error),
            FilledButton(onPressed: _saving ? null : _save, child: Text(_saving ? t('Saving…') : t('Save'))),
            OutlinedButton(onPressed: _saving ? null : widget.onCancel, child: Text(t('Cancel'))),
          ],
        ),
      );
}

/// Your picture, with buttons to upload a new one or remove it. Calls onChanged with your updated profile.
class _PictureEditor extends StatefulWidget {
  const _PictureEditor({super.key, required this.profile, required this.onChanged});

  final User profile;
  final ValueChanged<User> onChanged;

  @override
  State<_PictureEditor> createState() => _PictureEditorState();
}

class _PictureEditorState extends State<_PictureEditor> {
  bool _busy = false;
  Object? _error;

  Future<void> _change(Future<User?> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final updated = await action();
      if (updated != null) {
        widget.onChanged(updated);
      }
    } catch (error) {
      if (mounted) {
        setState(() => _error = error);
      }
    } finally {
      if (mounted) {
        setState(() => _busy = false);
      }
    }
  }

  // Choosing the picture comes first, so the button only says "Saving…" once there is something to save.
  Future<void> _upload() async {
    setState(() => _error = null);
    final FilePart? file;
    try {
      final source = ImagePicker().supportsImageSource(ImageSource.camera) ? await _chooseSource() : ImageSource.gallery;
      file = source == null ? null : await pickImage(field: 'file', source: source, maxBytes: 5 * 1024 * 1024);
    } catch (error) {
      if (mounted) {
        setState(() => _error = error);
      }
      return;
    }
    if (file != null && mounted) {
      await _change(() => UserApi.updateProfilePicture(file!));
    }
  }

  /// Asks whether to choose a photo or take one; null when the sheet is closed.
  Future<ImageSource?> _chooseSource() => showModalBottomSheet<ImageSource>(
        context: context,
        // Over the tab bar, like the system sheets.
        useRootNavigator: true,
        showDragHandle: true,
        builder: (context) => SafeArea(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ListTile(
                leading: const Icon(Icons.photo_library_outlined),
                title: Text(t('Choose from photos')),
                onTap: () => Navigator.pop(context, ImageSource.gallery),
              ),
              ListTile(
                leading: const Icon(Icons.photo_camera_outlined),
                title: Text(t('Take a photo')),
                onTap: () => Navigator.pop(context, ImageSource.camera),
              ),
            ],
          ),
        ),
      );

  Future<User?> _remove() async {
    await UserApi.deleteProfilePicture();
    return widget.profile.withoutPicture();
  }

  @override
  Widget build(BuildContext context) => Row(
        children: [
          Avatar(userId: widget.profile.id, name: '${widget.profile.firstName} ${widget.profile.lastName}', size: 80),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    OutlinedButton(
                      onPressed: _busy ? null : _upload,
                      child: Text(_busy ? t('Saving…') : widget.profile.hasProfilePicture ? t('Change picture') : t('Upload picture')),
                    ),
                    if (widget.profile.hasProfilePicture)
                      OutlinedButton(onPressed: _busy ? null : () => _change(_remove), child: Text(t('Remove'))),
                  ],
                ),
                Hint(t('JPEG, PNG or WebP, up to 5 MB. Everyone signed in can see it.')),
                ErrorMessage(_error),
              ],
            ),
          ),
        ],
      );
}

/// The signed-in doctor's own profile, with their license file.
class _DoctorDetails extends StatefulWidget {
  const _DoctorDetails({super.key, required this.userId, required this.onEdit, required this.onRegister});

  final String userId;
  final VoidCallback onEdit;
  final VoidCallback onRegister;

  @override
  State<_DoctorDetails> createState() => _DoctorDetailsState();
}

class _DoctorDetailsState extends State<_DoctorDetails> {
  late final Future<Doctor> _doctor = DoctorApi.getDoctor(widget.userId);

  @override
  Widget build(BuildContext context) => SectionCard(
        title: t('Specialist profile'),
        action: OutlinedButton(onPressed: widget.onEdit, child: Text(t('Edit'))),
        child: FutureBuilder<Doctor>(
          future: _doctor,
          builder: (context, snapshot) {
            // A doctor account that has not added its license and working hours yet has no doctor profile.
            if (snapshot.error case ApiError(status: 404)) {
              return Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Hint(t('Add your license and working hours so patients can book appointments with you.')),
                  FilledButton(onPressed: widget.onRegister, child: Text(t('Finish your specialist registration'))),
                ],
              );
            }
            if (snapshot.hasError) {
              return ErrorMessage(snapshot.error);
            }
            final doctor = snapshot.data;
            if (doctor == null) {
              return Hint(t('Loading your specialist profile…'));
            }
            final workingDays = daysOfWeek.where((day) => !doctor.daysOff.contains(day)).map(formatDayOfWeek);
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (doctor.status != 'ACTIVE') ...[
                  Align(alignment: Alignment.centerLeft, child: StatusBadge(doctor.status)),
                  Hint(doctor.status == 'PENDING'
                      ? t('An administrator is checking your license. Patients can find and book you once it is approved.')
                      : t('Your profile was deactivated: patients cannot find or book you. Contact support to find out why.')),
                ],
                Wrap(spacing: 6, runSpacing: 6, children: [for (final s in doctor.specializations) Tag(t(s.name))]),
                const SizedBox(height: 8),
                DetailsList([
                  (
                    t('License number'),
                    Wrap(
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Text(doctor.licenseNumber),
                        TextButton(
                          onPressed: () => openFile(context,
                              load: () => DoctorApi.getLicenseFile(doctor.userId),
                              fileName: 'license-${doctor.licenseNumber}.pdf',
                              contentType: 'application/pdf'),
                          child: Text(t('View license')),
                        ),
                      ],
                    )
                  ),
                  (
                    t('Practice'),
                    Text('${doctor.address.street} ${doctor.address.houseNumber}, ${doctor.address.city}, ${doctor.address.country}')
                  ),
                  (t('Contact'), Text('${doctor.contactEmail}\n${doctor.contactPhone}')),
                  (t('Working hours'), Text('${doctor.workStart} – ${doctor.workEnd} (${doctor.timeZone})')),
                  (t('Working days'), Text(workingDays.join(', '))),
                ]),
              ],
            );
          },
        ),
      );
}

