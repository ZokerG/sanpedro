import 'package:flutter/material.dart';
import 'package:flutter_animate/flutter_animate.dart';

import '../theme/tokens.dart';

/// false si el teléfono tiene activado "reducir movimiento" (o quitar animaciones).
bool animacionesActivas(BuildContext context) => !(MediaQuery.maybeOf(context)?.disableAnimations ?? false);

extension EntradaEscalonada on Widget {
  /// Aparece con un leve desplazamiento hacia arriba; [indice] escalona listas (30 ms por elemento, máx. 10).
  Widget entrada(BuildContext context, {int indice = 0}) {
    if (!animacionesActivas(context)) return this;
    // El retraso va dentro de la animación (no con un temporizador aparte que quede pendiente)
    final retraso = Duration(milliseconds: 30 * indice.clamp(0, 10));
    return animate()
        .fadeIn(delay: retraso, duration: AppTokens.media, curve: Curves.easeOut)
        .slideY(begin: 0.06, end: 0, delay: retraso, duration: AppTokens.media, curve: Curves.easeOutCubic);
  }
}
