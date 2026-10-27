import 'package:flutter/material.dart';
import 'dart:math' as math;
import '../../state/app_state.dart';
import '../auth/screens/login_screen.dart';
import '../shell/main_shell.dart';

class SplashScreen extends StatefulWidget {
  const SplashScreen({super.key});

  @override
  State<SplashScreen> createState() => _SplashScreenState();
}

class _SplashScreenState extends State<SplashScreen>
    with TickerProviderStateMixin {
  late final AnimationController _orbitCtrl;
  late final AnimationController _fadeCtrl;
  late final Animation<double> _fadeAnim;
  late final Animation<double> _contentFadeAnim;
  late final Animation<double> _logoScaleAnim;

  @override
  void initState() {
    super.initState();

    _orbitCtrl = AnimationController(
      vsync: this,
      duration: const Duration(seconds: 4),
    )..repeat();

    _fadeCtrl = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 1000),
    )..forward();

    _fadeAnim = CurvedAnimation(parent: _fadeCtrl, curve: Curves.easeIn);
    _contentFadeAnim = CurvedAnimation(
      parent: _fadeCtrl,
      curve: const Interval(0.4, 1.0, curve: Curves.easeIn),
    );
    _logoScaleAnim = Tween<double>(begin: 0.75, end: 1.0).animate(
      CurvedAnimation(
        parent: _fadeCtrl,
        curve: const Interval(0.4, 1.0, curve: Curves.easeOut),
      ),
    );

    WidgetsBinding.instance.addPostFrameCallback((_) => _init());
  }

  Future<void> _init() async {
    try {
      final state = AppState.of(context);
      final results = await Future.wait<dynamic>([
        Future.delayed(const Duration(seconds: 3)),
        state.authService.restoreSession(),
      ]);

      if (!mounted) return;
      final logistico = results[1];

      if (logistico != null) {
        state.setLogistico(logistico);
        state.notificationService.init();
        _goTo(const MainShell());
        return;
      }
    } catch (_) {}

    if (!mounted) return;
    _goTo(const LoginScreen());
  }

  void _goTo(Widget screen) {
    Navigator.of(context).pushReplacement(
      PageRouteBuilder(
        pageBuilder: (_, __, ___) => screen,
        transitionsBuilder: (_, animation, __, child) =>
            FadeTransition(opacity: animation, child: child),
        transitionDuration: const Duration(milliseconds: 400),
      ),
    );
  }

  @override
  void dispose() {
    _orbitCtrl.dispose();
    _fadeCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.white,
      body: FadeTransition(
        opacity: _fadeAnim,
        child: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SizedBox(
                width: 220,
                height: 220,
                child: AnimatedBuilder(
                  animation: _orbitCtrl,
                  builder: (_, __) => CustomPaint(
                    painter: _OrbitalPainter(_orbitCtrl.value),
                  ),
                ),
              ),
              const SizedBox(height: 28),
              ScaleTransition(
                scale: _logoScaleAnim,
                child: FadeTransition(
                  opacity: _contentFadeAnim,
                  child: Image.asset(
                    'assets/images/logo.png',
                    width: 180,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _OrbitalPainter extends CustomPainter {
  final double progress;
  _OrbitalPainter(this.progress);

  static const Color _c1 = Color(0xFF1565C0);
  static const Color _c2 = Color(0xFF1E88E5);
  static const Color _c3 = Color(0xFF0D47A1);

  @override
  void paint(Canvas canvas, Size size) {
    final cx = size.width / 2;
    final cy = size.height / 2;
    final center = Offset(cx, cy);

    final double rx = size.width * 0.44;
    final double ry = size.height * 0.14;

    final orbits = [
      _OD(tilt: 0.0, color: _c1, speed: 1.0),
      _OD(tilt: math.pi / 3, color: _c2, speed: 0.7),
      _OD(tilt: -math.pi / 3, color: _c3, speed: 1.3),
    ];

    final ringPaint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.6;

    final dotPaint = Paint()..style = PaintingStyle.fill;

    for (final o in orbits) {
      canvas.save();
      canvas.translate(cx, cy);
      canvas.rotate(o.tilt);

      ringPaint.color = Color.fromARGB(
        (0.3 * 255).round(),
        _r(o.color), _g(o.color), _b(o.color),
      );
      canvas.drawOval(
        Rect.fromCenter(center: Offset.zero, width: rx * 2, height: ry * 2),
        ringPaint,
      );

      final angle = 2 * math.pi * (progress * o.speed);
      final dotX = rx * math.cos(angle);
      final dotY = ry * math.sin(angle);

      // glow
      dotPaint.color = Color.fromARGB(
        (0.22 * 255).round(),
        _r(o.color), _g(o.color), _b(o.color),
      );
      canvas.drawCircle(Offset(dotX, dotY), 10, dotPaint);

      // dot
      dotPaint.color = o.color;
      canvas.drawCircle(Offset(dotX, dotY), 5.5, dotPaint);

      canvas.restore();
    }

    // Center glow
    dotPaint.color = const Color(0x331565C0);
    canvas.drawCircle(center, 16, dotPaint);

    // Center dot
    dotPaint.color = _c1;
    canvas.drawCircle(center, 8, dotPaint);

    // Highlight
    dotPaint.color = const Color(0x99FFFFFF);
    canvas.drawCircle(center - const Offset(2.5, 2.5), 3, dotPaint);
  }

  int _r(Color c) => (c.value >> 16) & 0xFF;
  int _g(Color c) => (c.value >> 8) & 0xFF;
  int _b(Color c) => c.value & 0xFF;

  @override
  bool shouldRepaint(_OrbitalPainter old) => old.progress != progress;
}

class _OD {
  final double tilt;
  final Color color;
  final double speed;
  const _OD({required this.tilt, required this.color, required this.speed});
}
