import 'package:flutter/material.dart';

/// Marca de la empresa que se configura en el panel (Configuración → Marca).
@immutable
class Marca {
  final String nombreComercial;
  final Color colorPrimario;
  final int? logoVersion;

  /// Logo descargado en el teléfono (null = usar el de la app).
  final String? logoRuta;

  const Marca({required this.nombreComercial, required this.colorPrimario, this.logoVersion, this.logoRuta});

  static const defecto = Marca(nombreComercial: 'Alpha Digital', colorPrimario: Color(0xFF1623D4));

  factory Marca.fromJson(Map<String, dynamic> j) {
    final nombre = (j['nombreComercial'] as String?)?.trim();
    return Marca(
      nombreComercial: nombre == null || nombre.isEmpty ? defecto.nombreComercial : nombre,
      colorPrimario: colorDesdeHex(j['colorPrimario'] as String?) ?? defecto.colorPrimario,
      logoVersion: (j['logoVersion'] as num?)?.toInt(),
      logoRuta: j['logoRuta'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'nombreComercial': nombreComercial,
        'colorPrimario': '#${(colorPrimario.toARGB32() & 0xFFFFFF).toRadixString(16).padLeft(6, '0').toUpperCase()}',
        'logoVersion': logoVersion,
        'logoRuta': logoRuta,
      };

  Marca conLogo(String? ruta) =>
      Marca(nombreComercial: nombreComercial, colorPrimario: colorPrimario, logoVersion: logoVersion, logoRuta: ruta);

  /// "#RRGGBB" → Color; cualquier otra cosa → null.
  static Color? colorDesdeHex(String? hex) {
    final m = RegExp(r'^#?([0-9a-fA-F]{6})$').firstMatch(hex?.trim() ?? '');
    return m == null ? null : Color(0xFF000000 | int.parse(m.group(1)!, radix: 16));
  }

  @override
  bool operator ==(Object other) =>
      other is Marca &&
      other.nombreComercial == nombreComercial &&
      other.colorPrimario == colorPrimario &&
      other.logoVersion == logoVersion &&
      other.logoRuta == logoRuta;

  @override
  int get hashCode => Object.hash(nombreComercial, colorPrimario, logoVersion, logoRuta);
}
