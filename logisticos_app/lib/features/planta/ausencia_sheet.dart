import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import '../../core/theme/app_colors.dart';
import '../../models/motivo_ausencia.dart';

/// Hoja para registrar que un trabajador no vino: el motivo y, con "Otro", el texto (máximo 100).
class AusenciaSheet extends StatefulWidget {
  final String nombre;
  const AusenciaSheet({super.key, required this.nombre});

  /// Devuelve el motivo y el detalle, o null si la encargada canceló.
  static Future<(MotivoAusencia, String?)?> show(BuildContext context, String nombre) {
    return showModalBottomSheet<(MotivoAusencia, String?)>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.white,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (_) => AusenciaSheet(nombre: nombre),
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

  bool get _valido =>
      _motivo != null && (_motivo != MotivoAusencia.otro || _detalle.text.trim().isNotEmpty);

  @override
  Widget build(BuildContext context) {
    final esOtro = _motivo == MotivoAusencia.otro;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.of(context).viewInsets.bottom),
      child: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${widget.nombre} no vino',
                style: GoogleFonts.montserrat(
                  fontSize: 17,
                  fontWeight: FontWeight.w700,
                  color: AppColors.darkBrown,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                '¿Cuál fue el motivo?',
                style: GoogleFonts.inter(fontSize: 13, color: AppColors.grayBrown),
              ),
              const SizedBox(height: 8),
              RadioGroup<MotivoAusencia>(
                groupValue: _motivo,
                onChanged: (m) => setState(() => _motivo = m),
                child: Column(
                  children: [
                    for (final m in MotivoAusencia.values)
                      RadioListTile<MotivoAusencia>(
                        value: m,
                        dense: true,
                        contentPadding: EdgeInsets.zero,
                        title: Text(m.etiqueta, style: GoogleFonts.inter(fontSize: 14)),
                      ),
                  ],
                ),
              ),
              if (_motivo != null) ...[
                const SizedBox(height: 6),
                TextField(
                  controller: _detalle,
                  maxLength: MotivoAusencia.maxDetalle,
                  maxLines: 2,
                  minLines: 1,
                  autofocus: esOtro,
                  textCapitalization: TextCapitalization.sentences,
                  onChanged: (_) => setState(() {}),
                  decoration: InputDecoration(
                    labelText: esOtro ? 'Escribe el motivo' : 'Observación (opcional)',
                    border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
                  ),
                ),
              ],
              const SizedBox(height: 8),
              ElevatedButton(
                onPressed: _valido
                    ? () => Navigator.of(context).pop((_motivo!, _detalle.text.trim().isEmpty ? null : _detalle.text.trim()))
                    : null,
                style: ElevatedButton.styleFrom(
                  backgroundColor: AppColors.primary,
                  foregroundColor: Colors.white,
                  minimumSize: const Size.fromHeight(48),
                  shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                ),
                child: const Text('Registrar ausencia'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
