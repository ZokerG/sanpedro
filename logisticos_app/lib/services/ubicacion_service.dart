import 'dart:math';

import 'package:flutter/foundation.dart';
import 'package:geolocator/geolocator.dart';

/// Ubicación del celular de la encargada al tomar la foto.
class UbicacionCelular {
  final double latitud;
  final double longitud;
  final double precisionMetros;
  final bool simulada;

  const UbicacionCelular({
    required this.latitud,
    required this.longitud,
    required this.precisionMetros,
    this.simulada = false,
  });

  /// Campos que se envían con la marcación.
  Map<String, String> toFields() => {
        'latitud': latitud.toString(),
        'longitud': longitud.toString(),
        'precisionMetros': precisionMetros.toStringAsFixed(1),
        'simulada': simulada.toString(),
      };
}

/// Lee el GPS del celular. Nunca lanza: si no hay permiso, el GPS está apagado o no responde,
/// devuelve null y la marcación se envía sin ubicación (el servidor la deja con novedad).
class UbicacionService {
  /// Por encima de este error la ubicación no es confiable (igual que en el servidor).
  static const precisionMaxima = 100.0;
  static const _radioTierra = 6371000.0;

  Future<UbicacionCelular?> leer() async {
    try {
      if (!await Geolocator.isLocationServiceEnabled()) return null;
      var permiso = await Geolocator.checkPermission();
      if (permiso == LocationPermission.denied) {
        permiso = await Geolocator.requestPermission();
      }
      if (permiso == LocationPermission.denied || permiso == LocationPermission.deniedForever) {
        return null;
      }
      final p = await Geolocator.getCurrentPosition(
        locationSettings: const LocationSettings(
          accuracy: LocationAccuracy.high,
          timeLimit: Duration(seconds: 10),
        ),
      );
      return UbicacionCelular(
        latitud: p.latitude,
        longitud: p.longitude,
        precisionMetros: p.accuracy,
        simulada: p.isMocked,
      );
    } catch (e) {
      debugPrint('Ubicación no disponible: $e');
      return null;
    }
  }

  /// Distancia en metros (haversine), igual que en el servidor.
  static int distanciaMetros(double lat1, double lon1, double lat2, double lon2) {
    double rad(double g) => g * pi / 180;
    final dLat = rad(lat2 - lat1);
    final dLon = rad(lon2 - lon1);
    final a = sin(dLat / 2) * sin(dLat / 2) + cos(rad(lat1)) * cos(rad(lat2)) * sin(dLon / 2) * sin(dLon / 2);
    return (2 * _radioTierra * asin(min(1.0, sqrt(a)))).round();
  }

  /// "350 m" o "2,3 km".
  static String formatoDistancia(int metros) =>
      metros < 1000 ? '$metros m' : '${(metros / 1000).toStringAsFixed(1).replaceAll('.', ',')} km';
}
