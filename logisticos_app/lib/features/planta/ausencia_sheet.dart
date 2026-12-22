import 'package:flutter/material.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/app_text_styles.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/boton_principal.dart';
import '../../core/widgets/campo_texto.dart';
import '../../core/widgets/hoja.dart';
import '../../models/motivo_ausencia.dart';

/// Hoja para registrar que un trabajador no vino: el motivo y, con "Otro", el texto (máximo 100).
class AusenciaSheet extends StatefulWidget {
  final String nombre;
  const AusenciaSheet({super.key, required this.nombre});

  /// Devuelve el motivo y el detalle, o null si la encargada canceló.
  static Future<(MotivoAusencia, String?)?> show(BuildContext context, String nombre) {
    return mostrarHoja<(MotivoAusencia, String?)>(
      context,
      titulo: '$nombre no vino',
      cuerpo: (_) => AusenciaSheet(nombre: nombre),
    );
  }

  @override
  State<AusenciaSheet> createState() => _AusenciaSheetState();
}

class _AusenciaSheetState extends State<AusenciaSheet> {
  MotivoAusencia? _motivo;
  final _detalle = TextEditingController();

  @override
  void dispose() {
    _detalle.dispose();
    super.dispose();
  }

  bool get _valido => _motivo != null && (_motivo != MotivoAusencia.otro || _detalle.text.trim().isNotEmpty);

  @override
  Widget build(BuildContext context) {
    final acento = Theme.of(context).colorScheme.primary;
    final esOtro = _motivo == MotivoAusencia.otro;
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text('¿Cuál fue el motivo?', style: AppTextStyles.etiqueta),
        const SizedBox(height: AppTokens.s12),
        Wrap(
          spacing: AppTokens.s8,
          runSpacing: AppTokens.s8,
          children: [
            for (final m in MotivoAusencia.values)
              ChoiceChip(
                label: Text(m.etiqueta),
                selected: _motivo == m,
                onSelected: (_) => setState(() => _motivo = m),
                showCheckmark: false,
                labelStyle: AppTextStyles.cuerpo.copyWith(
                  color: _motivo == m ? Colors.white : AppColors.marino,
                  fontWeight: FontWeight.w500,
                ),
                selectedColor: acento,
                backgroundColor: AppColors.superficie,
                side: BorderSide(color: _motivo == m ? acento : AppColors.borde),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(AppTokens.r20)),
              ),
          ],
        ),
        AnimatedSize(
          duration: AppTokens.media,
          curve: Curves.easeOutCubic,
          child: _motivo == null
              ? const SizedBox(width: double.infinity)
              : Padding(
                  padding: const EdgeInsets.only(top: AppTokens.s16),
                  child: CampoTexto(
                    etiqueta: esOtro ? 'Escribe el motivo' : 'Observación (opcional)',
                    controller: _detalle,
                    maxLineas: 2,
                    alCambiar: (_) => setState(() {}),
                    maxLongitud: MotivoAusencia.maxDetalle,
                  ),
                ),
        ),
        const SizedBox(height: AppTokens.s20),
        BotonPrincipal(
          texto: 'Registrar ausencia',
          alPresionar: _valido
              ? () {
                  final d = _detalle.text.trim();
                  Navigator.of(context).pop((_motivo!, d.isEmpty ? null : d));
                }
              : null,
        ),
      ],
    );
  }
}
