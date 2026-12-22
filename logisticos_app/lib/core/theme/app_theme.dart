import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_fonts/google_fonts.dart';
import 'app_colors.dart';
import 'tokens.dart';

class AppTheme {
  AppTheme._();

  /// Tema claro y neutro; el color de la marca solo como acento (botón principal, activo, foco).
  static ThemeData build(Color acento) {
    final esquema = ColorScheme.fromSeed(seedColor: acento, brightness: Brightness.light).copyWith(
      primary: acento,
      onPrimary: Colors.white,
      surface: AppColors.superficie,
      onSurface: AppColors.marino,
      error: AppColors.error,
      outline: AppColors.borde,
      outlineVariant: AppColors.borde,
    );
    final texto = GoogleFonts.interTextTheme().apply(bodyColor: AppColors.marino, displayColor: AppColors.marino);
    final titulos = GoogleFonts.barlowCondensedTextTheme(texto);
    final redondeado = RoundedRectangleBorder(borderRadius: BorderRadius.circular(AppTokens.r12));

    return ThemeData(
      useMaterial3: true,
      colorScheme: esquema,
      scaffoldBackgroundColor: AppColors.fondo,
      textTheme: texto.copyWith(
        displayLarge: titulos.displayLarge,
        displayMedium: titulos.displayMedium,
        displaySmall: titulos.displaySmall,
        headlineLarge: titulos.headlineLarge,
        headlineMedium: titulos.headlineMedium,
        headlineSmall: titulos.headlineSmall,
      ),
      splashFactory: InkSparkle.splashFactory,
      appBarTheme: AppBarTheme(
        backgroundColor: AppColors.fondo,
        foregroundColor: AppColors.marino,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: false,
        systemOverlayStyle: SystemUiOverlayStyle.dark,
        titleTextStyle: GoogleFonts.barlowCondensed(fontSize: 22, fontWeight: FontWeight.w700, color: AppColors.marino),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: acento,
          foregroundColor: Colors.white,
          disabledBackgroundColor: acento.withValues(alpha: 0.45),
          disabledForegroundColor: Colors.white,
          elevation: 0,
          minimumSize: const Size(double.infinity, 52),
          shape: redondeado,
          textStyle: GoogleFonts.inter(fontSize: 15, fontWeight: FontWeight.w600),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(minimumSize: const Size(0, 48), shape: redondeado),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: AppColors.marino,
          minimumSize: const Size(0, 48),
          side: const BorderSide(color: AppColors.borde),
          shape: redondeado,
          textStyle: GoogleFonts.inter(fontSize: 15, fontWeight: FontWeight.w600),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(foregroundColor: acento, textStyle: GoogleFonts.inter(fontWeight: FontWeight.w600)),
      ),
      cardTheme: CardThemeData(
        color: AppColors.superficie,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppTokens.r12),
          side: const BorderSide(color: AppColors.borde),
        ),
      ),
      dividerTheme: const DividerThemeData(color: AppColors.borde, thickness: 1, space: 1),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: AppColors.superficie,
        contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
        hintStyle: GoogleFonts.inter(color: AppColors.textoSecundario, fontSize: 14),
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(AppTokens.r12), borderSide: const BorderSide(color: AppColors.borde)),
        enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(AppTokens.r12), borderSide: const BorderSide(color: AppColors.borde)),
        focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(AppTokens.r12), borderSide: BorderSide(color: acento, width: 1.6)),
        errorBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(AppTokens.r12), borderSide: const BorderSide(color: AppColors.error)),
        focusedErrorBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(AppTokens.r12), borderSide: const BorderSide(color: AppColors.error, width: 1.6)),
        errorStyle: GoogleFonts.inter(color: AppColors.error, fontSize: 12),
      ),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        backgroundColor: AppColors.marino,
        contentTextStyle: GoogleFonts.inter(color: Colors.white, fontSize: 14),
        shape: redondeado,
      ),
      progressIndicatorTheme: ProgressIndicatorThemeData(color: acento),
    );
  }

  /// Tema con la marca por defecto (mientras se migra todo a la marca dinámica).
  static ThemeData get light => build(AppColors.marcaPorDefecto);
}
