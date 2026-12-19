import 'motivo_ausencia.dart';

/// Estado de asistencia de hoy de un trabajador de la planta.
enum EstadoHoy { sinMarcar, enTurno, finalizado, ausente }

/// Registro facial del trabajador.
enum Biometria { sinRegistro, registrado, noAutoriza }

class TrabajadorPlanta {
  final int personalId;
  final String nombre;
  final String documento;
  final String? areaNombre;
  final String? turnoNombre;
  final String? turnoHoraInicio; // "06:00:00"
  final String? turnoHoraFin;
  final EstadoHoy estado;
  final DateTime? horaEntrada;
  final DateTime? horaSalida;
  final int minutosTarde;
  final Biometria biometria;
  final int fotosReferencia;
  /// Si está ausente: el motivo y lo que escribió la encargada.
  final MotivoAusencia? motivoAusencia;
  final String? detalleAusencia;

  const TrabajadorPlanta({
    required this.personalId,
    required this.nombre,
    required this.documento,
    this.areaNombre,
    this.turnoNombre,
    this.turnoHoraInicio,
    this.turnoHoraFin,
    required this.estado,
    this.horaEntrada,
    this.horaSalida,
    required this.minutosTarde,
    required this.biometria,
    required this.fotosReferencia,
    this.motivoAusencia,
    this.detalleAusencia,
  });

  String? get horarioTurno => turnoHoraInicio == null || turnoHoraFin == null
      ? null
      : '${turnoHoraInicio!.substring(0, 5)} – ${turnoHoraFin!.substring(0, 5)}';

  static DateTime? _fecha(dynamic v) => v == null ? null : DateTime.parse(v as String);

  factory TrabajadorPlanta.fromJson(Map<String, dynamic> j) {
    return TrabajadorPlanta(
      personalId: (j['personalId'] as num).toInt(),
      nombre: j['nombre'] as String,
      documento: j['documento'] as String? ?? '',
      areaNombre: j['areaNombre'] as String?,
      turnoNombre: j['turnoNombre'] as String?,
      turnoHoraInicio: j['turnoHoraInicio'] as String?,
      turnoHoraFin: j['turnoHoraFin'] as String?,
      estado: switch (j['estadoHoy']) {
        'EN_TURNO' => EstadoHoy.enTurno,
        'FINALIZADO' => EstadoHoy.finalizado,
        'AUSENTE' => EstadoHoy.ausente,
        _ => EstadoHoy.sinMarcar,
      },
      horaEntrada: _fecha(j['horaEntrada']),
      horaSalida: _fecha(j['horaSalida']),
      minutosTarde: (j['minutosTarde'] as num?)?.toInt() ?? 0,
      biometria: switch (j['biometria']) {
        'REGISTRADO' => Biometria.registrado,
        'NO_AUTORIZA' => Biometria.noAutoriza,
        _ => Biometria.sinRegistro, // incluye REVOCADO: puede volver a registrarse
      },
      fotosReferencia: (j['fotosReferencia'] as num?)?.toInt() ?? 0,
      motivoAusencia: MotivoAusencia.deCodigo(j['motivoAusencia'] as String?),
      detalleAusencia: j['detalleAusencia'] as String?,
    );
  }
}

/// La planta de la encargada con su gente, tal como la devuelve el backend.
class PlantaHoy {
  final int plantaId;
  final String plantaNombre;
  final String fecha;
  final int total;
  final int sinMarcar;
  final int enTurno;
  final int finalizados;
  final int ausentes;
  final List<TrabajadorPlanta> trabajadores;

  const PlantaHoy({
    required this.plantaId,
    required this.plantaNombre,
    required this.fecha,
    required this.total,
    required this.sinMarcar,
    required this.enTurno,
    required this.finalizados,
    this.ausentes = 0,
    required this.trabajadores,
  });

  factory PlantaHoy.fromJson(Map<String, dynamic> j) {
    return PlantaHoy(
      plantaId: (j['plantaId'] as num).toInt(),
      plantaNombre: j['plantaNombre'] as String,
      fecha: j['fecha'] as String,
      total: (j['total'] as num).toInt(),
      sinMarcar: (j['sinMarcar'] as num).toInt(),
      enTurno: (j['enTurno'] as num).toInt(),
      finalizados: (j['finalizados'] as num).toInt(),
      ausentes: (j['ausentes'] as num?)?.toInt() ?? 0,
      trabajadores: (j['trabajadores'] as List)
          .map((t) => TrabajadorPlanta.fromJson(t as Map<String, dynamic>))
          .toList(),
    );
  }
}
