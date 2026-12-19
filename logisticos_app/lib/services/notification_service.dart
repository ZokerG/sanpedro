import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

class NotificationService {
  final void Function(String token, String plataforma) onTokenReceived;
  final VoidCallback onNavigateToNoticias;
  final GlobalKey<NavigatorState> navigatorKey;

  NotificationService({
    required this.onTokenReceived,
    required this.onNavigateToNoticias,
    required this.navigatorKey,
  });

  bool _listenersRegistrados = false;

  static bool get _esIOS => defaultTargetPlatform == TargetPlatform.iOS;
  static String get _plataforma => _esIOS ? 'IOS' : 'ANDROID';

  Future<void> init() async {
    final messaging = FirebaseMessaging.instance;
    _registrarListeners(messaging);

    try {
      final settings = await messaging.requestPermission(
        alert: true,
        badge: true,
        sound: true,
      );
      debugPrint('FCM permission: ${settings.authorizationStatus}');

      final permitido = settings.authorizationStatus == AuthorizationStatus.authorized ||
          settings.authorizationStatus == AuthorizationStatus.provisional;
      if (!permitido) return;

      // En iOS, FCM necesita primero el token de APNs, que Apple entrega unos
      // segundos después de aceptar el permiso. Si no llega a tiempo, el token
      // se registra después mediante onTokenRefresh.
      if (_esIOS && !await _esperarTokenApns(messaging)) {
        debugPrint('FCM: APNs aún no entregó el token; se registrará cuando llegue.');
        return;
      }

      final token = await messaging.getToken();
      if (token != null) {
        debugPrint('FCM token obtained: ${token.substring(0, 20)}...');
        onTokenReceived(token, _plataforma);
      }
    } catch (e) {
      debugPrint('FCM init error: $e');
    }

    // App abierta desde notificación con la app terminada
    final initialMessage = await messaging.getInitialMessage();
    if (initialMessage != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) => onNavigateToNoticias());
    }
  }

  /// Espera hasta ~10 s a que iOS entregue el token de APNs.
  Future<bool> _esperarTokenApns(FirebaseMessaging messaging) async {
    for (var intento = 0; intento < 10; intento++) {
      if (await messaging.getAPNSToken() != null) return true;
      await Future.delayed(const Duration(seconds: 1));
    }
    return false;
  }

  /// Se registran una sola vez, aunque init() se llame en cada inicio de sesión.
  void _registrarListeners(FirebaseMessaging messaging) {
    if (_listenersRegistrados) return;
    _listenersRegistrados = true;

    // Token nuevo o renovado por Firebase (o que llegó tarde en iOS)
    messaging.onTokenRefresh.listen((token) => onTokenReceived(token, _plataforma));

    // Notificación mientras la app está en primer plano
    FirebaseMessaging.onMessage.listen(_handleForeground);

    // Usuario toca la notificación con la app en segundo plano
    FirebaseMessaging.onMessageOpenedApp.listen(_handleNotificationTap);
  }

  void _handleForeground(RemoteMessage message) {
    final context = navigatorKey.currentContext;
    if (context == null) return;

    final title = message.notification?.title ?? 'Nueva noticia';
    final body = message.notification?.body;

    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        behavior: SnackBarBehavior.floating,
        backgroundColor: const Color(0xFF1A1A1A),
        duration: const Duration(seconds: 6),
        margin: const EdgeInsets.all(12),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        content: Row(
          children: [
            const Icon(Icons.campaign_rounded, color: Colors.white, size: 22),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: const TextStyle(
                      fontWeight: FontWeight.w700,
                      color: Colors.white,
                      fontSize: 13,
                    ),
                  ),
                  if (body != null) ...[
                    const SizedBox(height: 2),
                    Text(
                      body,
                      style: const TextStyle(
                        color: Colors.white70,
                        fontSize: 12,
                      ),
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
        action: SnackBarAction(
          label: 'Ver',
          textColor: Colors.amber,
          onPressed: onNavigateToNoticias,
        ),
      ),
    );
  }

  void _handleNotificationTap(RemoteMessage message) {
    onNavigateToNoticias();
  }
}
