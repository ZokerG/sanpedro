import 'dart:ui';

/// Rostro encontrado en un cuadro de la cámara (coordenadas del cuadro ya rotado).
class RostroDetectado {
  final Rect caja;

  /// Giro a los lados y de inclinación, en grados (null si el detector no los da).
  final double? yaw;
  final double? roll;

  const RostroDetectado({required this.caja, this.yaw, this.roll});
}

enum EstadoEncuadre { sinRostro, variosRostros, lejos, descentrado, deLado, estable, listo }

String mensaje(EstadoEncuadre e) => switch (e) {
      EstadoEncuadre.sinRostro => 'Mira a la cámara',
      EstadoEncuadre.variosRostros => 'Solo una persona en cuadro',
      EstadoEncuadre.lejos => 'Acércate',
      EstadoEncuadre.descentrado => 'Centra el rostro',
      EstadoEncuadre.deLado => 'Mira de frente',
      EstadoEncuadre.estable => 'No te muevas…',
      EstadoEncuadre.listo => '¡Listo!',
    };

/// Decide cuándo tomar la foto sola: un único rostro, cerca, centrado y de frente,
/// sostenido sin interrupción durante [estabilidad].
class EvaluadorRostro {
  static const anchoMinimo = 0.35;
  static const desvioMaximo = 0.15;
  static const anguloMaximo = 12.0;

  final Duration estabilidad;
  Duration? _desde;
  double _progreso = 0;

  EvaluadorRostro({this.estabilidad = const Duration(milliseconds: 600)});

  /// 0 a 1 mientras el rostro se sostiene bien encuadrado.
  double get progreso => _progreso;

  void reiniciar() {
    _desde = null;
    _progreso = 0;
  }

  EstadoEncuadre evaluar(List<RostroDetectado> rostros, Size cuadro, Duration marca) {
    final falla = _falla(rostros, cuadro);
    if (falla != null) {
      reiniciar();
      return falla;
    }
    final desde = _desde ??= marca;
    final ms = estabilidad.inMicroseconds;
    _progreso = ms == 0 ? 1 : ((marca - desde).inMicroseconds / ms).clamp(0.0, 1.0);
    return _progreso >= 1 ? EstadoEncuadre.listo : EstadoEncuadre.estable;
  }

  EstadoEncuadre? _falla(List<RostroDetectado> rostros, Size cuadro) {
    if (rostros.isEmpty) return EstadoEncuadre.sinRostro;
    if (rostros.length > 1) return EstadoEncuadre.variosRostros;
    final r = rostros.single;
    if (r.caja.width < cuadro.width * anchoMinimo) return EstadoEncuadre.lejos;
    final c = r.caja.center;
    if ((c.dx - cuadro.width / 2).abs() > cuadro.width * desvioMaximo ||
        (c.dy - cuadro.height / 2).abs() > cuadro.height * desvioMaximo) {
      return EstadoEncuadre.descentrado;
    }
    if ((r.yaw ?? 0).abs() > anguloMaximo || (r.roll ?? 0).abs() > anguloMaximo) return EstadoEncuadre.deLado;
    return null;
  }
}
