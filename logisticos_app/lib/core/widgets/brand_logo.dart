import 'dart:io';

import 'package:flutter/material.dart';

import '../../models/marca.dart';
import '../../state/app_state.dart';
import '../config/brand_config.dart';
import '../theme/app_text_styles.dart';

/// Logo de la marca del panel (o el de la app si aún no se ha descargado), con el nombre comercial opcional.
/// Va sobre superficies blancas: el logo de la empresa viene con fondo blanco.
class BrandLogo extends StatelessWidget {
  final double alto;
  final bool conNombre;

  const BrandLogo({super.key, this.alto = 72, this.conNombre = true});

  @override
  Widget build(BuildContext context) {
    final marca = AppState.maybeOf(context)?.marca ?? Marca.defecto;
    final ruta = marca.logoRuta;
    final imagen = ruta != null && File(ruta).existsSync()
        ? Image.file(File(ruta), height: alto, fit: BoxFit.contain, gaplessPlayback: true)
        : Image.asset(BrandConfig.logoAsset, height: alto, fit: BoxFit.contain);
    if (!conNombre) return imagen;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        imagen,
        const SizedBox(height: 12),
        Text(marca.nombreComercial, style: AppTextStyles.titulo, textAlign: TextAlign.center),
      ],
    );
  }
}

/// Solo el logo, pequeño (encabezados).
class BrandLogoSmall extends StatelessWidget {
  const BrandLogoSmall({super.key});

  @override
  Widget build(BuildContext context) => const BrandLogo(alto: 32, conNombre: false);
}
