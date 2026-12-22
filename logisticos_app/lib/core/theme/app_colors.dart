import 'package:flutter/material.dart';

/// Colores fijos de la app. El color de la marca (acento) no está aquí: llega del panel
/// y se usa por `Theme.of(context).colorScheme.primary`.
class AppColors {
  AppColors._();

  // Base neutra
  static const Color fondo = Color(0xFFFAFAF8);
  static const Color superficie = Colors.white;
  static const Color borde = Color(0xFFE7E5E0);
  static const Color relleno = Color(0xFFF3F2EF);
  static const Color textoSecundario = Color(0xFF6B7280);
  static const Color marino = Color(0xFF0B1640);

  // Estados (iguales con cualquier color de marca)
  static const Color dentro = Color(0xFF15803D);
  static const Color dentroFondo = Color(0xFFE8F5EC);
  static const Color pendiente = Color(0xFFB45309);
  static const Color pendienteFondo = Color(0xFFFEF3E2);
  static const Color error = Color(0xFFB91C1C);
  static const Color errorFondo = Color(0xFFFDECEC);

  /// Color de marca por defecto (Alpha Digital) mientras no haya uno del servidor.
  static const Color marcaPorDefecto = Color(0xFF1623D4);
}
