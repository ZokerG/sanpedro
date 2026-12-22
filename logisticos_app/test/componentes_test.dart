import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';
import 'package:logisticos_app/core/widgets/boton_principal.dart';
import 'package:logisticos_app/core/widgets/hoja.dart';
import 'package:logisticos_app/core/widgets/movimiento.dart';

import 'support/fuentes.dart';

void main() {
  testWidgets('confirmar devuelve true al aceptar y false al cancelar', (t) => sinErroresDeFuentes(() async {
        late BuildContext ctx;
        await t.pumpWidget(MaterialApp(
            theme: AppTheme.build(const Color(0xFF1623D4)),
            home: Scaffold(body: Builder(builder: (c) {
              ctx = c;
              return const SizedBox();
            }))));
        final f1 = confirmar(ctx, titulo: 'Quitar ausencia', mensaje: '¿Seguro?', accion: 'Quitar', destructiva: true);
        await t.pumpAndSettle();
        expect(find.text('¿Seguro?'), findsOneWidget);
        await t.tap(find.text('Quitar'));
        await t.pumpAndSettle();
        expect(await f1, isTrue);

        final f2 = confirmar(ctx, titulo: 'Quitar ausencia', mensaje: '¿Seguro?', accion: 'Quitar');
        await t.pumpAndSettle();
        await t.tap(find.text('Cancelar'));
        await t.pumpAndSettle();
        expect(await f2, isFalse);
      }));

  testWidgets('mostrarHoja muestra el título y el cuerpo', (t) => sinErroresDeFuentes(() async {
        late BuildContext ctx;
        await t.pumpWidget(MaterialApp(home: Scaffold(body: Builder(builder: (c) {
          ctx = c;
          return const SizedBox();
        }))));
        mostrarHoja<void>(ctx, titulo: 'Registrar ausencia', cuerpo: (_) => const Text('Motivo'));
        await t.pumpAndSettle();
        expect(find.text('Registrar ausencia'), findsOneWidget);
        expect(find.text('Motivo'), findsOneWidget);
      }));

  testWidgets('BotonPrincipal cargando no responde al toque', (t) => sinErroresDeFuentes(() async {
        var toques = 0;
        await t.pumpWidget(MaterialApp(
            home: Scaffold(body: BotonPrincipal(texto: 'Ingresar', cargando: true, alPresionar: () => toques++))));
        await t.tap(find.byType(BotonPrincipal));
        expect(toques, 0);
        expect(find.byType(CircularProgressIndicator), findsOneWidget);
      }));

  testWidgets('con reducir movimiento la entrada no anima', (t) => sinErroresDeFuentes(() async {
        await t.pumpWidget(MaterialApp(
            home: MediaQuery(
                data: const MediaQueryData(disableAnimations: true),
                child: Builder(builder: (c) => const Text('Ana').entrada(c)))));
        expect(find.byType(Animate), findsNothing);
        expect(find.text('Ana'), findsOneWidget);
      }));

  testWidgets('sin reducir movimiento la entrada sí anima', (t) => sinErroresDeFuentes(() async {
        await t.pumpWidget(MaterialApp(home: Builder(builder: (c) => const Text('Ana').entrada(c, indice: 2))));
        expect(find.byType(Animate), findsOneWidget);
        await t.pumpAndSettle();
      }));
}
