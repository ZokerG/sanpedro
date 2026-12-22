import 'dart:convert';
import 'package:shared_preferences/shared_preferences.dart';
import 'api_client.dart';
import '../models/encargada.dart';

class AuthService {
  static const _keyToken = 'auth_token';
  static const _keySesion = 'auth_encargada';
  static const _keyUltimoCorreo = 'ultimo_correo';

  final ApiClient _api;
  AuthService(this._api);

  /// Login de la encargada de planta (correo + contraseña).
  Future<Encargada> login(String email, String password) async {
    final data = await _api.post('/auth/app/login', {
      'email': email,
      'password': password,
    });
    final token = data['token'] as String;
    _api.setToken(token);

    final encargada = Encargada.fromJson(data);

    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_keyToken, token);
    await prefs.setString(_keySesion, jsonEncode(encargada.toJson()));
    await prefs.setString(_keyUltimoCorreo, email);
    return encargada;
  }

  /// Último correo con el que se entró (se conserva al cerrar sesión).
  Future<String?> ultimoCorreo() async => (await SharedPreferences.getInstance()).getString(_keyUltimoCorreo);

  Future<void> cambiarPassword(String actual, String nueva) async {
    await _api.put('/cuenta/password', {
      'passwordActual': actual,
      'passwordNueva': nueva,
    });
  }

  Future<void> logout() async {
    _api.clearToken();
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_keyToken);
    await prefs.remove(_keySesion);
  }

  /// Restaura la sesión guardada sin llamar al backend.
  Future<Encargada?> restoreSession() async {
    final prefs = await SharedPreferences.getInstance();
    final token = prefs.getString(_keyToken);
    final sesion = prefs.getString(_keySesion);
    if (token == null || sesion == null) return null;
    try {
      final encargada = Encargada.fromJson(jsonDecode(sesion) as Map<String, dynamic>);
      _api.setToken(token);
      return encargada;
    } catch (_) {
      return null; // sesión de una versión anterior de la app
    }
  }
}
