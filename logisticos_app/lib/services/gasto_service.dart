import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';
import 'dart:convert';
import 'api_client.dart';
import '../models/solicitud_compra.dart';

class GastoService {
  final ApiClient _api;
  GastoService(this._api);

  Future<List<SolicitudCompra>> getMisGastos(int personalId) async {
    final data = await _api.get('/solicitudes-compra/personal/$personalId');
    return (data as List).map((j) => SolicitudCompra.fromJson(j)).toList();
  }

  Future<List<SolicitudCompra>> getPendientes() async {
    final data = await _api.get('/solicitudes-compra/pendientes');
    return (data as List).map((j) => SolicitudCompra.fromJson(j)).toList();
  }

  Future<SolicitudCompra> crearGasto({
    required int personalId,
    required String motivo,
    required double monto,
    required String categoria,
    String? fotoPath,
  }) async {
    final uri = Uri.parse('${ApiClient.baseUrl}/solicitudes-compra');
    final request = http.MultipartRequest('POST', uri);
    if (_api.token != null) {
      request.headers['Authorization'] = 'Bearer ${_api.token}';
    }
    request.fields['personalId'] = personalId.toString();
    request.files.add(http.MultipartFile.fromString(
      'solicitud',
      jsonEncode({'motivo': motivo, 'monto': monto, 'categoria': categoria}),
      contentType: MediaType('application', 'json'),
    ));

    if (fotoPath != null) {
      request.files.add(await http.MultipartFile.fromPath('foto', fotoPath));
    }

    final streamed = await request.send();
    final response = await http.Response.fromStream(streamed);
    if (response.statusCode == 401) {
      _api.onUnauthorized?.call();
      throw ApiException(401, 'Sesión expirada');
    }
    if (response.statusCode >= 300) {
      try {
        final body = jsonDecode(response.body) as Map;
        throw ApiException(response.statusCode, (body['message'] ?? body['error'] ?? 'Error').toString());
      } catch (e) {
        if (e is ApiException) rethrow;
        throw ApiException(response.statusCode, 'Error ${response.statusCode}');
      }
    }
    return SolicitudCompra.fromJson(jsonDecode(response.body));
  }

  Future<SolicitudCompra> aprobar(int id, int aprobadorId) async {
    final data = await _api.patch('/solicitudes-compra/$id/aprobar?aprobadorId=$aprobadorId', {});
    return SolicitudCompra.fromJson(data);
  }

  Future<SolicitudCompra> rechazar(int id, {String? nota}) async {
    final query = nota != null ? '?nota=${Uri.encodeComponent(nota)}' : '';
    final data = await _api.patch('/solicitudes-compra/$id/rechazar$query', {});
    return SolicitudCompra.fromJson(data);
  }

  Future<SolicitudCompra> subirComprobante(int id, String comprobantePath) async {
    final uri = Uri.parse('${ApiClient.baseUrl}/solicitudes-compra/$id/transferencia');
    final request = http.MultipartRequest('POST', uri);
    if (_api.token != null) {
      request.headers['Authorization'] = 'Bearer ${_api.token}';
    }
    request.files.add(await http.MultipartFile.fromPath('comprobante', comprobantePath));

    final streamed = await request.send();
    final response = await http.Response.fromStream(streamed);
    if (response.statusCode == 401) {
      _api.onUnauthorized?.call();
      throw ApiException(401, 'Sesión expirada');
    }
    if (response.statusCode >= 300) {
      try {
        final body = jsonDecode(response.body) as Map;
        throw ApiException(response.statusCode, (body['message'] ?? body['error'] ?? 'Error').toString());
      } catch (e) {
        if (e is ApiException) rethrow;
        throw ApiException(response.statusCode, 'Error ${response.statusCode}');
      }
    }
    return SolicitudCompra.fromJson(jsonDecode(response.body));
  }
}
