import 'package:flutter/material.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_text_styles.dart';
import '../../../core/theme/tokens.dart';
import '../../../core/widgets/movimiento.dart';
import '../../../models/planta_hoy.dart';

/// Resumen del día; cada contador filtra la lista al tocarlo.
class Contadores extends StatelessWidget {
  final PlantaHoy planta;
  final EstadoHoy? filtro;
  final ValueChanged<EstadoHoy> alTocar;

  const Contadores({super.key, required this.planta, required this.filtro, required this.alTocar});

  @override
  Widget build(BuildContext context) {
    final items = [
      ('Dentro', planta.enTurno, AppColors.dentro, EstadoHoy.enTurno),
      ('Faltan', planta.sinMarcar, AppColors.marino, EstadoHoy.sinMarcar),
      ('Ausentes', planta.ausentes, AppColors.error, EstadoHoy.ausente),
      ('Salieron', planta.finalizados, AppColors.textoSecundario, EstadoHoy.finalizado),
    ];
    return Row(
      children: [
        for (var i = 0; i < items.length; i++) ...[
          if (i > 0) const SizedBox(width: AppTokens.s8),
          Expanded(
            child: _Contador(
              titulo: items[i].$1,
              valor: items[i].$2,
              color: items[i].$3,
              activo: filtro == items[i].$4,
              alTocar: () => alTocar(items[i].$4),
            ),
          ),
        ],
      ],
    );
  }
}

class _Contador extends StatelessWidget {
  final String titulo;
  final int valor;
  final Color color;
  final bool activo;
  final VoidCallback alTocar;

  const _Contador({
    required this.titulo,
    required this.valor,
    required this.color,
    required this.activo,
    required this.alTocar,
  });

  @override
  Widget build(BuildContext context) {
    return Semantics(
      button: true,
      selected: activo,
      label: '$titulo: $valor',
      excludeSemantics: true,
      child: Material(
        color: activo ? color.withValues(alpha: 0.08) : AppColors.superficie,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppTokens.r12),
          side: BorderSide(color: activo ? color : AppColors.borde, width: activo ? 1.5 : 1),
        ),
        child: InkWell(
          borderRadius: BorderRadius.circular(AppTokens.r12),
          onTap: alTocar,
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: AppTokens.s12),
            child: Column(
              children: [
                // El número cuenta hasta el valor nuevo
                TweenAnimationBuilder<double>(
                  tween: Tween(end: valor.toDouble()),
                  duration: animacionesActivas(context) ? AppTokens.lenta : Duration.zero,
                  curve: Curves.easeOutCubic,
                  builder: (_, v, _) =>
                      Text('${v.round()}', style: AppTextStyles.numero.copyWith(fontSize: 26, color: color, height: 1)),
                ),
                const SizedBox(height: 4),
                Text(titulo, style: AppTextStyles.etiqueta),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
