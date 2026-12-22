import 'dart:async';

import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/features/planta/marcaciones_en_curso.dart';
import 'package:logisticos_app/services/cola_marcaciones.dart';

void main() {
  test('no permite dos envíos a la vez del mismo trabajador', () async {
    final m = MarcacionesEnCurso();
    final c = Completer<RespuestaMarcacion>();
    var llamadas = 0;
    final f1 = m.enviar(7, () {
      llamadas++;
      return c.future;
    });
    final f2 = m.enviar(7, () {
      llamadas++;
      return c.future;
    });
    expect(m.de(7), isA<Enviando>());
    expect(m.enCurso(7), isTrue);
    expect(await f2, isNull);
    c.complete(const RespuestaMarcacion(ResultadoMarcacion.enviada, verificacion: 'VERIFICADA'));
    await f1;
    expect(llamadas, 1);
    expect(m.de(7), isA<Registrada>());
    expect((m.de(7) as Registrada).verificacion, 'VERIFICADA');
  });

  test('rechazo queda visible hasta descartarlo', () async {
    final m = MarcacionesEnCurso();
    await m.enviar(7, () async => const RespuestaMarcacion(ResultadoMarcacion.rechazada, mensaje: 'El rostro no coincide'));
    final r = m.de(7) as Rechazada;
    expect(r.mensaje, 'El rostro no coincide');
    expect(r.puedeRepetir, isTrue);
    m.descartar(7);
    expect(m.de(7), isNull);
  });

  test('un rechazo por ubicación no ofrece repetir la foto', () async {
    final m = MarcacionesEnCurso();
    await m.enviar(7, () async =>
        const RespuestaMarcacion(ResultadoMarcacion.rechazada, mensaje: 'Estás a 2 km de la planta.'));
    expect((m.de(7) as Rechazada).puedeRepetir, isFalse);
  });

  test('sin señal queda pendiente', () async {
    final m = MarcacionesEnCurso();
    await m.enviar(7, () async => const RespuestaMarcacion(ResultadoMarcacion.pendiente));
    expect(m.de(7), isA<Pendiente>());
  });

  test('un error inesperado se muestra como rechazo, sin quedarse enviando', () async {
    final m = MarcacionesEnCurso();
    await m.enviar(7, () async => throw StateError('x'));
    expect(m.de(7), isA<Rechazada>());
    expect(m.enCurso(7), isFalse);
  });

  test('registrada se limpia sola a los 8 s', () {
    fakeAsync((async) {
      final m = MarcacionesEnCurso();
      m.enviar(7, () async => const RespuestaMarcacion(ResultadoMarcacion.enviada));
      async.flushMicrotasks();
      expect(m.de(7), isA<Registrada>());
      async.elapse(const Duration(seconds: 7));
      expect(m.de(7), isA<Registrada>());
      async.elapse(const Duration(seconds: 2));
      expect(m.de(7), isNull);
    });
  });
}
