import 'dart:io';

import 'package:flutter/material.dart';
import 'package:signature/signature.dart';
import 'package:wolt_modal_sheet/wolt_modal_sheet.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/app_text_styles.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/boton_principal.dart';
import '../../core/widgets/campo_texto.dart';
import '../../core/widgets/hoja.dart';
import '../../core/widgets/ruta_app.dart';
import '../../models/planta_hoy.dart';
import '../../services/api_client.dart';
import '../../services/biometria_service.dart';
import '../../state/app_state.dart';
import '../captura/captura_rostro_screen.dart';

const _fotosRequeridas = 3;

/// Registro facial de un trabajador en una hoja de tres páginas: autorización (Ley 1581),
/// firma y fotos de referencia. Devuelve `true` si se registró algo (autorización o negativa).
Future<bool?> mostrarRegistroFacial(
  BuildContext context, {
  required int plantaId,
  required TrabajadorPlanta trabajador,
}) {
  final r = _Registro(AppState.of(context).biometriaService, plantaId, trabajador)..cargarTexto();
  return mostrarHojaPaginas<bool>(
    context,
    cerrable: false, // un toque afuera no debe borrar la firma ni las fotos
    paginas: (ctx, pagina) => [
      _paginaAutorizacion(ctx, r, pagina),
      _paginaFirma(ctx, r, pagina),
      _paginaFotos(ctx, r, pagina),
    ],
  ).whenComplete(r.dispose);
}

/// Estado compartido entre las tres páginas.
class _Registro extends ChangeNotifier {
  final BiometriaService servicio;
  final int plantaId;
  final TrabajadorPlanta trabajador;

  _Registro(this.servicio, this.plantaId, this.trabajador);

  String? texto;
  String? errorTexto;
  String? error; // del envío, se muestra en la hoja
  bool enviando = false;
  final firma = SignatureController(penStrokeWidth: 3, penColor: Colors.black, exportBackgroundColor: Colors.white);
  final fotos = List<String?>.filled(_fotosRequeridas, null);

  int get tomadas => fotos.whereType<String>().length;

  Future<void> cargarTexto() async {
    errorTexto = null;
    notifyListeners();
    try {
      final (_, t) = await servicio.textoAutorizacion(plantaId, trabajador.personalId);
      texto = t;
    } catch (_) {
      errorTexto = 'No se pudo cargar la autorización. Revisa tu conexión.';
    }
    _avisar();
  }

  void ponerFoto(int i, String ruta) {
    fotos[i] = ruta;
    _avisar();
  }

  /// true si se guardó.
  Future<bool> enviar(Future<void> Function() tarea) async {
    enviando = true;
    error = null;
    _avisar();
    try {
      await tarea();
      return true;
    } on ApiException catch (e) {
      error = e.message;
    } catch (_) {
      error = 'No se pudo enviar. Revisa tu conexión e intenta de nuevo; los datos siguen aquí.';
    } finally {
      enviando = false;
      _avisar();
    }
    return false;
  }

  bool _cerrado = false;
  void _avisar() {
    if (!_cerrado) notifyListeners();
  }

  @override
  void dispose() {
    _cerrado = true;
    firma.dispose();
    super.dispose();
  }
}

Widget _pasos(int actual) => Padding(
      padding: const EdgeInsets.only(bottom: AppTokens.s16),
      child: Row(
        children: [
          for (var i = 0; i < 3; i++) ...[
            if (i > 0) const SizedBox(width: 6),
            Expanded(
              child: Builder(
                builder: (c) => AnimatedContainer(
                  duration: AppTokens.media,
                  height: 4,
                  decoration: BoxDecoration(
                    color: i <= actual ? Theme.of(c).colorScheme.primary : AppColors.borde,
                    borderRadius: BorderRadius.circular(2),
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );

Widget _atras(ValueNotifier<int> pagina, int a) => IconButton(
      tooltip: 'Atrás',
      icon: const Icon(Icons.arrow_back_rounded, color: AppColors.marino),
      onPressed: () => pagina.value = a,
    );

Widget _errorEnvio(_Registro r) => ListenableBuilder(
      listenable: r,
      builder: (_, _) => r.error == null
          ? const SizedBox.shrink()
          : Container(
              width: double.infinity,
              margin: const EdgeInsets.only(top: AppTokens.s12),
              padding: const EdgeInsets.all(AppTokens.s12),
              decoration: BoxDecoration(color: AppColors.errorFondo, borderRadius: BorderRadius.circular(AppTokens.r8)),
              child: Text(r.error!, style: AppTextStyles.etiqueta.copyWith(color: AppColors.error)),
            ),
    );

// ── Página 1: autorización ──

WoltModalSheetPage _paginaAutorizacion(BuildContext ctx, _Registro r, ValueNotifier<int> pagina) {
  return paginaHoja(
    ctx,
    titulo: 'Registro facial',
    cuerpo: ListenableBuilder(
      listenable: r,
      builder: (context, _) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _pasos(0),
          Text(r.trabajador.nombre, style: AppTextStyles.subtitulo),
          const SizedBox(height: AppTokens.s4),
          Text('Lee la autorización con el trabajador antes de que firme.', style: AppTextStyles.etiqueta),
          const SizedBox(height: AppTokens.s16),
          if (r.errorTexto != null)
            Row(children: [
              Expanded(child: Text(r.errorTexto!, style: AppTextStyles.cuerpo.copyWith(color: AppColors.error))),
              TextButton(onPressed: r.cargarTexto, child: const Text('Reintentar')),
            ])
          else if (r.texto == null)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: AppTokens.s32),
              child: Center(child: CircularProgressIndicator()),
            )
          else
            Container(
              padding: const EdgeInsets.all(AppTokens.s16),
              decoration: BoxDecoration(color: AppColors.fondo, borderRadius: BorderRadius.circular(AppTokens.r12)),
              child: Text(r.texto!, style: AppTextStyles.cuerpo.copyWith(height: 1.55)),
            ),
          _errorEnvio(r),
        ],
      ),
    ),
    acciones: [
      ListenableBuilder(
        listenable: r,
        builder: (c, _) => OutlinedButton(
          onPressed: r.enviando ? null : () => _noAutoriza(c, r),
          child: const Text('No autoriza'),
        ),
      ),
      ListenableBuilder(
        listenable: r,
        builder: (_, _) => ElevatedButton(
          onPressed: r.texto == null || r.enviando ? null : () => pagina.value = 1,
          child: const Text('Autoriza y firma'),
        ),
      ),
    ],
  );
}

Future<void> _noAutoriza(BuildContext context, _Registro r) async {
  final observacion = TextEditingController();
  final ok = await mostrarHoja<bool>(
    context,
    titulo: 'El trabajador no autoriza',
    cuerpo: (_) => Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(
          'Se registrará su decisión. Su asistencia se seguirá tomando con foto, pero sin verificación facial.',
          style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario),
        ),
        const SizedBox(height: AppTokens.s16),
        CampoTexto(etiqueta: 'Observación (opcional)', controller: observacion, maxLineas: 3),
      ],
    ),
    acciones: [
      Builder(builder: (c) => OutlinedButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('Cancelar'))),
      Builder(builder: (c) => ElevatedButton(onPressed: () => Navigator.of(c).pop(true), child: const Text('Registrar'))),
    ],
  );
  final texto = observacion.text.trim();
  observacion.dispose();
  if (ok != true || !context.mounted) return;
  final guardado = await r.enviar(
      () => r.servicio.registrarNoAutoriza(r.plantaId, r.trabajador.personalId, texto.isEmpty ? null : texto));
  if (guardado && context.mounted) Navigator.of(context).pop(true);
}

// ── Página 2: firma ──

SliverWoltModalSheetPage _paginaFirma(BuildContext ctx, _Registro r, ValueNotifier<int> pagina) {
  // Sin desplazamiento ni arrastre: el trazo de la firma no debe mover la hoja
  return NonScrollingWoltModalSheetPage(
    backgroundColor: AppColors.superficie,
    enableDrag: false,
    hasTopBarLayer: true,
    leadingNavBarWidget: _atras(pagina, 0),
    topBarTitle: Text('Firma', style: AppTextStyles.subtitulo),
    child: Padding(
      padding: const EdgeInsets.fromLTRB(AppTokens.s20, AppTokens.s4, AppTokens.s20, AppTokens.s20),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _pasos(1),
          Text('Pídele al trabajador que firme con el dedo dentro del recuadro.', style: AppTextStyles.cuerpo),
          const SizedBox(height: AppTokens.s12),
          Container(
            height: 240,
            decoration: BoxDecoration(
              border: Border.all(color: AppColors.borde),
              borderRadius: BorderRadius.circular(AppTokens.r12),
            ),
            clipBehavior: Clip.antiAlias,
            child: Signature(controller: r.firma, backgroundColor: Colors.white),
          ),
          Align(
            alignment: Alignment.centerRight,
            child: TextButton.icon(
              onPressed: r.firma.clear,
              icon: const Icon(Icons.refresh_rounded, size: 18),
              label: const Text('Borrar firma'),
            ),
          ),
          const SizedBox(height: AppTokens.s8),
          Row(children: [
            Expanded(child: OutlinedButton(onPressed: () => pagina.value = 0, child: const Text('Atrás'))),
            const SizedBox(width: AppTokens.s12),
            Expanded(
              child: ValueListenableBuilder(
                valueListenable: r.firma,
                builder: (_, _, _) => ElevatedButton(
                  onPressed: r.firma.isEmpty ? null : () => pagina.value = 2,
                  child: const Text('Continuar'),
                ),
              ),
            ),
          ]),
        ],
      ),
    ),
  );
}

// ── Página 3: fotos ──

WoltModalSheetPage _paginaFotos(BuildContext ctx, _Registro r, ValueNotifier<int> pagina) {
  Future<void> tomar(BuildContext c, int i) async {
    final ruta = await Navigator.of(c).push<String>(
      rutaApp(CapturaRostroScreen(titulo: 'Foto ${i + 1} de $_fotosRequeridas', nombre: r.trabajador.nombre)),
    );
    if (ruta != null) r.ponerFoto(i, ruta);
  }

  Future<void> guardar(BuildContext c) async {
    final png = await r.firma.toPngBytes();
    if (png == null) return;
    final ok = await r.enviar(() => r.servicio.registrar(
          plantaId: r.plantaId,
          personalId: r.trabajador.personalId,
          firmaPng: png,
          fotos: r.fotos.whereType<String>().toList(),
        ));
    if (ok && c.mounted) Navigator.of(c).pop(true);
  }

  return paginaHoja(
    ctx,
    titulo: 'Fotos del rostro',
    atras: _atras(pagina, 1),
    cerrable: false,
    cuerpo: ListenableBuilder(
      listenable: r,
      builder: (context, _) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _pasos(2),
          Text(
            'Toma $_fotosRequeridas fotos del rostro, de frente y con buena luz. Varía un poco la distancia entre una y otra.',
            style: AppTextStyles.cuerpo,
          ),
          const SizedBox(height: AppTokens.s16),
          Row(
            children: [
              for (var i = 0; i < _fotosRequeridas; i++) ...[
                if (i > 0) const SizedBox(width: AppTokens.s8),
                Expanded(
                  child: AspectRatio(
                    aspectRatio: 0.78,
                    child: Material(
                      color: AppColors.fondo,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(AppTokens.r12),
                        side: BorderSide(color: r.fotos[i] != null ? AppColors.dentro : AppColors.borde),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        onTap: r.enviando ? null : () => tomar(context, i),
                        child: AnimatedSwitcher(
                          duration: AppTokens.media,
                          child: r.fotos[i] == null
                              ? Column(
                                  key: const ValueKey('vacia'),
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    const Icon(Icons.add_a_photo_outlined, color: AppColors.textoSecundario),
                                    const SizedBox(height: 6),
                                    Text('Foto ${i + 1}', style: AppTextStyles.etiqueta),
                                  ],
                                )
                              : Stack(key: ValueKey(r.fotos[i]), fit: StackFit.expand, children: [
                                  Image.file(File(r.fotos[i]!), fit: BoxFit.cover),
                                  const Align(
                                    alignment: Alignment.topRight,
                                    child: Padding(
                                      padding: EdgeInsets.all(4),
                                      child: Icon(Icons.check_circle_rounded, color: AppColors.dentro),
                                    ),
                                  ),
                                ]),
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
          const SizedBox(height: AppTokens.s8),
          Text('${r.tomadas} de $_fotosRequeridas', style: AppTextStyles.etiqueta),
          _errorEnvio(r),
        ],
      ),
    ),
    acciones: [
      ListenableBuilder(
        listenable: r,
        builder: (_, _) =>
            OutlinedButton(onPressed: r.enviando ? null : () => pagina.value = 1, child: const Text('Atrás')),
      ),
      ListenableBuilder(
        listenable: r,
        builder: (c, _) => BotonPrincipal(
          texto: 'Guardar registro',
          cargando: r.enviando,
          alPresionar: r.tomadas >= _fotosRequeridas ? () => guardar(c) : null,
        ),
      ),
    ],
  );
}
