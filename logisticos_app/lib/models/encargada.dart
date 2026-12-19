/// Planta asignada (id y nombre), como llega en el login.
class PlantaResumen {
  final int id;
  final String nombre;

  const PlantaResumen({required this.id, required this.nombre});

  Map<String, dynamic> toJson() => {'id': id, 'nombre': nombre};

  factory PlantaResumen.fromJson(Map<String, dynamic> j) =>
      PlantaResumen(id: (j['id'] as num).toInt(), nombre: j['nombre'] as String);
}

/// Sesión de la encargada de planta.
class Encargada {
  final int usuarioId;
  final String nombre;
  final String correo;
  final List<PlantaResumen> plantas;

  const Encargada({
    required this.usuarioId,
    required this.nombre,
    required this.correo,
    required this.plantas,
  });

  Map<String, dynamic> toJson() => {
        'usuarioId': usuarioId,
        'nombre': nombre,
        'correo': correo,
        'plantas': plantas.map((p) => p.toJson()).toList(),
      };

  factory Encargada.fromJson(Map<String, dynamic> j) => Encargada(
        usuarioId: (j['usuarioId'] as num).toInt(),
        nombre: j['nombre'] as String,
        correo: j['correo'] as String,
        plantas: j['plantas'] is List
            ? (j['plantas'] as List).map((p) => PlantaResumen.fromJson(p as Map<String, dynamic>)).toList()
            // Sesión guardada por la versión anterior (una sola planta)
            : j['plantaId'] != null
                ? [PlantaResumen(id: (j['plantaId'] as num).toInt(), nombre: j['plantaNombre'] as String? ?? 'Planta')]
                : const [],
      );
}
