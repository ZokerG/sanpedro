import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'app_colors.dart';

/// Barlow Condensed para títulos y números grandes (como el logo); Inter para el resto.
class AppTextStyles {
  AppTextStyles._();

  static TextStyle get titulo => GoogleFonts.barlowCondensed(
      fontSize: 28, fontWeight: FontWeight.w700, color: AppColors.marino, height: 1.1, letterSpacing: 0.2);

  static TextStyle get subtitulo =>
      GoogleFonts.inter(fontSize: 16, fontWeight: FontWeight.w600, color: AppColors.marino);

  static TextStyle get cuerpo =>
      GoogleFonts.inter(fontSize: 14, fontWeight: FontWeight.w400, color: AppColors.marino, height: 1.45);

  static TextStyle get etiqueta =>
      GoogleFonts.inter(fontSize: 12, fontWeight: FontWeight.w500, color: AppColors.textoSecundario);

  static TextStyle get numero => GoogleFonts.barlowCondensed(
      fontSize: 32, fontWeight: FontWeight.w700, color: AppColors.marino, fontFeatures: const [FontFeature.tabularFigures()]);
}
