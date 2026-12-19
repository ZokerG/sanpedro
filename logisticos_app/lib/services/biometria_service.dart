import 'dart:async';
import 'dart:typed_data';
import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';
import 'api_client.dart';

/// Registro facial de los trabajadores: autorización firmada y fotos de referencia.
class BiometriaService {
  final ApiClient _api;
  BiometriaService(this._api);

  /// Texto de autorización (con el nombre y documento del trabajador) y su versión.
  Future<(String version, String texto)> textoAutorizacion(int plantaId, int personalId) async {
    final data = await _api.get('/encargado/trabajadores/$personalId/autorizacion?plantaId=$plantaId')
        as Map<String, dynamic>;
    return (data['version'] as String, data['texto'] as String);
  }

  Future<void> registrar({
    required int plantaId,
    required int personalId,
    required Uint8List firmaPng,
    required List<String> fotos,
  }) async {
    final archivos = [
      http.MultipartFile.fromBytes('firma', firmaPng, filename: 'firma.png', contentType: MediaType('image', 'png')),
      for (final f in fotos)
        await http.MultipartFile.fromPath('fotos', f, contentType: MediaType('image', 'jpeg')),
    ];
    await _api
        .postMultipart('/encargado/trabajadores/$personalId/registro-facial?plantaId=$plantaId', {}, archivos)
        .timeout(const Duration(seconds: 60));
  }

  Future<void> registrarNoAutoriza(int plantaId, int personalId, String? observacion) async {
    await _api.post('/encargado/trabajadores/$personalId/no-autoriza?plantaId=$plantaId', {'observacion': observacion});
  }
}
