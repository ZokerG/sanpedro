import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_text_styles.dart';
import '../../../core/theme/tokens.dart';
import '../../../models/planta_hoy.dart';
import '../marcaciones_en_curso.dart';

String _hora(DateTime dt) => DateFormat('h:mm a', 'es_CO').format(dt);

/// Tarjeta de un trabajador: quién es, cómo va hoy y la acción que toca.
/// El resultado de la marcación se ve aquí mismo (sin ventanas).
class TarjetaTrabajador extends StatelessWidget {
  final TrabajadorPlanta t;
  final EstadoEnvio? envio;
  final bool pendienteEnCola;
  final VoidCallback alMarcar;
  final VoidCallback alRegistrar;
  final VoidCallback alOpciones;
  final VoidCallback alNoVino;
  final VoidCallback alQuitarAusencia;
  final VoidCallback alDescartar;

  const TarjetaTrabajador({
    super.key,
    required this.t,
    required this.envio,
    required this.pendienteEnCola,
    required this.alMarcar,
    required this.alRegistrar,
    required this.alOpciones,
    required this.alNoVino,
    required this.alQuitarAusencia,
    required this.alDescartar,
  });

  @override
  Widget build(BuildContext context) {
    final iniciales =
        t.nombre.split(' ').where((w) => w.isNotEmpty).take(2).map((w) => w[0]).join().toUpperCase();
    final detalle = [
      t.areaNombre,
      if (t.turnoNombre != null) '${t.turnoNombre} ${t.horarioTurno ?? ''}'.trim(),
    ].whereType<String>().join(' · ');
    final enviando = envio is Enviando;
    final rechazo = envio is Rechazada ? envio as Rechazada : null;

    return Card(
      margin: const EdgeInsets.only(bottom: AppTokens.s8),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: enviando ? null : alOpciones,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(AppTokens.s12, AppTokens.s12, AppTokens.s12, AppTokens.s12),
          child: Column(
            children: [
              Row(
                children: [
                  CircleAvatar(
                    radius: 20,
                    backgroundColor: AppColors.relleno,
                    child: Text(iniciales,
                        style: AppTextStyles.etiqueta.copyWith(color: AppColors.marino, fontWeight: FontWeight.w700)),
                  ),
                  const SizedBox(width: AppTokens.s12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(t.nombre,
                            style: AppTextStyles.cuerpo.copyWith(fontWeight: FontWeight.w600),
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis),
                        if (detalle.isNotEmpty) Text(detalle, style: AppTextStyles.etiqueta),
                        _LineaEstado(t: t),
                      ],
                    ),
                  ),
                  const SizedBox(width: AppTokens.s8),
                  AnimatedSwitcher(
                    duration: AppTokens.media,
                    transitionBuilder: (hijo, a) => FadeTransition(
                      opacity: a,
                      child: ScaleTransition(scale: Tween(begin: 0.9, end: 1.0).animate(a), child: hijo),
                    ),
                    child: KeyedSubtree(key: ValueKey(_claveAccion()), child: _accion(context)),
                  ),
                ],
              ),
              AnimatedSize(
                duration: AppTokens.media,
                curve: Curves.easeOutCubic,
                alignment: Alignment.topCenter,
                child: rechazo == null ? const SizedBox(width: double.infinity) : _Rechazo(
                  r: rechazo,
                  alReintentar: alMarcar,
                  alDescartar: alDescartar,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  String _claveAccion() => switch (envio) {
        Enviando() => 'enviando',
        Registrada() => 'registrada',
        Pendiente() => 'pendiente',
        _ when pendienteEnCola => 'pendiente',
        _ => 'estado-${t.estado.name}-${t.biometria.name}',
      };

  Widget _accion(BuildContext context) {
    final acento = Theme.of(context).colorScheme.primary;
    switch (envio) {
      case Enviando():
        return Row(mainAxisSize: MainAxisSize.min, children: [
          SizedBox(width: 14, height: 14, child: CircularProgressIndicator(strokeWidth: 2, color: acento)),
          const SizedBox(width: 8),
          Text('Enviando…', style: AppTextStyles.etiqueta),
        ]);
      case Registrada(:final verificacion, :final ubicacion):
        return _Etiqueta(
          icono: verificacion == 'VERIFICADA' ? Icons.verified_rounded : Icons.check_circle_rounded,
          texto: verificacion == 'VERIFICADA' ? 'Verificada' : 'Registrada',
          detalle: ubicacion == 'NO_VERIFICADA' ? 'Ubicación por revisar' : null,
          color: AppColors.dentro,
          fondo: AppColors.dentroFondo,
        );
      case Pendiente():
        return const _Etiqueta(
            icono: Icons.cloud_upload_outlined, texto: 'Pendiente de envío', color: AppColors.pendiente, fondo: AppColors.pendienteFondo);
      default:
    }
    if (pendienteEnCola) {
      return const _Etiqueta(
          icono: Icons.cloud_upload_outlined, texto: 'Pendiente de envío', color: AppColors.pendiente, fondo: AppColors.pendienteFondo);
    }
    final compacto = ButtonStyle(
      minimumSize: const WidgetStatePropertyAll(Size(0, 40)),
      padding: const WidgetStatePropertyAll(EdgeInsets.symmetric(horizontal: 14)),
      shape: WidgetStatePropertyAll(RoundedRectangleBorder(borderRadius: BorderRadius.circular(AppTokens.r8))),
    );
    switch (t.estado) {
      case EstadoHoy.finalizado:
        return const Icon(Icons.check_circle_rounded, color: AppColors.dentro);
      case EstadoHoy.ausente:
        return TextButton(onPressed: alQuitarAusencia, style: compacto, child: const Text('Quitar ausencia'));
      case EstadoHoy.enTurno:
        return OutlinedButton.icon(
          onPressed: alMarcar,
          style: compacto,
          icon: const Icon(Icons.logout_rounded, size: 18),
          label: const Text('Salida'),
        );
      case EstadoHoy.sinMarcar:
        final principal = t.biometria == Biometria.sinRegistro
            ? OutlinedButton.icon(
                onPressed: alRegistrar,
                style: compacto,
                icon: const Icon(Icons.face_retouching_natural, size: 18),
                label: const Text('Registrar rostro'),
              )
            : FilledButton.icon(
                onPressed: alMarcar,
                style: compacto,
                icon: const Icon(Icons.login_rounded, size: 18),
                label: const Text('Entrada'),
              );
        return Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.end, children: [
          principal,
          TextButton(
            onPressed: alNoVino,
            style: compacto.copyWith(
              minimumSize: const WidgetStatePropertyAll(Size(0, 32)),
              foregroundColor: const WidgetStatePropertyAll(AppColors.textoSecundario),
            ),
            child: const Text('No vino'),
          ),
        ]);
    }
  }
}

/// Hora de entrada/salida, ausencia o estado del registro facial.
class _LineaEstado extends StatelessWidget {
  final TrabajadorPlanta t;
  const _LineaEstado({required this.t});

  @override
  Widget build(BuildContext context) {
    final (texto, color) = switch (t.estado) {
      EstadoHoy.enTurno => (
          'Entró ${_hora(t.horaEntrada!)}${t.minutosTarde > 0 ? ' · tarde ${t.minutosTarde} min' : ''}',
          t.minutosTarde > 0 ? AppColors.pendiente : AppColors.dentro
        ),
      EstadoHoy.finalizado => ('Salió ${_hora(t.horaSalida!)}', AppColors.textoSecundario),
      EstadoHoy.ausente => (
          [
            'Ausente · ${t.motivoAusencia?.etiqueta ?? 'sin motivo'}',
            if (t.detalleAusencia != null) t.detalleAusencia!,
          ].join(' · '),
          AppColors.error
        ),
      EstadoHoy.sinMarcar => switch (t.biometria) {
          Biometria.registrado => ('Rostro registrado', AppColors.textoSecundario),
          Biometria.noAutoriza => ('No autorizó registro facial', AppColors.textoSecundario),
          Biometria.sinRegistro => ('Sin registro facial', AppColors.pendiente),
        },
    };
    return Padding(
      padding: const EdgeInsets.only(top: 2),
      child: Text(texto, style: AppTextStyles.etiqueta.copyWith(color: color, fontWeight: FontWeight.w600)),
    );
  }
}

class _Etiqueta extends StatelessWidget {
  final IconData icono;
  final String texto;
  final String? detalle;
  final Color color;
  final Color fondo;

  const _Etiqueta({required this.icono, required this.texto, this.detalle, required this.color, required this.fondo});

  @override
  Widget build(BuildContext context) => Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            decoration: BoxDecoration(color: fondo, borderRadius: BorderRadius.circular(AppTokens.r20)),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              Icon(icono, size: 16, color: color),
              const SizedBox(width: 6),
              Text(texto, style: AppTextStyles.etiqueta.copyWith(color: color, fontWeight: FontWeight.w600)),
            ]),
          ),
          if (detalle != null)
            Padding(
              padding: const EdgeInsets.only(top: 4),
              child: Text(detalle!, style: AppTextStyles.etiqueta.copyWith(fontSize: 11, color: AppColors.pendiente)),
            ),
        ],
      );
}

class _Rechazo extends StatelessWidget {
  final Rechazada r;
  final VoidCallback alReintentar;
  final VoidCallback alDescartar;

  const _Rechazo({required this.r, required this.alReintentar, required this.alDescartar});

  @override
  Widget build(BuildContext context) => Container(
        width: double.infinity,
        margin: const EdgeInsets.only(top: AppTokens.s12),
        padding: const EdgeInsets.fromLTRB(AppTokens.s12, AppTokens.s8, AppTokens.s4, AppTokens.s4),
        decoration: BoxDecoration(color: AppColors.errorFondo, borderRadius: BorderRadius.circular(AppTokens.r8)),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Padding(
                padding: EdgeInsets.only(top: 2),
                child: Icon(Icons.error_outline_rounded, size: 16, color: AppColors.error),
              ),
              const SizedBox(width: 8),
              Expanded(child: Text(r.mensaje, style: AppTextStyles.etiqueta.copyWith(color: AppColors.error))),
            ]),
            Row(mainAxisAlignment: MainAxisAlignment.end, children: [
              TextButton(
                onPressed: alDescartar,
                style: TextButton.styleFrom(foregroundColor: AppColors.textoSecundario, minimumSize: const Size(0, 36)),
                child: const Text('Descartar'),
              ),
              if (r.puedeRepetir)
                TextButton(
                  onPressed: alReintentar,
                  style: TextButton.styleFrom(foregroundColor: AppColors.error, minimumSize: const Size(0, 36)),
                  child: const Text('Reintentar'),
                ),
            ]),
          ],
        ),
      );
}
