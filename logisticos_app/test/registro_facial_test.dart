import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';
import 'package:logisticos_app/features/registro/registro_facial_screen.dart';
import 'package:logisticos_app/models/planta_hoy.dart';
import 'package:logisticos_app/services/api_client.dart';
import 'package:logisticos_app/services/biometria_service.dart';
import 'package:logisticos_app/state/app_state.dart';
import 'package:signature/signature.dart';

import 'support/fuentes.dart';

class _BiometriaFalsa extends BiometriaService {
  _BiometriaFalsa() : super(ApiClient());

  @override
  Future<(String, String)> textoAutorizacion(int plantaId, int personalId) async =>
      ('v1', 'Yo, Ana Pérez, autorizo el tratamiento de mis datos biométricos.');
}

TrabajadorPlanta _ana() => TrabajadorPlanta.fromJson({
      'personalId': 9,
      'nombre': 'Ana Pérez',
      'documento': '1009',
      'estadoHoy': 'SIN_MARCAR',
      'minutosTarde': 0,
      'biometria': 'SIN_REGISTRO',
      'fotosReferencia': 0,
    });

void main() {
  testWidgets('el registro facial avanza de autorización a firma sin cambiar de pantalla',
      (tester) => sinErroresDeFuentes(() async {
            final controller = AppStateController()..biometriaService = _BiometriaFalsa();
            late BuildContext ctx;
            await tester.pumpWidget(AppState(
              controller: controller,
              child: MaterialApp(
                theme: AppTheme.light,
                home: Scaffold(body: Builder(builder: (c) {
                  ctx = c;
                  return const SizedBox();
                })),
              ),
            ));
            mostrarRegistroFacial(ctx, plantaId: 1, trabajador: _ana());
            await tester.pumpAndSettle();
            expect(find.textContaining('autorizo'), findsOneWidget);

            await tester.tap(find.text('Autoriza y firma'));
            await tester.pumpAndSettle();
            expect(find.textContaining('firme con el dedo'), findsOneWidget);
            expect(find.byType(Signature), findsOneWidget);

            await tester.tap(find.text('Atrás'));
            await tester.pumpAndSettle();
            expect(find.textContaining('autorizo'), findsOneWidget);
          }));
}
