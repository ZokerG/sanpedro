import 'dart:io';

import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_image_compress/flutter_image_compress.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:google_mlkit_face_detection/google_mlkit_face_detection.dart';
import 'package:path_provider/path_provider.dart';

import '../../core/theme/app_colors.dart';

/// Toma la foto del trabajador y valida que haya un solo rostro de frente.
/// Devuelve con `Navigator.pop` la ruta de la foto comprimida (o null si se cancela).
class CapturaRostroScreen extends StatefulWidget {
  final String titulo; // p. ej. "Entrada"
  final String nombre; // trabajador

  const CapturaRostroScreen({super.key, required this.titulo, required this.nombre});

  @override
  State<CapturaRostroScreen> createState() => _CapturaRostroScreenState();
}

class _CapturaRostroScreenState extends State<CapturaRostroScreen> with WidgetsBindingObserver {
  List<CameraDescription> _camaras = [];
  CameraController? _camara;
  CameraLensDirection _lente = CameraLensDirection.back;
  bool _cambiandoCamara = false;
  String? _errorCamara;

  bool _procesando = false;
  String? _fotoValida; // ruta de la foto comprimida, lista para usar
  String? _problema; // por qué hay que repetir la foto

  final _detector = FaceDetector(
    options: FaceDetectorOptions(
      performanceMode: FaceDetectorMode.accurate,
      enableClassification: true, // probabilidad de ojos abiertos
      minFaceSize: 0.1, // proporción del ancho de la foto
    ),
  );

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _iniciarCamara();
  }

  /// iOS y Android le quitan la cámara a la app en segundo plano: se libera y se vuelve a abrir.
  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.inactive || state == AppLifecycleState.paused) {
      _apagarCamara();
    } else if (state == AppLifecycleState.resumed && _camara == null && _fotoValida == null) {
      _iniciarCamara();
    }
  }

  /// Apaga la cámara actual. Hay que hacerlo ANTES de abrir otra: en iOS no pueden estar
  /// dos sesiones de cámara activas a la vez (la segunda se queda esperando y la app se congela).
  Future<void> _apagarCamara() async {
    final anterior = _camara;
    if (anterior == null) return;
    if (mounted) setState(() => _camara = null); // deja de dibujar la vista previa primero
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
      final nueva = CameraController(elegida, ResolutionPreset.high, enableAudio: false);
      await nueva.initialize();
      if (!mounted) {
        await nueva.dispose();
        return;
      }
      setState(() {
        _camara = nueva;
        _errorCamara = null;
      });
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
    try {
      await _iniciarCamara();
    } finally {
      if (mounted) setState(() => _cambiandoCamara = false);
    }
  }

  Future<void> _tomarFoto() async {
    final camara = _camara;
    if (camara == null || !camara.value.isInitialized || _procesando) return;
    setState(() {
      _procesando = true;
      _problema = null;
    });
    try {
      final foto = await camara.takePicture();
      // Primero se normaliza (girada según la cámara y a ~1080 px): la foto original de iOS
      // viene "acostada" con una marca de giro y en 4000 px, y así ML Kit no ve el rostro.
      // Además se valida exactamente la foto que se va a subir.
      final normalizada = await _comprimir(foto.path);
      final problema = await _validarRostro(normalizada);
      if (problema != null) {
        setState(() => _problema = problema);
        return;
      }
      setState(() => _fotoValida = normalizada);
    } catch (e, st) {
      debugPrint('ERROR CAPTURA: $e\n$st');
      setState(() => _problema = 'No se pudo tomar la foto. Intenta de nuevo.');
    } finally {
      if (mounted) setState(() => _procesando = false);
    }
  }

  /// Devuelve el motivo para repetir la foto, o null si está bien.
  Future<String?> _validarRostro(String path) async {
    final rostros = await _detector.processImage(InputImage.fromFilePath(path));
    debugPrint('Detección de rostro: ${rostros.length} rostro(s)'
        '${rostros.isEmpty ? '' : ', tamaño ${rostros.first.boundingBox.width.round()}x${rostros.first.boundingBox.height.round()}'
            ', giro ${rostros.first.headEulerAngleY?.round()}°'}');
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
    _camara?.dispose();
    _detector.close();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.black,
      appBar: AppBar(
        backgroundColor: Colors.black,
        foregroundColor: AppColors.white,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(widget.titulo, style: GoogleFonts.montserrat(fontSize: 16, fontWeight: FontWeight.w700)),
            Text(widget.nombre, style: GoogleFonts.inter(fontSize: 12, color: Colors.white70)),
          ],
        ),
        actions: [
          if (_fotoValida == null && _camaras.length > 1)
            IconButton(
              tooltip: 'Cambiar cámara',
              icon: const Icon(Icons.cameraswitch_outlined),
              onPressed: _procesando || _cambiandoCamara ? null : _cambiarCamara,
            ),
        ],
      ),
      body: SafeArea(child: _fotoValida != null ? _buildConfirmar() : _buildCamara()),
    );
  }

  Widget _buildCamara() {
    if (_errorCamara != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Text(_errorCamara!, textAlign: TextAlign.center, style: GoogleFonts.inter(color: Colors.white)),
        ),
      );
    }
    final camara = _camara;
    if (camara == null || !camara.value.isInitialized) {
      return const Center(child: CircularProgressIndicator(color: AppColors.white));
    }
    return Column(
      children: [
        Expanded(
          child: Stack(
            alignment: Alignment.center,
            children: [
              Center(child: CameraPreview(camara)),
              // Guía para encuadrar el rostro
              IgnorePointer(
                child: Container(
                  width: 230,
                  height: 300,
                  decoration: BoxDecoration(
                    border: Border.all(color: Colors.white70, width: 2),
                    borderRadius: BorderRadius.circular(150),
                  ),
                ),
              ),
              if (_problema != null)
                Positioned(
                  top: 16,
                  left: 16,
                  right: 16,
                  child: Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: AppColors.primary.withOpacity(0.92),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Text(_problema!, textAlign: TextAlign.center,
                        style: GoogleFonts.inter(color: Colors.white, fontSize: 14, fontWeight: FontWeight.w600)),
                  ),
                ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 20),
          child: Column(
            children: [
              Text('Rostro de frente, con buena luz y sin gorra ni gafas oscuras',
                  textAlign: TextAlign.center, style: GoogleFonts.inter(color: Colors.white70, fontSize: 12)),
              const SizedBox(height: 14),
              GestureDetector(
                onTap: _tomarFoto,
                child: Container(
                  width: 74,
                  height: 74,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    border: Border.all(color: Colors.white, width: 4),
                  ),
                  child: Center(
                    child: _procesando
                        ? const SizedBox(width: 28, height: 28, child: CircularProgressIndicator(color: Colors.white, strokeWidth: 3))
                        : Container(width: 56, height: 56, decoration: const BoxDecoration(color: Colors.white, shape: BoxShape.circle)),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildConfirmar() {
    return Column(
      children: [
        Expanded(child: Center(child: Image.file(File(_fotoValida!), fit: BoxFit.contain))),
        Padding(
          padding: const EdgeInsets.all(20),
          child: Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: () {
                    setState(() => _fotoValida = null);
                    if (_camara == null) _iniciarCamara();
                  },
                  icon: const Icon(Icons.refresh),
                  label: const Text('Repetir'),
                  style: OutlinedButton.styleFrom(
                    foregroundColor: Colors.white,
                    side: const BorderSide(color: Colors.white54),
                    minimumSize: const Size.fromHeight(52),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: ElevatedButton.icon(
                  onPressed: () => Navigator.of(context).pop(_fotoValida),
                  icon: const Icon(Icons.check),
                  label: Text('Registrar ${widget.titulo.toLowerCase()}'),
                  style: ElevatedButton.styleFrom(
                    backgroundColor: AppColors.green,
                    foregroundColor: Colors.white,
                    minimumSize: const Size.fromHeight(52),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
