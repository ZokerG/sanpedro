import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';
import 'package:logisticos_app/features/planta/screens/planta_screen.dart';
import 'package:logisticos_app/models/mi_planta.dart';
import 'package:logisticos_app/services/cola_marcaciones.dart';
import 'package:logisticos_app/state/app_state.dart';

Map<String, dynamic> _trabajador(int id, String estado, String biometria) => {
      'personalId': id,
      'nombre': 'Trabajador $id Prueba',
      'documento': '100$id',
      'areaNombre': 'General',
      'turnoNombre': 'Mañana',
      'turnoHoraInicio': '06:00:00',
      'turnoHoraFin': '14:00:00',
      'estadoHoy': estado,
      'asistenciaId': estado == 'SIN_MARCAR' ? null : id,
      'horaEntrada': estado == 'SIN_MARCAR' ? null : '2026-12-13T06:05:00',
      'horaSalida': estado == 'FINALIZADO' ? '2026-12-13T14:02:00' : null,
      'minutosTarde': estado == 'SIN_MARCAR' ? 0 : 5,
      'biometria': biometria,
      'fotosReferencia': biometria == 'REGISTRADO' ? 3 : 0,
      'motivoAusencia': estado == 'AUSENTE' ? 'INCAPACIDAD' : null,
      'detalleAusencia': null,
    };

void main() {
  setUpAll(() async {
    GoogleFonts.config.allowRuntimeFetching = false;
    await initializeDateFormatting('es_CO');
  });

  testWidgets('la lista de la planta se dibuja', (tester) async {
    final respuesta = {
      'plantaId': 1,
      'plantaNombre': 'Planta principal',
      'fecha': '2026-12-13',
      'total': 5,
      'sinMarcar': 2,
      'enTurno': 1,
      'finalizados': 1,
      'ausentes': 1,
      'trabajadores': [
        _trabajador(1, 'SIN_MARCAR', 'SIN_REGISTRO'),
        _trabajador(4, 'SIN_MARCAR', 'REGISTRADO'),
        _trabajador(5, 'AUSENTE', 'REGISTRADO'),
        _trabajador(2, 'EN_TURNO', 'REGISTRADO'),
        _trabajador(3, 'FINALIZADO', 'NO_AUTORIZA'),
      ],
    };
    final cliente = MockClient((req) async => http.Response(
          jsonEncode(respuesta), 200,
          headers: {'content-type': 'application/json; charset=utf-8'},
        ));

    final errores = <FlutterErrorDetails>[];
    final original = FlutterError.onError;
    FlutterError.onError = errores.add;

    await http.runWithClient(() async {
      final controller = AppStateController();
      await tester.pumpWidget(AppState(
        controller: controller,
        child: MaterialApp(
          navigatorKey: controller.navigatorKey,
          theme: AppTheme.light, // el mismo tema de la app (ahí estaba el ancho infinito)
          home: const PlantaScreen(planta: MiPlanta(id: 1, nombre: 'Planta principal')),
        ),
      ));
      await tester.pump(); // post-frame: dispara la carga
      await tester.pump(const Duration(milliseconds: 100));
    }, () => cliente);

    FlutterError.onError = original;
    final relevantes = errores.where((e) => !e.exceptionAsString().contains('GoogleFonts')).toList();
    for (final e in relevantes) {
      // ignore: avoid_print
      print('ERROR: ${e.exceptionAsString()}\n${e.toString().split('\n').take(25).join('\n')}');
    }
    expect(relevantes, isEmpty);
    expect(find.text('Trabajador 1 Prueba'), findsOneWidget);
    // Ausencias: el que no ha marcado tiene "No vino"; el ausente muestra el motivo
    expect(find.text('No vino'), findsNWidgets(2));
    expect(find.textContaining('Incapacidad médica'), findsOneWidget);
    expect(find.text('Ausentes'), findsOneWidget);
  });

  testWidgets('salir de la planta con un envío en curso no rompe, y el estado se ve al volver', (tester) async {
    final respuesta = {
      'plantaId': 1,
      'plantaNombre': 'Planta principal',
      'fecha': '2026-12-13',
      'total': 1,
      'sinMarcar': 0,
      'enTurno': 1,
      'finalizados': 0,
      'ausentes': 0,
      'trabajadores': [_trabajador(4, 'EN_TURNO', 'REGISTRADO')],
    };
    final cliente = MockClient((req) async => http.Response(jsonEncode(respuesta), 200,
        headers: {'content-type': 'application/json; charset=utf-8'}));

    await http.runWithClient(() async {
      final controller = AppStateController();
      Widget app(Widget home) => AppState(
            controller: controller,
            child: MaterialApp(navigatorKey: controller.navigatorKey, theme: AppTheme.light, home: home),
          );
      const planta = PlantaScreen(planta: MiPlanta(id: 1, nombre: 'Planta principal'));

      final envio = Completer<RespuestaMarcacion>();
      unawaited(controller.marcaciones.enviar(4, () => envio.future));

      await tester.pumpWidget(app(planta));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      expect(find.text('Enviando…'), findsOneWidget);

      // Se sale de la planta mientras el envío sigue
      await tester.pumpWidget(app(const SizedBox()));
      envio.complete(const RespuestaMarcacion(ResultadoMarcacion.enviada, verificacion: 'VERIFICADA'));
      await tester.pump();

      await tester.pumpWidget(app(planta));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      expect(find.text('Verificada'), findsOneWidget);
      expect(tester.takeException(), isNull);

      // La cola avisa de envíos después de salir: no debe llamar a una pantalla cerrada
      await tester.pumpWidget(app(const SizedBox()));
      controller.cola.onEnviadas?.call();
      await tester.pump();
      expect(tester.takeException(), isNull);
      await tester.pump(const Duration(seconds: 9)); // vence la limpieza de "Registrada"
    }, () => cliente);
  });
}
