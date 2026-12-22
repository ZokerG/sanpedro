import 'package:flutter/material.dart';
import 'package:wolt_modal_sheet/wolt_modal_sheet.dart';

import '../theme/app_colors.dart';
import '../theme/app_text_styles.dart';
import '../theme/tokens.dart';

/// Hoja inferior de una página: encabezado, cuerpo desplazable y acciones fijas abajo.
Future<T?> mostrarHoja<T>(
  BuildContext context, {
  required String titulo,
  required WidgetBuilder cuerpo,
  List<Widget> acciones = const [],
  bool cerrable = true,
}) {
  return WoltModalSheet.show<T>(
    context: context,
    barrierDismissible: cerrable,
    enableDrag: cerrable,
    modalTypeBuilder: (_) => WoltModalType.bottomSheet(),
    pageListBuilder: (ctx) => [paginaHoja(ctx, titulo: titulo, cuerpo: cuerpo(ctx), acciones: acciones, cerrable: cerrable)],
  );
}

/// Hoja de varias páginas que avanzan cambiando `pagina.value` (con transición entre ellas).
Future<T?> mostrarHojaPaginas<T>(
  BuildContext context, {
  required List<SliverWoltModalSheetPage> Function(BuildContext, ValueNotifier<int> pagina) paginas,
  bool cerrable = true,
}) {
  final pagina = ValueNotifier<int>(0);
  return WoltModalSheet.show<T>(
    context: context,
    pageIndexNotifier: pagina,
    barrierDismissible: cerrable,
    enableDrag: cerrable,
    modalTypeBuilder: (_) => WoltModalType.bottomSheet(),
    pageListBuilder: (ctx) => paginas(ctx, pagina),
  ).whenComplete(pagina.dispose);
}

/// Una página con el estilo de la app, para [mostrarHojaPaginas].
WoltModalSheetPage paginaHoja(
  BuildContext context, {
  required String titulo,
  required Widget cuerpo,
  List<Widget> acciones = const [],
  bool cerrable = true,
  Widget? atras,
}) {
  return WoltModalSheetPage(
    backgroundColor: AppColors.superficie,
    surfaceTintColor: Colors.transparent,
    hasSabGradient: false,
    isTopBarLayerAlwaysVisible: true,
    leadingNavBarWidget: atras,
    topBarTitle: Text(titulo, style: AppTextStyles.subtitulo),
    trailingNavBarWidget: cerrable
        ? IconButton(
            tooltip: 'Cerrar',
            icon: const Icon(Icons.close_rounded, color: AppColors.textoSecundario),
            onPressed: () => Navigator.of(context).maybePop(),
          )
        : null,
    stickyActionBar: acciones.isEmpty
        ? null
        : Container(
            color: AppColors.superficie,
            padding: const EdgeInsets.fromLTRB(AppTokens.s20, AppTokens.s8, AppTokens.s20, AppTokens.s20),
            child: Row(
              children: [
                for (var i = 0; i < acciones.length; i++) ...[
                  if (i > 0) const SizedBox(width: AppTokens.s12),
                  Expanded(child: acciones[i]),
                ],
              ],
            ),
          ),
    child: Padding(
      padding: EdgeInsets.fromLTRB(AppTokens.s20, AppTokens.s4, AppTokens.s20, acciones.isEmpty ? AppTokens.s24 : 96),
      child: cuerpo,
    ),
  );
}

/// Pregunta de confirmación. true solo si se toca la acción; cerrar o cancelar es false.
Future<bool> confirmar(
  BuildContext context, {
  required String titulo,
  required String mensaje,
  required String accion,
  bool destructiva = false,
}) async {
  final r = await mostrarHoja<bool>(
    context,
    titulo: titulo,
    cuerpo: (_) => Text(mensaje, style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario, fontSize: 15)),
    acciones: [
      Builder(
        builder: (c) => OutlinedButton(onPressed: () => Navigator.of(c).pop(false), child: const Text('Cancelar')),
      ),
      Builder(
        builder: (c) => ElevatedButton(
          style: destructiva ? ElevatedButton.styleFrom(backgroundColor: AppColors.error) : null,
          onPressed: () => Navigator.of(c).pop(true),
          child: Text(accion),
        ),
      ),
    ],
  );
  return r ?? false;
}
