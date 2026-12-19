import 'package:flutter/material.dart';
import '../models/encargada.dart';
import '../services/api_client.dart';
import '../services/auth_service.dart';
import '../services/asistencia_service.dart';
import '../services/biometria_service.dart';
import '../services/cola_marcaciones.dart';
import '../services/notification_service.dart';
import '../features/auth/screens/login_screen.dart';
import '../features/plantas/mis_plantas_screen.dart';
import '../services/ubicacion_service.dart';

class AppState extends InheritedNotifier<AppStateController> {
  const AppState({
    super.key,
    required AppStateController controller,
    required super.child,
  }) : super(notifier: controller);

  static AppStateController of(BuildContext context) {
    final state = context.dependOnInheritedWidgetOfExactType<AppState>();
    assert(state != null, 'AppState not found in widget tree');
    return state!.notifier!;
  }
}

class AppStateController extends ChangeNotifier {
  final ApiClient _api;
  final GlobalKey<NavigatorState> navigatorKey;

  late final AuthService authService;
  late final AsistenciaService asistenciaService;
  late final BiometriaService biometriaService;
  late final ColaMarcaciones cola;
  late final NotificationService notificationService;

  /// GPS del celular. Se puede reemplazar en las pruebas.
  UbicacionService ubicacionService = UbicacionService();

  Encargada? _encargada;
  Encargada? get encargada => _encargada;

  AppStateController({GlobalKey<NavigatorState>? navigatorKey})
      : _api = ApiClient(),
        navigatorKey = navigatorKey ?? GlobalKey<NavigatorState>() {
    authService = AuthService(_api);
    asistenciaService = AsistenciaService(_api);
    biometriaService = BiometriaService(_api);
    cola = ColaMarcaciones(asistenciaService);

    notificationService = NotificationService(
      navigatorKey: this.navigatorKey,
      onTokenReceived: _registrarTokenFcm,
      onNavigateToNoticias: _irAPlantas,
    );

    _api.onUnauthorized = _sesionExpirada;
  }

  /// Sesión iniciada (login o restaurada): arranca la cola de envíos pendientes.
  void iniciarSesion(Encargada encargada) {
    _encargada = encargada;
    cola.iniciar();
    notificationService.init();
    notifyListeners();
  }

  Future<void> cerrarSesion() async {
    cola.detener();
    await authService.logout();
    _encargada = null;
    notifyListeners();
  }

  void _irAPlantas() {
    navigatorKey.currentState?.pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const MisPlantasScreen()),
      (_) => false,
    );
  }

  void _sesionExpirada() {
    cerrarSesion();
    navigatorKey.currentState?.pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()),
      (_) => false,
    );
  }

  Future<void> _registrarTokenFcm(String fcmToken, String plataforma) async {
    if (_encargada == null) return;
    try {
      await _api.post('/device-tokens', {'fcmToken': fcmToken, 'plataforma': plataforma});
    } catch (e) {
      debugPrint('Registro de token FCM: $e');
    }
  }
}
