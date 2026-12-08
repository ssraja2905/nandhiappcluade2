import 'package:flutter/material.dart';

class NandhiColors {
  // Brand Emblem Color
  static const Color nandhiRed = Color(0xFFE50914);
  static const Color nandhiRedDark = Color(0xFFB80610);
  static const Color nandhiRedLight = Color(0xFFFF5252);
  static const Color deepRed = Color(0xFF990000);

  // Primary: Automotive Royal Blue
  static const Color primaryBlue = Color(0xFF1D4ED8);
  static const Color primaryBlueDark = Color(0xFF1E3A8A);
  static const Color primaryBlueLight = Color(0xFF3B82F6);
  static const Color primaryBlueSoft = Color(0xFFEFF6FF);

  // Secondary: Deep Navy
  static const Color secondaryNavy = Color(0xFF0F172A);
  static const Color secondaryNavyLight = Color(0xFF334155);

  // Accent: Restrained Automotive Orange (offers, discounts, cart badge)
  static const Color accentOrange = Color(0xFFEA580C);
  static const Color accentOrangeLight = Color(0xFFF97316);
  static const Color accentOrangeSoft = Color(0xFFFFF7ED);

  // Neutral Surfaces
  static const Color canvasWhite = Color(0xFFFFFFFF);
  static const Color canvasCoolGrey50 = Color(0xFFF8FAFC);
  static const Color canvasCoolGrey100 = Color(0xFFF1F5F9);
  static const Color canvasCoolGrey200 = Color(0xFFE2E8F0);
  static const Color canvasCoolGrey300 = Color(0xFFCBD5E1);

  // Dark Palette (Matches Android Color.kt)
  static const Color darkBackground = Color(0xFF0B1320);
  static const Color darkSurface = Color(0xFF111D30);
  static const Color darkSurfaceVariant = Color(0xFF1A2A42);
  static const Color darkOutline = Color(0xFF243650);
  static const Color automotiveBlack = Color(0xFF0F172A);
  static const Color cardDark = Color(0xFF111D30);
  static const Color cardLight = Color(0xFFFFFFFF);

  // Text
  static const Color textPrimary = Color(0xFF0F172A);
  static const Color textSecondary = Color(0xFF475569);
  static const Color textTertiary = Color(0xFF94A3B8);
  static const Color textLight = Color(0xFFF8FAFC);
  static const Color textDark = Color(0xFF0F172A);
  static const Color automotiveGray = Color(0xFF475569);

  // Semantic Status Colors
  static const Color emeraldGreen = Color(0xFF10B981);
  static const Color successGreenDark = Color(0xFF047857);
  static const Color successGreenBg = Color(0xFFECFDF5);
  static const Color amberWarning = Color(0xFFF59E0B);
  static const Color warningAmberBg = Color(0xFFFFFBEB);
  static const Color errorRed = Color(0xFFEF4444);
  static const Color errorRedBg = Color(0xFFFEF2F2);
  static const Color statusBlueBg = Color(0xFFEFF6FF);
  static const Color ratingGold = Color(0xFFF59E0B);

  // Backwards-compatibility aliases
  static const Color nandhiRedSoft = Color(0xFFEFF6FF);
  static const Color statusGreen = emeraldGreen;
  static const Color statusGreenBg = successGreenBg;
  static const Color statusOrange = amberWarning;
  static const Color statusOrangeBg = warningAmberBg;
  static const Color statusBlue = primaryBlue;
}

class NandhiTheme {
  static ThemeData get lightTheme {
    const colorScheme = ColorScheme(
      brightness: Brightness.light,
      primary: NandhiColors.primaryBlue,
      onPrimary: Colors.white,
      primaryContainer: NandhiColors.primaryBlueSoft,
      onPrimaryContainer: NandhiColors.primaryBlueDark,
      secondary: NandhiColors.secondaryNavy,
      onSecondary: Colors.white,
      secondaryContainer: NandhiColors.canvasCoolGrey100,
      onSecondaryContainer: NandhiColors.secondaryNavy,
      tertiary: NandhiColors.accentOrange,
      onTertiary: Colors.white,
      tertiaryContainer: NandhiColors.accentOrangeSoft,
      onTertiaryContainer: Color(0xFF7C2D12),
      error: NandhiColors.errorRed,
      onError: Colors.white,
      surface: NandhiColors.canvasWhite,
      onSurface: NandhiColors.textPrimary,
      surfaceContainerHighest: NandhiColors.canvasCoolGrey100,
      onSurfaceVariant: NandhiColors.textSecondary,
      outline: NandhiColors.canvasCoolGrey200,
      outlineVariant: NandhiColors.canvasCoolGrey300,
    );

    return ThemeData(
      useMaterial3: true,
      brightness: Brightness.light,
      fontFamily: 'Inter',
      colorScheme: colorScheme,
      primaryColor: NandhiColors.primaryBlue,
      scaffoldBackgroundColor: NandhiColors.canvasCoolGrey50,
      cardColor: NandhiColors.canvasWhite,
      dividerColor: NandhiColors.canvasCoolGrey200,
      appBarTheme: const AppBarTheme(
        backgroundColor: NandhiColors.canvasWhite,
        foregroundColor: NandhiColors.textPrimary,
        elevation: 0,
        iconTheme: IconThemeData(color: NandhiColors.textPrimary),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: NandhiColors.nandhiRed,
          foregroundColor: Colors.white,
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          elevation: 1,
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: NandhiColors.canvasCoolGrey200),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: NandhiColors.primaryBlue, width: 1.5),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
    );
  }

  static ThemeData get darkTheme {
    const colorScheme = ColorScheme(
      brightness: Brightness.dark,
      primary: Color(0xFF60A5FA),
      onPrimary: NandhiColors.automotiveBlack,
      primaryContainer: NandhiColors.primaryBlueDark,
      onPrimaryContainer: Color(0xFFDBEAFE),
      secondary: Color(0xFF94A3B8),
      onSecondary: NandhiColors.automotiveBlack,
      secondaryContainer: Color(0xFF1E293B),
      onSecondaryContainer: Color(0xFFF1F5F9),
      tertiary: Color(0xFFFB923C),
      onTertiary: NandhiColors.automotiveBlack,
      tertiaryContainer: Color(0xFF7C2D12),
      onTertiaryContainer: Color(0xFFFFEDD5),
      error: NandhiColors.errorRed,
      onError: Colors.white,
      surface: NandhiColors.darkSurface,
      onSurface: Color(0xFFF8FAFC),
      surfaceContainerHighest: NandhiColors.darkSurfaceVariant,
      onSurfaceVariant: Color(0xFF94A3B8),
      outline: NandhiColors.darkOutline,
      outlineVariant: Color(0xFF1E293B),
    );

    return ThemeData(
      useMaterial3: true,
      brightness: Brightness.dark,
      fontFamily: 'Inter',
      colorScheme: colorScheme,
      primaryColor: const Color(0xFF60A5FA),
      scaffoldBackgroundColor: NandhiColors.darkBackground,
      cardColor: NandhiColors.darkSurface,
      dividerColor: NandhiColors.darkOutline,
      appBarTheme: const AppBarTheme(
        backgroundColor: NandhiColors.darkSurface,
        foregroundColor: Color(0xFFF8FAFC),
        elevation: 0,
        iconTheme: IconThemeData(color: Color(0xFFF8FAFC)),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: NandhiColors.nandhiRed,
          foregroundColor: Colors.white,
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          elevation: 1,
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: NandhiColors.darkOutline),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: Color(0xFF60A5FA), width: 1.5),
        ),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
    );
  }
}
