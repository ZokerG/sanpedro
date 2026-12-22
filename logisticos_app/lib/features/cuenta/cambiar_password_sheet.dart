import 'package:flutter/material.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/app_text_styles.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/boton_principal.dart';
import '../../core/widgets/campo_texto.dart';
import '../../core/widgets/hoja.dart';
import '../../services/api_client.dart';
import '../../state/app_state.dart';

/// Hoja para que la encargada cambie su propia contraseña. Devuelve `true` si se cambió.
class CambiarPasswordSheet extends StatefulWidget {
  const CambiarPasswordSheet({super.key});

  static Future<bool?> show(BuildContext context) =>
      mostrarHoja<bool>(context, titulo: 'Cambiar contraseña', cuerpo: (_) => const CambiarPasswordSheet());

  @override
  State<CambiarPasswordSheet> createState() => _CambiarPasswordSheetState();
}

class _CambiarPasswordSheetState extends State<CambiarPasswordSheet> {
  final _form = GlobalKey<FormState>();
  final _actual = TextEditingController();
  final _nueva = TextEditingController();
  final _confirmacion = TextEditingController();

  bool _cargando = false;
  bool _ocultar = true;
  String? _error;

  @override
  void dispose() {
    _actual.dispose();
    _nueva.dispose();
    _confirmacion.dispose();
    super.dispose();
  }

  Future<void> _guardar() async {
    setState(() => _error = null);
    if (!(_form.currentState?.validate() ?? false)) return;
    setState(() => _cargando = true);
    try {
      await AppState.of(context).authService.cambiarPassword(_actual.text, _nueva.text);
      if (mounted) Navigator.of(context).pop(true);
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } catch (_) {
      if (mounted) setState(() => _error = 'No se pudo conectar. Revisa tu conexión.');
    } finally {
      if (mounted) setState(() => _cargando = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final ojo = IconButton(
      tooltip: _ocultar ? 'Mostrar contraseñas' : 'Ocultar contraseñas',
      icon: Icon(_ocultar ? Icons.visibility_outlined : Icons.visibility_off_outlined, color: AppColors.textoSecundario),
      onPressed: () => setState(() => _ocultar = !_ocultar),
    );
    return Form(
      key: _form,
      child: AutofillGroup(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            CampoTexto(
              etiqueta: 'Contraseña actual',
              controller: _actual,
              oculto: _ocultar,
              sufijo: ojo,
              accion: TextInputAction.next,
              autofillHints: const [AutofillHints.password],
              validator: (v) => (v ?? '').isEmpty ? 'Escribe tu contraseña actual' : null,
            ),
            const SizedBox(height: AppTokens.s16),
            CampoTexto(
              etiqueta: 'Nueva contraseña',
              hint: 'Mínimo 8 caracteres',
              controller: _nueva,
              oculto: _ocultar,
              accion: TextInputAction.next,
              autofillHints: const [AutofillHints.newPassword],
              validator: (v) => (v ?? '').length < 8 ? 'Debe tener al menos 8 caracteres' : null,
            ),
            const SizedBox(height: AppTokens.s16),
            CampoTexto(
              etiqueta: 'Confirmar nueva contraseña',
              controller: _confirmacion,
              oculto: _ocultar,
              accion: TextInputAction.done,
              alEnviar: (_) => _guardar(),
              validator: (v) => v != _nueva.text ? 'Las contraseñas no coinciden' : null,
            ),
            if (_error != null) ...[
              const SizedBox(height: AppTokens.s12),
              Text(_error!, style: AppTextStyles.etiqueta.copyWith(color: AppColors.error)),
            ],
            const SizedBox(height: AppTokens.s20),
            BotonPrincipal(texto: 'Guardar', cargando: _cargando, alPresionar: _guardar),
          ],
        ),
      ),
    );
  }
}
