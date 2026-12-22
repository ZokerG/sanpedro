import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/core/theme/app_colors.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';

import 'support/fuentes.dart';

void main() {
  testWidgets('el tema usa el color de la marca como primario', (t) => sinErroresDeFuentes(() async {
        final tema = AppTheme.build(const Color(0xFF1623D4));
        expect(tema.colorScheme.primary, const Color(0xFF1623D4));
        expect(tema.scaffoldBackgroundColor, AppColors.fondo);
      }));

  testWidgets('el botón principal mide al menos 52 de alto', (t) => sinErroresDeFuentes(() async {
        final tema = AppTheme.build(const Color(0xFF1623D4));
        final min = tema.elevatedButtonTheme.style!.minimumSize!.resolve({})!;
        expect(min.height, greaterThanOrEqualTo(52));
      }));
}
