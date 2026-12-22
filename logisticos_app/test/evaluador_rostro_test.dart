import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/features/captura/evaluador_rostro.dart';

const cuadro = Size(480, 640);
RostroDetectado r({double x = 240, double y = 320, double ancho = 200, double? yaw = 0}) =>
    RostroDetectado(caja: Rect.fromCenter(center: Offset(x, y), width: ancho, height: ancho * 1.2), yaw: yaw, roll: 0);

void main() {
  test('un rostro centrado y quieto 600 ms queda listo', () {
    final e = EvaluadorRostro();
    expect(e.evaluar([r()], cuadro, Duration.zero), EstadoEncuadre.estable);
    expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 300)), EstadoEncuadre.estable);
    expect(e.progreso, closeTo(0.5, 0.05));
    expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 600)), EstadoEncuadre.listo);
  });

  test('dos rostros nunca disparan', () {
    final e = EvaluadorRostro();
    for (var ms = 0; ms <= 2000; ms += 100) {
      expect(e.evaluar([r(), r(x: 100)], cuadro, Duration(milliseconds: ms)), EstadoEncuadre.variosRostros);
    }
  });

  test('lejos, descentrado o de lado no disparan', () {
    final e = EvaluadorRostro();
    expect(e.evaluar([r(ancho: 120)], cuadro, Duration.zero), EstadoEncuadre.lejos);
    expect(e.evaluar([r(x: 380)], cuadro, Duration.zero), EstadoEncuadre.descentrado);
    expect(e.evaluar([r(yaw: 25)], cuadro, Duration.zero), EstadoEncuadre.deLado);
  });

  test('moverse reinicia la cuenta', () {
    final e = EvaluadorRostro();
    e.evaluar([r()], cuadro, Duration.zero);
    e.evaluar([r()], cuadro, const Duration(milliseconds: 500));
    e.evaluar([r(yaw: 30)], cuadro, const Duration(milliseconds: 550));
    expect(e.evaluar([r()], cuadro, const Duration(milliseconds: 700)), EstadoEncuadre.estable);
    expect(e.progreso, lessThan(0.5));
  });

  test('sin rostro', () {
    expect(EvaluadorRostro().evaluar([], cuadro, Duration.zero), EstadoEncuadre.sinRostro);
  });

  test('cada estado tiene su mensaje', () {
    expect(mensaje(EstadoEncuadre.variosRostros), 'Solo una persona en cuadro');
    expect(mensaje(EstadoEncuadre.lejos), 'Acércate');
  });
}
