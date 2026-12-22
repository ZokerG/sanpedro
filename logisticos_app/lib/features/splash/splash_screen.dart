import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/brand_logo.dart';
import '../../core/widgets/movimiento.dart';
import '../../core/widgets/ruta_app.dart';
import '../../models/encargada.dart';
import '../../state/app_state.dart';
import '../auth/screens/login_screen.dart';
import '../plantas/mis_plantas_screen.dart';

/// Arranque: logo de la marca sobre blanco mientras se restaura la sesión. Corto a propósito.
class SplashScreen extends StatefulWidget {
  const SplashScreen({super.key});

  /// Tiempo mínimo en pantalla, para que el logo no parpadee.
  static const minimo = Duration(milliseconds: 900);

  @override
  State<SplashScreen> createState() => _SplashScreenState();
}

class _SplashScreenState extends State<SplashScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _iniciar());
  }

  Future<void> _iniciar() async {
    Encargada? encargada;
    try {
      final state = AppState.of(context);
      final r = await Future.wait<Object?>([
        Future<void>.delayed(SplashScreen.minimo),
        state.authService.restoreSession(),
      ]);
      encargada = r[1] as Encargada?;
      if (!mounted) return;
      if (encargada != null) state.iniciarSesion(encargada);
    } catch (_) {
      encargada = null;
    }
    if (!mounted) return;
    Navigator.of(context).pushReplacement(
      rutaApp(encargada != null ? const MisPlantasScreen() : const LoginScreen()),
    );
  }

  @override
  Widget build(BuildContext context) {
    final acento = Theme.of(context).colorScheme.primary;
    final animar = animacionesActivas(context);
    Widget logo = const BrandLogo(alto: 112, conNombre: false);
    if (animar) {
      logo = logo
          .animate()
          .fadeIn(duration: AppTokens.lenta, curve: Curves.easeOut)
          .scaleXY(begin: 0.94, end: 1, duration: AppTokens.lenta, curve: Curves.easeOutCubic);
    }
    return Scaffold(
      backgroundColor: AppColors.superficie,
      body: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            logo,
            const SizedBox(height: AppTokens.s32),
            SizedBox(
              width: 120,
              child: ClipRRect(
                borderRadius: BorderRadius.circular(2),
                child: LinearProgressIndicator(
                  minHeight: 3,
                  color: acento,
                  backgroundColor: acento.withValues(alpha: 0.12),
                  value: animar ? null : 0.5,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
