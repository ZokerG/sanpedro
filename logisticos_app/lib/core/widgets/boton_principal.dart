import 'package:flutter/material.dart';

import '../theme/tokens.dart';

/// Botón de la acción principal de una pantalla u hoja, con estado de carga.
class BotonPrincipal extends StatelessWidget {
  final String texto;
  final VoidCallback? alPresionar;
  final bool cargando;
  final IconData? icono;

  const BotonPrincipal({super.key, required this.texto, this.alPresionar, this.cargando = false, this.icono});

  @override
  Widget build(BuildContext context) {
    final contenido = AnimatedSwitcher(
      duration: AppTokens.rapida,
      child: cargando
          ? const SizedBox(
              key: ValueKey('cargando'),
              width: 22,
              height: 22,
              child: CircularProgressIndicator(strokeWidth: 2.4, color: Colors.white),
            )
          : Row(
              key: const ValueKey('texto'),
              mainAxisSize: MainAxisSize.min,
              children: [
                if (icono != null) ...[Icon(icono, size: 20), const SizedBox(width: 8)],
                Flexible(child: Text(texto, overflow: TextOverflow.ellipsis)),
              ],
            ),
    );
    return ElevatedButton(onPressed: cargando ? null : alPresionar, child: contenido);
  }
}
