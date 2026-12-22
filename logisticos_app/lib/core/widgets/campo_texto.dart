import 'package:flutter/material.dart';

import '../theme/app_text_styles.dart';

/// Campo con la etiqueta arriba y el error debajo (sin ventanas).
class CampoTexto extends StatelessWidget {
  final String etiqueta;
  final TextEditingController? controller;
  final FocusNode? focusNode;
  final String? hint;
  final String? Function(String?)? validator;
  final String? errorTexto;
  final TextInputType? teclado;
  final TextInputAction? accion;
  final ValueChanged<String>? alEnviar;
  final ValueChanged<String>? alCambiar;
  final Iterable<String>? autofillHints;
  final bool oculto;
  final Widget? sufijo;
  final int maxLineas;
  final bool habilitado;
  final int? maxLongitud;

  const CampoTexto({
    super.key,
    required this.etiqueta,
    this.controller,
    this.focusNode,
    this.hint,
    this.validator,
    this.errorTexto,
    this.teclado,
    this.accion,
    this.alEnviar,
    this.alCambiar,
    this.autofillHints,
    this.oculto = false,
    this.sufijo,
    this.maxLineas = 1,
    this.habilitado = true,
    this.maxLongitud,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Padding(
          padding: const EdgeInsets.only(left: 2, bottom: 6),
          child: Text(etiqueta, style: AppTextStyles.etiqueta),
        ),
        TextFormField(
          controller: controller,
          focusNode: focusNode,
          validator: validator,
          keyboardType: teclado,
          textInputAction: accion,
          onFieldSubmitted: alEnviar,
          onChanged: alCambiar,
          autofillHints: autofillHints,
          obscureText: oculto,
          maxLines: oculto ? 1 : maxLineas,
          enabled: habilitado,
          maxLength: maxLongitud,
          style: AppTextStyles.cuerpo.copyWith(fontSize: 15),
          decoration: InputDecoration(hintText: hint, errorText: errorTexto, suffixIcon: sufijo, errorMaxLines: 3),
        ),
      ],
    );
  }
}
