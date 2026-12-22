import 'package:flutter/material.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'core/theme/app_colors.dart';
import 'core/theme/app_theme.dart';
import 'features/splash/splash_screen.dart';
import 'state/app_state.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await initializeDateFormatting('es_CO');

  // Que ningún error de pantalla quede silencioso: se registra y se muestra legible
  FlutterError.onError = (details) {
    FlutterError.presentError(details);
    debugPrint('ERROR DE PANTALLA: ${details.exceptionAsString()}\n${details.stack}');
  };
  ErrorWidget.builder = (details) => Material(
        color: AppColors.fondo,
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Center(
            child: Text(
              'Ocurrió un error al mostrar esta pantalla:\n\n${details.exceptionAsString()}',
              style: const TextStyle(color: AppColors.error, fontSize: 14),
            ),
          ),
        ),
      );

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
  void initState() {
    super.initState();
    _controller.cargarMarca();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AppState(
      controller: _controller,
      // Se reconstruye el tema cuando llega la marca del panel
      child: ListenableBuilder(
        listenable: _controller,
        builder: (context, _) => MaterialApp(
          title: _controller.marca.nombreComercial,
          debugShowCheckedModeBanner: false,
          theme: AppTheme.build(_controller.marca.colorPrimario),
          navigatorKey: _controller.navigatorKey,
          home: const SplashScreen(),
        ),
      ),
    );
  }
}
