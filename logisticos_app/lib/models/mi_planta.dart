/// Planta a cargo de la encargada (pantalla "Mis plantas").
class MiPlanta {
  final int id;
  final String nombre;
  final String? direccion;
  final double? latitud;
  final double? longitud;
  final int radioMetros;
  final int trabajadores;
  final int enTurno;

  const MiPlanta({
    required this.id,
    required this.nombre,
    this.direccion,
    this.latitud,
    this.longitud,
    this.radioMetros = 150,
    this.trabajadores = 0,
    this.enTurno = 0,
  });

  bool get tieneUbicacion => latitud != null && longitud != null;

  factory MiPlanta.fromJson(Map<String, dynamic> j) => MiPlanta(
        id: (j['id'] as num).toInt(),
        nombre: j['nombre'] as String,
        direccion: j['direccion'] as String?,
        latitud: (j['latitud'] as num?)?.toDouble(),
        longitud: (j['longitud'] as num?)?.toDouble(),
        radioMetros: (j['radioMetros'] as num?)?.toInt() ?? 150,
        trabajadores: (j['trabajadores'] as num?)?.toInt() ?? 0,
        enTurno: (j['enTurno'] as num?)?.toInt() ?? 0,
      );
}
