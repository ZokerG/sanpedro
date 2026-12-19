import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:uuid/uuid.dart';

import 'api_client.dart';
import 'asistencia_service.dart';
import 'ubicacion_service.dart';

/// Marcación guardada en el celular hasta que el servidor la confirme.
class MarcacionPendiente {
  final String clave;
  final String tipo; // 'entrada' | 'salida'
  final int personalId;
  final String nombre;
  final String fotoPath;
  final DateTime capturadoEn;
  final String? error; // motivo si el servidor la rechazó
  /// Planta en la que se marcó (null en las guardadas por la versión anterior de la app).
  final int? plantaId;
  /// Ubicación del celular al tomar la foto (null si no se pudo leer).
  final UbicacionCelular? ubicacion;

  const MarcacionPendiente({
    required this.clave,
    required this.tipo,
    required this.personalId,
    required this.nombre,
    required this.fotoPath,
    required this.capturadoEn,
    this.error,
    this.plantaId,
    this.ubicacion,
  });

  MarcacionPendiente conError(String mensaje) => MarcacionPendiente(
        clave: clave,
        tipo: tipo,
        personalId: personalId,
        nombre: nombre,
        fotoPath: fotoPath,
        capturadoEn: capturadoEn,
        error: mensaje,
        plantaId: plantaId,
        ubicacion: ubicacion,
      );

  Map<String, dynamic> toJson() => {
        'clave': clave,
        'tipo': tipo,
        'personalId': personalId,
        'nombre': nombre,
        'fotoPath': fotoPath,
        'capturadoEn': capturadoEn.toIso8601String(),
        'error': error,
        'plantaId': plantaId,
        if (ubicacion != null) ...{
          'latitud': ubicacion!.latitud,
          'longitud': ubicacion!.longitud,
          'precision': ubicacion!.precisionMetros,
          'simulada': ubicacion!.simulada,
        },
      };

  factory MarcacionPendiente.fromJson(Map<String, dynamic> j) => MarcacionPendiente(
        clave: j['clave'] as String,
        tipo: j['tipo'] as String,
        personalId: (j['personalId'] as num).toInt(),
        nombre: j['nombre'] as String,
        fotoPath: j['fotoPath'] as String,
        capturadoEn: DateTime.parse(j['capturadoEn'] as String),
        error: j['error'] as String?,
        plantaId: (j['plantaId'] as num?)?.toInt(),
        ubicacion: j['latitud'] == null || j['longitud'] == null
            ? null
            : UbicacionCelular(
                latitud: (j['latitud'] as num).toDouble(),
                longitud: (j['longitud'] as num).toDouble(),
                precisionMetros: (j['precision'] as num?)?.toDouble() ?? 9999,
                simulada: j['simulada'] as bool? ?? false,
              ),
      );
}

/// Resultado inmediato al registrar una marcación.
enum ResultadoMarcacion { enviada, pendiente, rechazada }

/// Respuesta al registrar una marcación desde la pantalla.
class RespuestaMarcacion {
  final ResultadoMarcacion resultado;

  /// Motivo del rechazo que devolvió el servidor (p. ej. el rostro no coincide).
  final String? mensaje;

  /// Estado de la verificación facial cuando se registró (VERIFICADA, PENDIENTE, SIN_BIOMETRIA...).
  final String? verificacion;

  /// Estado de la ubicación cuando se registró (VERIFICADA o NO_VERIFICADA).
  final String? ubicacion;

  const RespuestaMarcacion(this.resultado, {this.mensaje, this.verificacion, this.ubicacion});
}

/// Cola de marcaciones: se guardan en el celular y se envían en cuanto hay señal.
/// Cada una lleva una clave única, así que un reintento nunca la duplica en el servidor.
class ColaMarcaciones extends ChangeNotifier {
  static const _keyCola = 'cola_marcaciones';

  final AsistenciaService _asistencia;
  final _uuid = const Uuid();

  List<MarcacionPendiente> _items = [];
  bool _enviando = false;
  /// Claves que se están enviando ahora: evita mandar la misma marcación dos veces a la vez
  /// (el envío inmediato y el reintento periódico podían coincidir).
  final Set<String> _enEnvio = {};
  Timer? _timer;
  StreamSubscription<List<ConnectivityResult>>? _conexion;

  /// Se llama cuando alguna marcación pendiente llegó al servidor.
  VoidCallback? onEnviadas;

  ColaMarcaciones(this._asistencia);

  /// Esperando señal para enviarse.
  List<MarcacionPendiente> get pendientes => _items.where((m) => m.error == null).toList();

  /// Rechazadas por el servidor (con su motivo).
  List<MarcacionPendiente> get rechazadas => _items.where((m) => m.error != null).toList();

  bool tienePendiente(int personalId) => pendientes.any((m) => m.personalId == personalId);

  /// Carga la cola guardada y empieza a reintentar (cada 30 s y al recuperar la conexión).
  Future<void> iniciar() async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_keyCola);
    if (raw != null) {
      try {
        _items = (jsonDecode(raw) as List)
            .map((j) => MarcacionPendiente.fromJson(j as Map<String, dynamic>))
            .toList();
      } catch (_) {
        _items = [];
      }
    }
    notifyListeners();
    _timer ??= Timer.periodic(const Duration(seconds: 30), (_) => procesar());
    _conexion ??= Connectivity().onConnectivityChanged.listen((estado) {
      if (!estado.contains(ConnectivityResult.none)) procesar();
    });
    procesar();
  }

  void detener() {
    _timer?.cancel();
    _timer = null;
    _conexion?.cancel();
    _conexion = null;
  }

  /// Envía la marcación de inmediato. Solo si no hay señal (o se agota el tiempo) se guarda en el
  /// celular para reenviarla después con la misma clave; si el servidor la rechaza (p. ej. el rostro
  /// no coincide) no se guarda: la encargada ve el motivo y repite la foto.
  Future<RespuestaMarcacion> registrar({
    required String tipo,
    required int plantaId,
    required UbicacionCelular? ubicacion,
    required int personalId,
    required String nombre,
    required String fotoTemporal,
  }) async {
    final clave = _uuid.v4();
    final capturadoEn = DateTime.now();
    try {
      final estado = await _asistencia.enviarMarcacion(
        tipo: tipo,
        plantaId: plantaId,
        ubicacion: ubicacion,
        personalId: personalId,
        clave: clave,
        capturadoEn: capturadoEn,
        fotoPath: fotoTemporal,
      );
      return RespuestaMarcacion(ResultadoMarcacion.enviada,
          verificacion: estado.verificacion, ubicacion: estado.ubicacion);
    } on ApiException catch (e) {
      return RespuestaMarcacion(ResultadoMarcacion.rechazada, mensaje: e.message);
    } catch (e) {
      debugPrint('Marcación $clave sin enviar (sin señal), queda guardada: $e');
      final destino = await _carpetaFotos();
      final fotoPath = '${destino.path}/$clave.jpg';
      await File(fotoTemporal).copy(fotoPath);
      _items.add(MarcacionPendiente(
        clave: clave,
        tipo: tipo,
        personalId: personalId,
        nombre: nombre,
        fotoPath: fotoPath,
        capturadoEn: capturadoEn,
        plantaId: plantaId,
        ubicacion: ubicacion,
      ));
      await _guardar();
      notifyListeners();
      return const RespuestaMarcacion(ResultadoMarcacion.pendiente);
    }
  }

  /// Reintenta todas las marcaciones pendientes, en orden.
  Future<void> procesar() async {
    if (_enviando) return;
    _enviando = true;
    var alguna = false;
    try {
      for (final m in pendientes.where((x) => !_enEnvio.contains(x.clave)).toList()) {
        final (resultado, _) = await _enviar(m, notificar: false);
        if (resultado == ResultadoMarcacion.pendiente) break; // sin señal: se intenta luego
        if (resultado == ResultadoMarcacion.enviada) alguna = true;
      }
    } finally {
      _enviando = false;
    }
    if (alguna) onEnviadas?.call();
  }

  /// Descarta una marcación rechazada (después de que la encargada vio el motivo).
  Future<void> descartar(String clave) async {
    final m = _items.where((x) => x.clave == clave).firstOrNull;
    if (m == null) return;
    _items.remove(m);
    await _borrarFoto(m);
    await _guardar();
    notifyListeners();
  }

  Future<(ResultadoMarcacion, String?)> _enviar(MarcacionPendiente m, {bool notificar = true}) async {
    if (!_enEnvio.add(m.clave)) return (ResultadoMarcacion.pendiente, null);
    try {
      return await _enviarAhora(m, notificar: notificar);
    } finally {
      _enEnvio.remove(m.clave);
    }
  }

  Future<(ResultadoMarcacion, String?)> _enviarAhora(MarcacionPendiente m, {required bool notificar}) async {
    try {
      await _asistencia.enviarMarcacion(
        tipo: m.tipo,
        plantaId: m.plantaId,
        ubicacion: m.ubicacion,
        personalId: m.personalId,
        clave: m.clave,
        capturadoEn: m.capturadoEn,
        fotoPath: m.fotoPath,
      );
      _items.removeWhere((x) => x.clave == m.clave);
      await _borrarFoto(m);
      await _guardar();
      notifyListeners();
      if (notificar) onEnviadas?.call();
      return (ResultadoMarcacion.enviada, null);
    } on ApiException catch (e) {
      // 401: la sesión expiró (ApiClient ya lleva al login); 5xx: falla temporal del servidor
      if (e.statusCode == 401 || e.statusCode >= 500) {
        return (ResultadoMarcacion.pendiente, null);
      }
      // 4xx: el servidor la rechazó (p. ej. ya tenía entrada): no tiene sentido reintentar
      final i = _items.indexWhere((x) => x.clave == m.clave);
      if (i >= 0) _items[i] = m.conError(e.message);
      await _guardar();
      notifyListeners();
      return (ResultadoMarcacion.rechazada, e.message);
    } catch (e) {
      debugPrint('Marcación ${m.clave} sin enviar (sin señal): $e');
      return (ResultadoMarcacion.pendiente, null);
    }
  }

  Future<Directory> _carpetaFotos() async {
    final base = await getApplicationSupportDirectory();
    final dir = Directory('${base.path}/marcaciones');
    if (!await dir.exists()) await dir.create(recursive: true);
    return dir;
  }

  Future<void> _borrarFoto(MarcacionPendiente m) async {
    try {
      final f = File(m.fotoPath);
      if (await f.exists()) await f.delete();
    } catch (_) {}
  }

  Future<void> _guardar() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_keyCola, jsonEncode(_items.map((m) => m.toJson()).toList()));
  }

  @override
  void dispose() {
    detener();
    super.dispose();
  }
}
