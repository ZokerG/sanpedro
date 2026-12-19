import 'dart:io';

import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:signature/signature.dart';

import '../../core/theme/app_colors.dart';
import '../../models/planta_hoy.dart';
import '../../services/api_client.dart';
import '../../state/app_state.dart';
import '../captura/captura_rostro_screen.dart';

/// Registro facial de un trabajador: autorización firmada (Ley 1581) y fotos de referencia.
/// Devuelve `true` con `Navigator.pop` si se registró algo (autorización o negativa).
class RegistroFacialScreen extends StatefulWidget {
  final TrabajadorPlanta trabajador;
  const RegistroFacialScreen({super.key, required this.trabajador, required this.plantaId});

  /// Planta en la que está la encargada.
  final int plantaId;

  @override
  State<RegistroFacialScreen> createState() => _RegistroFacialScreenState();
}

enum _Paso { autorizacion, firma, fotos }

class _RegistroFacialScreenState extends State<RegistroFacialScreen> {
  static const _fotosRequeridas = 3;
  static const _fotosMinimas = 3;

  _Paso _paso = _Paso.autorizacion;
  String? _texto;
  String? _errorTexto;
  bool _enviando = false;

  final _firma = SignatureController(
    penStrokeWidth: 3,
    penColor: Colors.black,
    exportBackgroundColor: Colors.white,
  );
  final List<String?> _fotos = List.filled(_fotosRequeridas, null);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _cargarTexto());
  }

  @override
  void dispose() {
    _firma.dispose();
    super.dispose();
  }

  Future<void> _cargarTexto() async {
    try {
      final (_, texto) = await AppState.of(context).biometriaService.textoAutorizacion(widget.plantaId, widget.trabajador.personalId);
      if (mounted) setState(() => _texto = texto);
    } catch (e) {
      if (mounted) setState(() => _errorTexto = 'No se pudo cargar la autorización. Revisa tu conexión.');
    }
  }

  Future<void> _tomarFoto(int i) async {
    final ruta = await Navigator.of(context).push<String>(
      MaterialPageRoute(
        builder: (_) => CapturaRostroScreen(titulo: 'Foto ${i + 1} de $_fotosRequeridas', nombre: widget.trabajador.nombre),
      ),
    );
    if (ruta != null && mounted) setState(() => _fotos[i] = ruta);
  }

  Future<void> _noAutoriza() async {
    final observacion = TextEditingController();
    final confirmar = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('El trabajador no autoriza'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Se registrará su decisión. Su asistencia se seguirá tomando con foto, pero sin verificación facial.'),
            const SizedBox(height: 12),
            TextField(
              controller: observacion,
              maxLength: 500,
              decoration: const InputDecoration(labelText: 'Observación (opcional)'),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.of(ctx).pop(false), child: const Text('Cancelar')),
          TextButton(onPressed: () => Navigator.of(ctx).pop(true), child: const Text('Registrar')),
        ],
      ),
    );
    if (confirmar != true || !mounted) return;
    await _enviar(() => AppState.of(context).biometriaService.registrarNoAutoriza(
          widget.plantaId,
          widget.trabajador.personalId,
          observacion.text.trim().isEmpty ? null : observacion.text.trim(),
        ));
  }

  Future<void> _registrar() async {
    final firma = await _firma.toPngBytes();
    if (firma == null || !mounted) return;
    await _enviar(() => AppState.of(context).biometriaService.registrar(
          plantaId: widget.plantaId,
          personalId: widget.trabajador.personalId,
          firmaPng: firma,
          fotos: _fotos.whereType<String>().toList(),
        ));
  }

  Future<void> _enviar(Future<void> Function() tarea) async {
    setState(() => _enviando = true);
    try {
      await tarea();
      if (mounted) Navigator.of(context).pop(true);
    } on ApiException catch (e) {
      _error(e.message);
    } catch (_) {
      _error('No se pudo enviar. Revisa tu conexión e intenta de nuevo; los datos siguen en pantalla.');
    } finally {
      if (mounted) setState(() => _enviando = false);
    }
  }

  void _error(String mensaje) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(mensaje), backgroundColor: AppColors.primary));
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.backgroundWarm,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        foregroundColor: AppColors.white,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Registro facial', style: GoogleFonts.montserrat(fontSize: 17, fontWeight: FontWeight.w700)),
            Text(widget.trabajador.nombre, style: GoogleFonts.inter(fontSize: 12, color: Colors.white70)),
          ],
        ),
      ),
      body: SafeArea(
        child: Column(
          children: [
            _Pasos(actual: _paso.index),
            Expanded(
              child: switch (_paso) {
                _Paso.autorizacion => _buildAutorizacion(),
                _Paso.firma => _buildFirma(),
                _Paso.fotos => _buildFotos(),
              },
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildAutorizacion() {
    if (_errorTexto != null) {
      return Center(
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(_errorTexto!, style: GoogleFonts.inter(color: AppColors.grayBrown)),
          TextButton(onPressed: () { setState(() => _errorTexto = null); _cargarTexto(); }, child: const Text('Reintentar')),
        ]),
      );
    }
    if (_texto == null) return const Center(child: CircularProgressIndicator(color: AppColors.primary));
    return Column(
      children: [
        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(20),
            child: Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(color: AppColors.white, borderRadius: BorderRadius.circular(14)),
              child: Text(_texto!, style: GoogleFonts.inter(fontSize: 14, height: 1.5, color: AppColors.darkBrown)),
            ),
          ),
        ),
        _Acciones(
          secundaria: ('No autoriza', _enviando ? null : _noAutoriza),
          principal: ('Autoriza y firma', _enviando ? null : () => setState(() => _paso = _Paso.firma)),
          cargando: _enviando,
        ),
      ],
    );
  }

  Widget _buildFirma() {
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 8),
          child: Text('Pídele al trabajador que firme con el dedo dentro del recuadro.',
              style: GoogleFonts.inter(fontSize: 14, color: AppColors.darkBrown)),
        ),
        Expanded(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 20),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(14),
              child: Signature(controller: _firma, backgroundColor: Colors.white),
            ),
          ),
        ),
        TextButton.icon(
          onPressed: () => _firma.clear(),
          icon: const Icon(Icons.refresh),
          label: const Text('Borrar firma'),
        ),
        ValueListenableBuilder(
          valueListenable: _firma,
          builder: (_, __, ___) => _Acciones(
            secundaria: ('Atrás', () => setState(() => _paso = _Paso.autorizacion)),
            principal: ('Continuar', _firma.isEmpty ? null : () => setState(() => _paso = _Paso.fotos)),
          ),
        ),
      ],
    );
  }

  Widget _buildFotos() {
    final tomadas = _fotos.whereType<String>().length;
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 12),
          child: Text(
            'Toma $_fotosRequeridas fotos del rostro, de frente y con buena luz. Varía un poco la distancia entre una y otra.',
            style: GoogleFonts.inter(fontSize: 14, color: AppColors.darkBrown),
          ),
        ),
        Expanded(
          child: GridView.count(
            crossAxisCount: 3,
            padding: const EdgeInsets.symmetric(horizontal: 20),
            crossAxisSpacing: 10,
            childAspectRatio: 0.75,
            children: [
              for (var i = 0; i < _fotosRequeridas; i++)
                GestureDetector(
                  onTap: _enviando ? null : () => _tomarFoto(i),
                  child: Container(
                    decoration: BoxDecoration(
                      color: AppColors.white,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(color: AppColors.beige, width: 2),
                      image: _fotos[i] != null
                          ? DecorationImage(image: FileImage(File(_fotos[i]!)), fit: BoxFit.cover)
                          : null,
                    ),
                    child: _fotos[i] == null
                        ? Column(mainAxisAlignment: MainAxisAlignment.center, children: [
                            const Icon(Icons.add_a_photo_outlined, color: AppColors.grayBrown),
                            const SizedBox(height: 6),
                            Text('Foto ${i + 1}', style: GoogleFonts.inter(fontSize: 12, color: AppColors.grayBrown)),
                          ])
                        : const Align(
                            alignment: Alignment.topRight,
                            child: Padding(
                              padding: EdgeInsets.all(4),
                              child: Icon(Icons.check_circle, color: AppColors.green),
                            ),
                          ),
                  ),
                ),
            ],
          ),
        ),
        _Acciones(
          secundaria: ('Atrás', _enviando ? null : () => setState(() => _paso = _Paso.firma)),
          principal: ('Guardar registro', tomadas >= _fotosMinimas && !_enviando ? _registrar : null),
          cargando: _enviando,
        ),
      ],
    );
  }
}

class _Pasos extends StatelessWidget {
  final int actual;
  const _Pasos({required this.actual});

  @override
  Widget build(BuildContext context) {
    const nombres = ['Autorización', 'Firma', 'Fotos'];
    return Container(
      color: AppColors.white,
      padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 16),
      child: Row(
        children: [
          for (var i = 0; i < nombres.length; i++) ...[
            CircleAvatar(
              radius: 12,
              backgroundColor: i <= actual ? AppColors.primary : AppColors.beige,
              child: i < actual
                  ? const Icon(Icons.check, size: 14, color: Colors.white)
                  : Text('${i + 1}', style: TextStyle(fontSize: 12, color: i == actual ? Colors.white : AppColors.grayBrown)),
            ),
            const SizedBox(width: 6),
            Text(nombres[i], style: GoogleFonts.inter(fontSize: 12, fontWeight: i == actual ? FontWeight.w700 : FontWeight.w400,
                color: i <= actual ? AppColors.darkBrown : AppColors.grayBrown)),
            if (i < nombres.length - 1) const Expanded(child: Divider(indent: 8, endIndent: 8)),
          ],
        ],
      ),
    );
  }
}

class _Acciones extends StatelessWidget {
  final (String, VoidCallback?) secundaria;
  final (String, VoidCallback?) principal;
  final bool cargando;

  const _Acciones({required this.secundaria, required this.principal, this.cargando = false});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(20),
      child: Row(
        children: [
          Expanded(
            child: OutlinedButton(
              onPressed: secundaria.$2,
              style: OutlinedButton.styleFrom(minimumSize: const Size.fromHeight(50)),
              child: Text(secundaria.$1),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: ElevatedButton(
              onPressed: principal.$2,
              style: ElevatedButton.styleFrom(
                backgroundColor: AppColors.primary,
                foregroundColor: Colors.white,
                minimumSize: const Size.fromHeight(50),
              ),
              child: cargando
                  ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2))
                  : Text(principal.$1),
            ),
          ),
        ],
      ),
    );
  }
}
