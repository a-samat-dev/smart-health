import 'package:flutter/material.dart';

import '../api/token_storage.dart';
import '../theme.dart';

/// The id of the signed-in user, to tell whether they are an appointment's patient or its doctor.
String? get currentUserId => TokenStorage.instance.userId;

/// Appointments the user booked are blue; those booked with them, as a doctor, are purple.
Color roleColor(bool asPatient) => asPatient ? AppColors.primary : AppColors.doctor;

Color roleSoftColor(bool asPatient) => asPatient ? AppColors.primarySoft : AppColors.doctorSoft;
