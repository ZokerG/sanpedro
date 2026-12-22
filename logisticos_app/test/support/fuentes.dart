import 'package:flutter/foundation.dart';
import 'package:google_fonts/google_fonts.dart';

/// En las pruebas no hay red: google_fonts no puede bajar las fuentes y lo reporta como error.
/// Esto ignora solo esos errores, deja pasar cualquier otro y restaura el manejador al final.
Future<void> sinErroresDeFuentes(Future<void> Function() cuerpo) async {
  GoogleFonts.config.allowRuntimeFetching = false;
  final original = FlutterError.onError;
  FlutterError.onError = (d) {
    final t = d.exceptionAsString();
    if (t.contains('GoogleFonts') || t.contains('google_fonts')) return;
    original?.call(d);
  };
  try {
    await cuerpo();
  } finally {
    FlutterError.onError = original;
  }
}
