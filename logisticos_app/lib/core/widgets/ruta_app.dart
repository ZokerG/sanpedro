import 'package:animations/animations.dart';
import 'package:flutter/material.dart';

import '../theme/app_colors.dart';
import '../theme/tokens.dart';

/// Transición única de la app: desplazamiento horizontal con desvanecimiento.
Route<T> rutaApp<T>(Widget pantalla) => PageRouteBuilder<T>(
      transitionDuration: AppTokens.lenta,
      reverseTransitionDuration: AppTokens.media,
      pageBuilder: (_, _, _) => pantalla,
      transitionsBuilder: (context, animacion, secundaria, hijo) {
        if (MediaQuery.maybeOf(context)?.disableAnimations ?? false) return hijo;
        return SharedAxisTransition(
          animation: animacion,
          secondaryAnimation: secundaria,
          transitionType: SharedAxisTransitionType.horizontal,
          fillColor: AppColors.fondo,
          child: hijo,
        );
      },
    );
