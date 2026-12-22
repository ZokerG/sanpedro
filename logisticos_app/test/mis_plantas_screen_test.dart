import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';
import 'package:logisticos_app/features/plantas/mis_plantas_screen.dart';
import 'package:logisticos_app/services/ubicacion_service.dart';
import 'package:logisticos_app/state/app_state.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// GPS de prueba: sin ubicación (como si el permiso estuviera negado).
class _SinUbicacion extends UbicacionService {
  @override
  Future<UbicacionCelular?> leer() async => null;
}

Map<String, dynamic> _planta(int id, String nombre) => {
      'id': id,
      'nombre': nombre,
      'direccion': 'Vereda $id',
      'latitud': 4.0,
      'longitud': -75.0,
      'radioMetros': 150,
      'trabajadores': 3,
      'enTurno': 1,
    };

Future<void> _abrir(WidgetTester tester, List<Map<String, dynamic>> plantas) async {
  final cliente = MockClient((req) async {
    final cuerpo = req.url.path.endsWith('/encargado/plantas')
        ? plantas
        : {
            'plantaId': 1,
            'plantaNombre': 'Planta Norte',
            'fecha': '2026-12-14',
            'total': 0,
            'sinMarcar': 0,
            'enTurno': 0,
            'finalizados': 0,
            'trabajadores': [],
          };
    return http.Response(jsonEncode(cuerpo), 200,
        headers: {'content-type': 'application/json; charset=utf-8'});
  });
  await http.runWithClient(() async {
    final controller = AppStateController()..ubicacionService = _SinUbicacion();
    await tester.pumpWidget(AppState(
      controller: controller,
      child: MaterialApp(
        navigatorKey: controller.navigatorKey,
        theme: AppTheme.light,
        home: const MisPlantasScreen(),
      ),
    ));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));
    await tester.pump(const Duration(milliseconds: 500));
  }, () => cliente);
}

void main() {
  setUpAll(() async {
    GoogleFonts.config.allowRuntimeFetching = false;
    await initializeDateFormatting('es_CO');
  });

  setUp(() => SharedPreferences.setMockInitialValues({}));

  testWidgets('muestra todas sus plantas', (tester) async {
    await _abrir(tester, [_planta(1, 'Planta Norte'), _planta(2, 'Planta Sur')]);
    expect(find.text('Planta Norte'), findsOneWidget);
    expect(find.text('Planta Sur'), findsOneWidget);
  });

  testWidgets('cada planta muestra sus trabajadores y cuántos están en turno', (tester) async {
    await _abrir(tester, [_planta(1, 'Planta Norte'), _planta(2, 'Planta Sur')]);
    expect(find.text('3 trabajadores'), findsNWidgets(2));
    expect(find.text('1 en turno'), findsNWidgets(2));
  });

  testWidgets('cerrar sesión pide confirmación en una hoja', (tester) async {
    await _abrir(tester, [_planta(1, 'Planta Norte'), _planta(2, 'Planta Sur')]);
    await tester.tap(find.byTooltip('Cerrar sesión'));
    await tester.pumpAndSettle();
    expect(find.text('¿Cerrar sesión?'), findsOneWidget);
    await tester.tap(find.text('Cancelar'));
    await tester.pumpAndSettle();
    expect(find.byType(MisPlantasScreen), findsOneWidget);
  });

  testWidgets('sin plantas muestra el aviso', (tester) async {
    await _abrir(tester, []);
    expect(find.text('No tienes plantas asignadas. Contacta al administrador.'), findsOneWidget);
  });

  testWidgets('con una sola planta entra directo', (tester) async {
    await _abrir(tester, [_planta(1, 'Planta Norte')]);
    await tester.pumpAndSettle(const Duration(milliseconds: 100));
    expect(find.byType(MisPlantasScreen), findsNothing);
    expect(find.text('Planta Norte'), findsWidgets); // título de la pantalla de la planta
  });

  test('distancia en metros igual que el servidor', () {
    final d = UbicacionService.distanciaMetros(4.0, -75.0, 4.0 + 100 / 111195.0, -75.0);
    expect(d, inInclusiveRange(99, 101));
  });
}
