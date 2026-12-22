import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_animate/flutter_animate.dart';
import 'package:flutter_image_compress/flutter_image_compress.dart';
import 'package:google_mlkit_face_detection/google_mlkit_face_detection.dart';
import 'package:path_provider/path_provider.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/app_text_styles.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/movimiento.dart';
import 'evaluador_rostro.dart';

/// Cámara con captura automática: analiza la vista previa y toma la foto sola cuando hay
/// un único rostro cerca, centrado y de frente. Devuelve con `Navigator.pop` la ruta de la
/// foto comprimida (o null si se cancela). El botón del obturador queda como respaldo.
class CapturaRostroScreen extends StatefulWidget {
  final String titulo; // p. ej. "Entrada"
  final String nombre; // trabajador

  /// Si resuelve con un mensaje, la marcación no puede seguir (p. ej. sin ubicación):
  /// se muestra sobre la cámara, no se captura y se ofrece "Volver".
  final Future<String?>? rechazoUbicacion;

  const CapturaRostroScreen({super.key, required this.titulo, required this.nombre, this.rechazoUbicacion});

  @override
  State<CapturaRostroScreen> createState() => _CapturaRostroScreenState();
}

class _CapturaRostroScreenState extends State<CapturaRostroScreen> with WidgetsBindingObserver {
  List<CameraDescription> _camaras = [];
  CameraController? _camara;
  CameraLensDirection _lente = CameraLensDirection.back;
  bool _cambiandoCamara = false;
  String? _errorCamara;

  final _evaluador = EvaluadorRostro();
  final _reloj = Stopwatch()..start();
  EstadoEncuadre _estado = EstadoEncuadre.sinRostro;
  int _cuadro = 0;
  bool _analizando = false;

  bool _capturando = false;
  bool _listo = false; // foto válida: se muestra la confirmación y se cierra
  String? _problema; // por qué no sirvió la foto
  String? _rechazo; // la marcación no puede seguir

  /// Detector rápido para la vista previa; el preciso valida la foto final.
  final _detectorVivo = FaceDetector(
    options: FaceDetectorOptions(performanceMode: FaceDetectorMode.fast, minFaceSize: 0.15),
  );
  final _detector = FaceDetector(
    options: FaceDetectorOptions(
      performanceMode: FaceDetectorMode.accurate,
      enableClassification: true, // probabilidad de ojos abiertos
      minFaceSize: 0.1,
    ),
  );

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    widget.rechazoUbicacion?.then((m) {
      if (m == null || !mounted || _listo) return;
      setState(() => _rechazo = m);
      _detenerAnalisis();
    });
    _iniciarCamara();
  }

  /// iOS y Android le quitan la cámara a la app en segundo plano: se libera y se vuelve a abrir.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.inactive || state == AppLifecycleState.paused) {
      _apagarCamara();
    } else if (state == AppLifecycleState.resumed && _camara == null && !_listo) {
      _iniciarCamara();
    }
  }

  /// Apaga la cámara actual. Hay que hacerlo ANTES de abrir otra: en iOS no pueden estar
  /// dos sesiones de cámara activas a la vez (la segunda se queda esperando y la app se congela).
  Future<void> _apagarCamara() async {
    final anterior = _camara;
    if (anterior == null) return;
    if (mounted) setState(() => _camara = null);
    if (anterior.value.isStreamingImages) {
      try {
        await anterior.stopImageStream();
      } catch (_) {}
    }
    await anterior.dispose();
  }

  Future<void> _iniciarCamara() async {
    try {
      _camaras = _camaras.isEmpty ? await availableCameras() : _camaras;
      if (_camaras.isEmpty) {
        if (mounted) setState(() => _errorCamara = 'Este celular no tiene cámara disponible.');
        return;
      }
      final elegida = _camaras.firstWhere((c) => c.lensDirection == _lente, orElse: () => _camaras.first);
      await _apagarCamara();
      final nueva = CameraController(
        elegida,
        ResolutionPreset.high,
        enableAudio: false,
        imageFormatGroup: Platform.isAndroid ? ImageFormatGroup.nv21 : ImageFormatGroup.bgra8888,
      );
      await nueva.initialize();
      if (!mounted) {
        await nueva.dispose();
        return;
      }
      setState(() {
        _camara = nueva;
        _errorCamara = null;
      });
      _iniciarAnalisis();
    } on CameraException catch (e) {
      if (!mounted) return;
      setState(() => _errorCamara = e.code == 'CameraAccessDenied'
          ? 'Sin permiso para usar la cámara. Actívalo en los ajustes del celular.'
          : 'No se pudo abrir la cámara (${e.description ?? e.code}).');
    }
  }

  Future<void> _cambiarCamara() async {
    if (_cambiandoCamara) return;
    setState(() {
      _cambiandoCamara = true;
      _lente = _lente == CameraLensDirection.back ? CameraLensDirection.front : CameraLensDirection.back;
    });
    _evaluador.reiniciar();
    try {
      await _iniciarCamara();
    } finally {
      if (mounted) setState(() => _cambiandoCamara = false);
    }
  }

  // ── Análisis en vivo ──

  void _iniciarAnalisis() {
    final camara = _camara;
    if (camara == null || camara.value.isStreamingImages || _rechazo != null || _listo) return;
    _evaluador.reiniciar();
    camara.startImageStream(_alCuadro).catchError((Object e) {
      // Sin análisis en vivo queda el obturador manual
      debugPrint('Captura automática no disponible (${e.runtimeType})');
    });
  }

  Future<void> _detenerAnalisis() async {
    final camara = _camara;
    if (camara != null && camara.value.isStreamingImages) {
      try {
        await camara.stopImageStream();
      } catch (_) {}
    }
  }

  Future<void> _alCuadro(CameraImage imagen) async {
    if (_analizando || _capturando || _rechazo != null || (_cuadro++ % 3) != 0) return;
    final camara = _camara;
    if (camara == null) return;
    final entrada = _aInputImage(imagen, camara);
    if (entrada == null) return;
    _analizando = true;
    try {
      final rostros = await _detectorVivo.processImage(entrada);
      if (!mounted || _capturando) return;
      final girado = entrada.metadata!.rotation == InputImageRotation.rotation90deg ||
          entrada.metadata!.rotation == InputImageRotation.rotation270deg;
      final cuadro = girado
          ? Size(imagen.height.toDouble(), imagen.width.toDouble())
          : Size(imagen.width.toDouble(), imagen.height.toDouble());
      final estado = _evaluador.evaluar(
        [for (final f in rostros) RostroDetectado(caja: f.boundingBox, yaw: f.headEulerAngleY, roll: f.headEulerAngleZ)],
        cuadro,
        _reloj.elapsed,
      );
      setState(() => _estado = estado);
      if (estado == EstadoEncuadre.listo) unawaited(_capturar());
    } catch (_) {
      // Un cuadro que no se pudo analizar se ignora
    } finally {
      _analizando = false;
    }
  }

  static const _giros = {
    DeviceOrientation.portraitUp: 0,
    DeviceOrientation.landscapeLeft: 90,
    DeviceOrientation.portraitDown: 180,
    DeviceOrientation.landscapeRight: 270,
  };

  /// Convierte el cuadro de la cámara al formato de ML Kit (guía de google_mlkit_commons).
  InputImage? _aInputImage(CameraImage imagen, CameraController camara) {
    final sensor = camara.description.sensorOrientation;
    InputImageRotation? rotacion;
    if (Platform.isIOS) {
      rotacion = InputImageRotationValue.fromRawValue(sensor);
    } else {
      var giro = _giros[camara.value.deviceOrientation];
      if (giro == null) return null;
      giro = camara.description.lensDirection == CameraLensDirection.front
          ? (sensor + giro) % 360
          : (sensor - giro + 360) % 360;
      rotacion = InputImageRotationValue.fromRawValue(giro);
    }
    if (rotacion == null) return null;
    final formato = InputImageFormatValue.fromRawValue(imagen.format.raw);
    if (formato == null ||
        (Platform.isAndroid && formato != InputImageFormat.nv21) ||
        (Platform.isIOS && formato != InputImageFormat.bgra8888) ||
        imagen.planes.length != 1) {
      return null;
    }
    final plano = imagen.planes.first;
    return InputImage.fromBytes(
      bytes: plano.bytes,
      metadata: InputImageMetadata(
        size: Size(imagen.width.toDouble(), imagen.height.toDouble()),
        rotation: rotacion,
        format: formato,
        bytesPerRow: plano.bytesPerRow,
      ),
    );
  }

  // ── Captura ──

  Future<void> _capturar() async {
    final camara = _camara;
    if (camara == null || !camara.value.isInitialized || _capturando || _rechazo != null || _listo) return;
    setState(() {
      _capturando = true;
      _problema = null;
    });
    try {
      await _detenerAnalisis();
      unawaited(HapticFeedback.mediumImpact());
      final foto = await camara.takePicture();
      // Primero se normaliza (girada según la cámara y a ~1080 px): la foto original de iOS
      // viene "acostada" con una marca de giro y en 4000 px, y así ML Kit no ve el rostro.
      // Además se valida exactamente la foto que se va a subir.
      final normalizada = await _comprimir(foto.path);
      final problema = await _validarRostro(normalizada);
      if (!mounted) return;
      if (problema != null) {
        setState(() => _problema = problema);
        _iniciarAnalisis();
        return;
      }
      if (_rechazo != null) return;
      setState(() => _listo = true);
      await Future<void>.delayed(animacionesActivas(context) ? AppTokens.confirmacion : AppTokens.media);
      if (mounted) Navigator.of(context).pop(normalizada);
    } catch (e) {
      debugPrint('Captura: no se pudo tomar la foto (${e.runtimeType})');
      if (!mounted) return;
      setState(() => _problema = 'No se pudo tomar la foto. Intenta de nuevo.');
      _iniciarAnalisis();
    } finally {
      if (mounted) setState(() => _capturando = false);
    }
  }

  /// Devuelve el motivo para repetir la foto, o null si está bien.
  Future<String?> _validarRostro(String path) async {
    final rostros = await _detector.processImage(InputImage.fromFilePath(path));
    if (rostros.isEmpty) return 'No se detectó ningún rostro. Acércate y que la cara se vea completa.';
    if (rostros.length > 1) return 'Hay más de una persona en la foto. Debe salir solo el trabajador.';
    final r = rostros.first;
    final giroLateral = (r.headEulerAngleY ?? 0).abs();
    final inclinacion = (r.headEulerAngleZ ?? 0).abs();
    if (giroLateral > 20 || inclinacion > 20) return 'El rostro debe estar de frente a la cámara.';
    final ojos = [r.leftEyeOpenProbability, r.rightEyeOpenProbability].whereType<double>();
    if (ojos.isNotEmpty && ojos.every((p) => p < 0.3)) return 'Los ojos deben estar abiertos.';
    return null;
  }

  /// Deja la foto en ~1080 px y calidad 80 (unos 200-400 KB).
  Future<String> _comprimir(String path) async {
    final dir = await getTemporaryDirectory();
    final destino = '${dir.path}/captura_${DateTime.now().millisecondsSinceEpoch}.jpg';
    final resultado = await FlutterImageCompress.compressAndGetFile(
      path,
      destino,
      minWidth: 1080,
      minHeight: 1080,
      quality: 80,
      format: CompressFormat.jpeg,
      autoCorrectionAngle: true, // aplica el giro de la cámara a los píxeles
      keepExif: false,
    );
    return resultado?.path ?? path;
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    final camara = _camara;
    _camara = null;
    if (camara != null) {
      if (camara.value.isStreamingImages) camara.stopImageStream().catchError((_) {});
      camara.dispose();
    }
    _detectorVivo.close();
    _detector.close();
    super.dispose();
  }

  // ── Vista ──

  @override
  Widget build(BuildContext context) {
    final acento = Theme.of(context).colorScheme.primary;
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.light,
      child: Scaffold(
        backgroundColor: Colors.black,
        body: Stack(
          fit: StackFit.expand,
          children: [
            _vistaPrevia(),
            if (_errorCamara == null)
              IgnorePointer(
                child: TweenAnimationBuilder<double>(
                  tween: Tween(end: _listo ? 1 : _evaluador.progreso),
                  duration: AppTokens.rapida,
                  builder: (_, p, _) => CustomPaint(
                    painter: _MascaraOvalo(
                      progreso: p,
                      color: _listo ? AppColors.dentro : acento,
                      guia: _estado == EstadoEncuadre.estable || _listo ? Colors.white : Colors.white54,
                    ),
                  ),
                ),
              ),
            SafeArea(child: _encabezado()),
            if (!_listo && _rechazo == null) Align(alignment: Alignment.bottomCenter, child: SafeArea(child: _pie())),
            if (_rechazo != null) _avisoRechazo(),
            if (_listo) _confirmacion(),
          ],
        ),
      ),
    );
  }

  Widget _vistaPrevia() {
    if (_errorCamara != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Icon(Icons.no_photography_outlined, color: Colors.white70, size: 40),
            const SizedBox(height: AppTokens.s16),
            Text(_errorCamara!, textAlign: TextAlign.center, style: AppTextStyles.cuerpo.copyWith(color: Colors.white)),
          ]),
        ),
      );
    }
    final camara = _camara;
    if (camara == null || !camara.value.isInitialized) {
      return const Center(child: CircularProgressIndicator(color: Colors.white));
    }
    // Llena la pantalla recortando los bordes (sin franjas negras)
    final tam = camara.value.previewSize;
    return ClipRect(
      child: FittedBox(
        fit: BoxFit.cover,
        child: SizedBox(
          width: tam?.height ?? 1080,
          height: tam?.width ?? 1920,
          child: CameraPreview(camara),
        ),
      ),
    );
  }

  Widget _encabezado() => Padding(
        padding: const EdgeInsets.fromLTRB(AppTokens.s8, AppTokens.s8, AppTokens.s8, 0),
        child: Row(
          children: [
            IconButton(
              tooltip: 'Cancelar',
              icon: const Icon(Icons.close_rounded, color: Colors.white),
              onPressed: () => Navigator.of(context).maybePop(),
            ),
            const SizedBox(width: AppTokens.s4),
            Expanded(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
                Text(widget.titulo, style: AppTextStyles.subtitulo.copyWith(color: Colors.white)),
                Text(widget.nombre,
                    style: AppTextStyles.etiqueta.copyWith(color: Colors.white70), overflow: TextOverflow.ellipsis),
              ]),
            ),
            if (_camaras.length > 1 && !_listo)
              IconButton(
                tooltip: 'Cambiar cámara',
                icon: const Icon(Icons.cameraswitch_outlined, color: Colors.white),
                onPressed: _capturando || _cambiandoCamara ? null : _cambiarCamara,
              ),
          ],
        ),
      );

  Widget _pie() {
    final texto = _problema ?? (_capturando ? 'Verificando…' : mensaje(_estado));
    return Padding(
      padding: const EdgeInsets.fromLTRB(AppTokens.s24, 0, AppTokens.s24, AppTokens.s24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          AnimatedSwitcher(
            duration: AppTokens.rapida,
            child: Container(
              key: ValueKey(texto),
              padding: const EdgeInsets.symmetric(horizontal: AppTokens.s16, vertical: 10),
              decoration: BoxDecoration(
                color: _problema != null ? AppColors.error.withValues(alpha: 0.92) : Colors.black.withValues(alpha: 0.55),
                borderRadius: BorderRadius.circular(AppTokens.r20),
              ),
              child: Text(texto,
                  textAlign: TextAlign.center,
                  style: AppTextStyles.cuerpo.copyWith(color: Colors.white, fontWeight: FontWeight.w600)),
            ),
          ),
          const SizedBox(height: AppTokens.s20),
          Semantics(
            button: true,
            label: 'Tomar foto',
            child: GestureDetector(
              onTap: _capturando ? null : _capturar,
              child: Container(
                width: 68,
                height: 68,
                decoration: BoxDecoration(shape: BoxShape.circle, border: Border.all(color: Colors.white, width: 3)),
                child: Center(
                  child: _capturando
                      ? const SizedBox(
                          width: 26, height: 26, child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2.5))
                      : Container(
                          width: 52,
                          height: 52,
                          decoration: const BoxDecoration(color: Colors.white, shape: BoxShape.circle),
                        ),
                ),
              ),
            ),
          ),
          const SizedBox(height: AppTokens.s8),
          Text('Se toma sola al encuadrar el rostro',
              style: AppTextStyles.etiqueta.copyWith(color: Colors.white70)),
        ],
      ),
    );
  }

  Widget _avisoRechazo() => Container(
        color: Colors.black.withValues(alpha: 0.7),
        padding: const EdgeInsets.all(AppTokens.s32),
        alignment: Alignment.center,
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          const Icon(Icons.location_off_outlined, color: Colors.white, size: 40),
          const SizedBox(height: AppTokens.s16),
          Text(_rechazo!, textAlign: TextAlign.center, style: AppTextStyles.subtitulo.copyWith(color: Colors.white)),
          const SizedBox(height: AppTokens.s24),
          SizedBox(
            width: 200,
            child: ElevatedButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Volver')),
          ),
        ]),
      );

  Widget _confirmacion() {
    Widget check = Container(
      width: 88,
      height: 88,
      decoration: const BoxDecoration(color: AppColors.dentro, shape: BoxShape.circle),
      child: const Icon(Icons.check_rounded, color: Colors.white, size: 52),
    );
    if (animacionesActivas(context)) {
      check = check.animate().scaleXY(begin: 0.6, end: 1, duration: AppTokens.lenta, curve: Curves.easeOutBack).fadeIn();
    }
    return Container(
      color: Colors.black.withValues(alpha: 0.45),
      alignment: Alignment.center,
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        check,
        const SizedBox(height: AppTokens.s16),
        Text(widget.nombre, style: AppTextStyles.titulo.copyWith(color: Colors.white), textAlign: TextAlign.center),
      ]),
    );
  }
}

/// Oscurece todo menos un óvalo para el rostro; su borde se llena con el progreso.
class _MascaraOvalo extends CustomPainter {
  final double progreso;
  final Color color;
  final Color guia;

  _MascaraOvalo({required this.progreso, required this.color, required this.guia});

  static Rect ovalo(Size s) {
    final ancho = math.min(s.width * 0.72, 320.0);
    return Rect.fromCenter(center: Offset(s.width / 2, s.height / 2), width: ancho, height: ancho * 1.3);
  }

  @override
  void paint(Canvas canvas, Size size) {
    final o = ovalo(size);
    final mascara = Path()
      ..fillType = PathFillType.evenOdd
      ..addRect(Offset.zero & size)
      ..addOval(o);
    canvas.drawPath(mascara, Paint()..color = Colors.black.withValues(alpha: 0.55));
    final borde = Path()..addOval(o);
    canvas.drawPath(
        borde,
        Paint()
          ..style = PaintingStyle.stroke
          ..strokeWidth = 2
          ..color = guia);
    if (progreso > 0) {
      final metrica = borde.computeMetrics().first;
      canvas.drawPath(
          metrica.extractPath(0, metrica.length * progreso),
          Paint()
            ..style = PaintingStyle.stroke
            ..strokeWidth = 5
            ..strokeCap = StrokeCap.round
            ..color = color);
    }
  }

  @override
  bool shouldRepaint(_MascaraOvalo o) => o.progreso != progreso || o.color != color || o.guia != guia;
}
