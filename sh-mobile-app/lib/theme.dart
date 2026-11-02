import 'package:flutter/material.dart';

/// The web app's colors, so both apps look like one product.
class AppColors {
  static const background = Color(0xFFF3F6FB);
  static const surface = Color(0xFFFFFFFF);
  static const text = Color(0xFF142033);
  static const muted = Color(0xFF5B6B82);
  static const border = Color(0xFFDFE6F0);
  static const primary = Color(0xFF1F63D6);
  static const primarySoft = Color(0xFFE8F0FD);
  static const accent = Color(0xFF129D8F);
  static const accentSoft = Color(0xFFE0F5F2);
  static const errorBackground = Color(0xFFFDECEA);
  static const errorText = Color(0xFFA8281A);
  static const doctor = Color(0xFF5146C8);
  static const doctorSoft = Color(0xFFEBE9FB);
  static const taken = Color(0xFFEEF2F7);
  static const current = Color(0xFFB26B00);
  static const currentSoft = Color(0xFFFFF3DF);
  static const now = Color(0xFFD93025);
}

ThemeData buildTheme() {
  final scheme = ColorScheme.fromSeed(
    seedColor: AppColors.primary,
    primary: AppColors.primary,
    surface: AppColors.surface,
    error: AppColors.errorText,
  );
  final shape = RoundedRectangleBorder(borderRadius: BorderRadius.circular(10));
  const padding = EdgeInsets.symmetric(horizontal: 18, vertical: 14);
  return ThemeData(
    colorScheme: scheme,
    scaffoldBackgroundColor: AppColors.background,
    appBarTheme: const AppBarTheme(
      backgroundColor: AppColors.surface,
      foregroundColor: AppColors.text,
      surfaceTintColor: Colors.transparent,
      elevation: 0,
      scrolledUnderElevation: 1,
      titleTextStyle: TextStyle(color: AppColors.text, fontSize: 18, fontWeight: FontWeight.w700),
    ),
    cardTheme: CardThemeData(
      color: AppColors.surface,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: const BorderSide(color: AppColors.border),
      ),
    ),
    filledButtonTheme: FilledButtonThemeData(style: FilledButton.styleFrom(shape: shape, padding: padding)),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(shape: shape, padding: padding, side: const BorderSide(color: AppColors.border)),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: AppColors.surface,
      border: OutlineInputBorder(borderRadius: BorderRadius.circular(10)),
      enabledBorder: OutlineInputBorder(
        borderRadius: BorderRadius.circular(10),
        borderSide: const BorderSide(color: AppColors.border),
      ),
    ),
    chipTheme: ChipThemeData(
      backgroundColor: AppColors.primarySoft,
      selectedColor: AppColors.primary,
      side: BorderSide.none,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(999)),
      // A chosen chip is filled with the primary color, so its label turns white.
      labelStyle: TextStyle(
        color: WidgetStateColor.resolveWith(
            (states) => states.contains(WidgetState.selected) ? Colors.white : AppColors.primary),
        fontWeight: FontWeight.w600,
      ),
      checkmarkColor: Colors.white,
    ),
    navigationBarTheme: const NavigationBarThemeData(
      backgroundColor: AppColors.surface,
      indicatorColor: AppColors.primarySoft,
    ),
    dividerColor: AppColors.border,
  );
}
