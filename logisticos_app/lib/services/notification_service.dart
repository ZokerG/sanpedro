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

  Future<void> init() async {
    try {
      final messaging = FirebaseMessaging.instance;

      final settings = await messaging.requestPermission(
        alert: true,
        badge: true,
        sound: true,
      );

      debugPrint('FCM permission: ${settings.authorizationStatus}');

      if (settings.authorizationStatus == AuthorizationStatus.authorized) {
        final token = await messaging.getToken();
        debugPrint('FCM token obtained: ${token?.substring(0, 20)}...');
        if (token != null) {
          final plataforma =
              defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID';
          onTokenReceived(token, plataforma);
        }
      } else {
        debugPrint('FCM permission denied: ${settings.authorizationStatus}');
      }
    } catch (e) {
      debugPrint('FCM init error: $e');
    }

    // App abierta desde notificación con la app terminada
    final initialMessage =
        await FirebaseMessaging.instance.getInitialMessage();
    if (initialMessage != null) {
      WidgetsBinding.instance
          .addPostFrameCallback((_) => onNavigateToNoticias());
    }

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
