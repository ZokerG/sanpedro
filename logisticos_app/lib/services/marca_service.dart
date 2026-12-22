import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../models/marca.dart';
import 'api_client.dart';

/// Marca del panel guardada en el teléfono: se arranca con ella y se actualiza en segundo plano.
/// Nunca lanza errores: sin red o con una respuesta rara, se queda con la que tiene.
class MarcaService {
  static const _clave = 'marca_guardada';

  final ApiClient _api;
  final SharedPreferences? _prefs;
  final Directory? _carpeta;

  MarcaService(this._api, {SharedPreferences? prefs, Directory? carpeta})
      : _prefs = prefs,
        _carpeta = carpeta;

  Future<SharedPreferences> get _p async => _prefs ?? await SharedPreferences.getInstance();
  Future<Directory> get _dir async => _carpeta ?? await getApplicationSupportDirectory();

  Future<Marca> guardada() async {
    try {
      final texto = (await _p).getString(_clave);
      if (texto == null) return Marca.defecto;
      final m = Marca.fromJson(jsonDecode(texto) as Map<String, dynamic>);
      // Si el archivo del logo se borró (p. ej. limpieza del sistema), se usa el de la app
      return m.logoRuta != null && !File(m.logoRuta!).existsSync() ? m.conLogo(null) : m;
    } catch (_) {
      return Marca.defecto;
    }
  }

  /// La marca del servidor si cambió (ya guardada), o null si es igual o no se pudo consultar.
  Future<Marca?> actualizar(Marca actual) async {
    try {
      final data = await _api.get('/configuracion/marca').timeout(const Duration(seconds: 10));
      var nueva = Marca.fromJson(Map<String, dynamic>.from(data as Map));
      nueva = nueva.conLogo(await _logo(nueva.logoVersion, actual));
      if (nueva == actual) return null;
      await (await _p).setString(_clave, jsonEncode(nueva.toJson()));
      return nueva;
    } catch (e) {
      debugPrint('Marca: no se pudo actualizar (${e.runtimeType})');
      return null;
    }
  }

  /// Ruta del logo para esta versión; solo se descarga si cambió. Si falla, se conserva el anterior.
  Future<String?> _logo(int? version, Marca actual) async {
    if (version == null) return null;
    if (version == actual.logoVersion && actual.logoRuta != null) return actual.logoRuta;
    try {
      final bytes = await _api.getBytes('/configuracion/marca/logo').timeout(const Duration(seconds: 15));
      final dir = await _dir;
      // Nombre con la versión: así la imagen en memoria no se confunde con la anterior
      final archivo = File('${dir.path}/logo_marca_$version');
      await archivo.writeAsBytes(bytes, flush: true);
      for (final viejo in dir.listSync().whereType<File>()) {
        final n = viejo.uri.pathSegments.last;
        if (n.startsWith('logo_marca_') && viejo.path != archivo.path) viejo.deleteSync();
      }
      return archivo.path;
    } catch (_) {
      return actual.logoRuta;
    }
  }
}
