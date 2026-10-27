import 'package:flutter/material.dart';
import '../models/logistico.dart';
import '../services/api_client.dart';
import '../services/auth_service.dart';
import '../services/personal_service.dart';
import '../services/jornada_service.dart';
import '../services/noticia_service.dart';
import '../services/notification_service.dart';
import '../services/documento_service.dart';
import '../services/gasto_service.dart';
import '../features/auth/screens/login_screen.dart';
import '../features/shell/main_shell.dart';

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
  late final PersonalService personalService;
  late final JornadaService jornadaService;
  late final NoticiaService noticiaService;
  late final NotificationService notificationService;
  late final DocumentoService documentoService;
  late final GastoService gastoService;

  Logistico? _logistico;
  Logistico? get logistico => _logistico;

  AppStateController({GlobalKey<NavigatorState>? navigatorKey})
    : _api = ApiClient(),
      navigatorKey = navigatorKey ?? GlobalKey<NavigatorState>() {
    authService = AuthService(_api);
    personalService = PersonalService(_api);
    jornadaService = JornadaService(_api);
    noticiaService = NoticiaService(_api);
    documentoService = DocumentoService(_api);
    gastoService = GastoService(_api);

    notificationService = NotificationService(
      navigatorKey: this.navigatorKey,
      onTokenReceived: (token, plataforma) {
        _registerFcmToken(token, plataforma);
      },
      onNavigateToNoticias: _navigateToNoticias,
    );

    _api.onUnauthorized = _handleSessionExpired;
  }

  void _navigateToNoticias() {
    navigatorKey.currentState?.pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const MainShell(initialIndex: 4)),
      (_) => false,
    );
  }

  void _handleSessionExpired() {
    authService.logout();
    _logistico = null;
    notifyListeners();
    navigatorKey.currentState?.pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()),
      (_) => false,
    );
  }

  void setLogistico(Logistico logistico) {
    _logistico = logistico;
    notifyListeners();
  }

  void updateFotoPerfil(String fotoPerfil) {
    if (_logistico == null) return;
    _logistico = _logistico!.copyWith(fotoPerfil: fotoPerfil);
    notifyListeners();
  }

  void clearSession() {
    _logistico = null;
    notifyListeners();
  }

  void _registerFcmToken(String fcmToken, String plataforma) async {
    if (_logistico == null) return;
    try {
      await _api.post('/device-tokens', {
        'usuarioId': _logistico!.id,
        'fcmToken': fcmToken,
        'plataforma': plataforma,
      });
      debugPrint('FCM token registered successfully');
    } catch (e) {
      debugPrint('FCM token registration error: $e');
    }
  }
}
