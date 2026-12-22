import 'dart:async';

import 'package:flutter/foundation.dart';

import '../../services/cola_marcaciones.dart';

/// Estado del último envío de un trabajador, para mostrarlo en su tarjeta.
sealed class EstadoEnvio {
  const EstadoEnvio();
}

class Enviando extends EstadoEnvio {
  const Enviando();
}

class Registrada extends EstadoEnvio {
  final String? verificacion; // VERIFICADA, PENDIENTE, SIN_BIOMETRIA...
  final String? ubicacion; // VERIFICADA o NO_VERIFICADA
  const Registrada({this.verificacion, this.ubicacion});
}

class Pendiente extends EstadoEnvio {
  const Pendiente();
}

class Rechazada extends EstadoEnvio {
  final String mensaje;
  final bool puedeRepetir;
  const Rechazada(this.mensaje, {this.puedeRepetir = false});
}

/// Envíos de marcaciones en curso por trabajador. Vive en el estado de la app (no en la pantalla),
/// así salir de la planta durante un envío no lo pierde y al volver se ve el resultado.
class MarcacionesEnCurso extends ChangeNotifier {
  static const duracionRegistrada = Duration(seconds: 8);

  final _estados = <int, EstadoEnvio>{};
  final _limpiezas = <int, Timer>{};
  bool _cerrado = false;

  EstadoEnvio? de(int personalId) => _estados[personalId];

  bool enCurso(int personalId) => _estados[personalId] is Enviando;

  /// Ejecuta [envio] y guarda el resultado. Si ya hay un envío en curso para ese trabajador,
  /// devuelve null sin llamar a [envio] (evita marcar dos veces por un doble toque).
  Future<RespuestaMarcacion?> enviar(int personalId, Future<RespuestaMarcacion> Function() envio) async {
    if (enCurso(personalId)) return null;
    _poner(personalId, const Enviando());
    RespuestaMarcacion respuesta;
    try {
      respuesta = await envio();
    } catch (e) {
      debugPrint('Marcación: error inesperado al enviar (${e.runtimeType})');
      respuesta = const RespuestaMarcacion(ResultadoMarcacion.rechazada,
          mensaje: 'No se pudo enviar la foto. Intenta de nuevo.');
    }
    _poner(personalId, switch (respuesta.resultado) {
      ResultadoMarcacion.enviada => Registrada(verificacion: respuesta.verificacion, ubicacion: respuesta.ubicacion),
      ResultadoMarcacion.pendiente => const Pendiente(),
      ResultadoMarcacion.rechazada => _rechazo(respuesta.mensaje),
    });
    return respuesta;
  }

  void descartar(int personalId) {
    _limpiezas.remove(personalId)?.cancel();
    if (_estados.remove(personalId) != null) _avisar();
  }

  static Rechazada _rechazo(String? mensaje) {
    final texto = mensaje ?? 'No se pudo registrar la marcación.';
    final t = texto.toLowerCase();
    final porUbicacion = t.contains('de la planta') || t.contains('simulada');
    return Rechazada(texto, puedeRepetir: !porUbicacion && (t.contains('rostro') || t.contains('foto')));
  }

  void _poner(int personalId, EstadoEnvio estado) {
    if (_cerrado) return;
    _limpiezas.remove(personalId)?.cancel();
    _estados[personalId] = estado;
    if (estado is Registrada) {
      _limpiezas[personalId] = Timer(duracionRegistrada, () {
        _limpiezas.remove(personalId);
        if (_estados[personalId] is Registrada) {
          _estados.remove(personalId);
          _avisar();
        }
      });
    }
    _avisar();
  }

  void _avisar() {
    if (!_cerrado) notifyListeners();
  }

  @override
  void dispose() {
    _cerrado = true;
    for (final t in _limpiezas.values) {
      t.cancel();
    }
    super.dispose();
  }
}
