import 'dart:async';
import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';
import 'api_client.dart';
import '../models/mi_planta.dart';
import '../models/motivo_ausencia.dart';
import '../models/planta_hoy.dart';
import 'ubicacion_service.dart';

/// Resultado de una marcación aceptada: verificación facial y de ubicación.
typedef EstadoMarcacion = ({String? verificacion, String? ubicacion});

class AsistenciaService {
  final ApiClient _api;
  AsistenciaService(this._api);

  /// Plantas a cargo de la encargada.
  Future<List<MiPlanta>> misPlantas() async {
    final data = await _api.get('/encargado/plantas') as List<dynamic>;
    return data.map((j) => MiPlanta.fromJson(j as Map<String, dynamic>)).toList();
  }

  Future<PlantaHoy> obtenerPlanta(int plantaId) async {
    final data = await _api.get('/encargado/plantas/$plantaId') as Map<String, dynamic>;
    return PlantaHoy.fromJson(data);
  }

  /// Registra que el trabajador no vino hoy. Necesita conexión (no pasa por la cola).
  Future<void> registrarAusencia({
    required int plantaId,
    required int personalId,
    required MotivoAusencia motivo,
    String? detalle,
  }) async {
    await _api.post('/encargado/trabajadores/$personalId/ausencia', {
      'plantaId': plantaId,
      'motivo': motivo.codigo,
      if (detalle != null && detalle.trim().isNotEmpty) 'detalle': detalle.trim(),
    }).timeout(const Duration(seconds: 20));
  }

  /// Quita la ausencia de hoy (se equivocó o el trabajador llegó).
  Future<void> quitarAusencia({required int plantaId, required int personalId}) async {
    await _api
        .delete('/encargado/trabajadores/$personalId/ausencia?plantaId=$plantaId')
        .timeout(const Duration(seconds: 20));
  }

  /// Envía una marcación (entrada o salida) con su foto y la ubicación del celular, y devuelve
  /// cómo quedó: verificación facial (VERIFICADA, PENDIENTE, SIN_BIOMETRIA...) y de ubicación.
  /// Lanza [ApiException] si el servidor la rechaza, u otra excepción si no hay red.
  Future<EstadoMarcacion> enviarMarcacion({
    required String tipo, // 'entrada' | 'salida'
    required int? plantaId,
    required UbicacionCelular? ubicacion,
    required int personalId,
    required String clave,
    required DateTime capturadoEn,
    required String fotoPath,
  }) async {
    final foto = await http.MultipartFile.fromPath(
      'foto',
      fotoPath,
      contentType: MediaType('image', 'jpeg'),
    );
    final data = await _api
        .postMultipart(
          '/encargado/asistencia/$tipo',
          {
            'personalId': personalId.toString(),
            'clave': clave,
            'capturadoEn': capturadoEn.toIso8601String(),
            if (plantaId != null) 'plantaId': plantaId.toString(),
            ...?ubicacion?.toFields(),
          },
          [foto],
        )
        .timeout(const Duration(seconds: 40));
    final entrada = tipo == 'entrada';
    return (
      verificacion: data[entrada ? 'verificacionEntrada' : 'verificacionSalida'] as String?,
      ubicacion: data[entrada ? 'ubicacionEntrada' : 'ubicacionSalida'] as String?,
    );
  }
}
