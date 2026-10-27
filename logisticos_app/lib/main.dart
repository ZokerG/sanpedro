import 'package:flutter/material.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'firebase_options.dart';
import 'core/theme/app_theme.dart';
import 'core/config/brand_config.dart';
import 'features/splash/splash_screen.dart';
import 'state/app_state.dart';

@pragma('vm:entry-point')
Future<void> _firebaseMessagingBackgroundHandler(RemoteMessage message) async {
  await Firebase.initializeApp(options: DefaultFirebaseOptions.currentPlatform);
}

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Firebase.initializeApp(options: DefaultFirebaseOptions.currentPlatform);
  FirebaseMessaging.onBackgroundMessage(_firebaseMessagingBackgroundHandler);
  runApp(const LogisticosApp());
}

class LogisticosApp extends StatefulWidget {
  const LogisticosApp({super.key});

  @override
  State<LogisticosApp> createState() => _LogisticosAppState();
}

class _LogisticosAppState extends State<LogisticosApp> {
  final _controller = AppStateController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AppState(
      controller: _controller,
      child: MaterialApp(
        title: BrandConfig.appTitle,
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light,
        navigatorKey: _controller.navigatorKey,
        home: const SplashScreen(),
      ),
    );
  }
}
