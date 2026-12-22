import 'package:flutter/material.dart';
import 'dart:async';
import '../models/encargada.dart';
import '../models/marca.dart';
import '../features/planta/marcaciones_en_curso.dart';
import '../services/marca_service.dart';
import '../services/api_client.dart';
import '../services/auth_service.dart';
import '../services/asistencia_service.dart';
import '../services/biometria_service.dart';
import '../services/cola_marcaciones.dart';
import '../features/auth/screens/login_screen.dart';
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

  /// Igual que [of], pero null si no hay AppState (p. ej. en pruebas de un widget suelto).
  static AppStateController? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<AppState>()?.notifier;
}

class AppStateController extends ChangeNotifier {
  final ApiClient _api;
  final GlobalKey<NavigatorState> navigatorKey;

  late final AuthService authService;
  late final AsistenciaService asistenciaService;
  late BiometriaService biometriaService; // reemplazable en pruebas
  late final ColaMarcaciones cola;
  late final MarcaService marcaService;

  /// Envíos de marcaciones en curso: viven más que la pantalla de la planta.
  final marcaciones = MarcacionesEnCurso();

  /// Marca del panel (nombre, color y logo). Arranca con la guardada en el teléfono.
  Marca _marca = Marca.defecto;
  Marca get marca => _marca;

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
    marcaService = MarcaService(_api);

    _api.onUnauthorized = _sesionExpirada;
  }

  /// Aplica la marca guardada y la actualiza desde el servidor sin hacer esperar el arranque.
  Future<void> cargarMarca() async {
    final g = await marcaService.guardada();
    if (g != _marca) {
      _marca = g;
      notifyListeners();
    }
    unawaited(marcaService.actualizar(_marca).then((nueva) {
      if (nueva == null) return;
      _marca = nueva;
      notifyListeners();
    }));
  }

  /// Sesión iniciada (login o restaurada): arranca la cola de envíos pendientes.
  void iniciarSesion(Encargada encargada) {
    _encargada = encargada;
    cola.iniciar();
    notifyListeners();
  }

  Future<void> cerrarSesion() async {
    cola.detener();
    await authService.logout();
    _encargada = null;
    notifyListeners();
  }

  void _sesionExpirada() {
    cerrarSesion();
    navigatorKey.currentState?.pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()),
      (_) => false,
    );
  }
}
