import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/theme/app_colors.dart';
import '../../core/theme/app_text_styles.dart';
import '../../core/theme/tokens.dart';
import '../../core/widgets/hoja.dart';
import '../../core/widgets/movimiento.dart';
import '../../core/widgets/ruta_app.dart';
import '../../models/mi_planta.dart';
import '../../services/ubicacion_service.dart';
import '../../state/app_state.dart';
import '../auth/screens/login_screen.dart';
import '../planta/screens/planta_screen.dart';

/// Primera pantalla de la encargada: sus plantas. Elige en cuál está para registrar la asistencia.
/// La distancia es solo una guía; quien decide si puede marcar es el servidor, en cada marcación.
class MisPlantasScreen extends StatefulWidget {
  /// false cuando la encargada pidió "Cambiar planta": no se entra directo aunque tenga una sola.
  final bool entrarDirecto;

  const MisPlantasScreen({super.key, this.entrarDirecto = true});

  @override
  State<MisPlantasScreen> createState() => _MisPlantasScreenState();
}

class _MisPlantasScreenState extends State<MisPlantasScreen> {
  static const _keyUltima = 'ultima_planta_id';

  List<MiPlanta>? _plantas;
  UbicacionCelular? _ubicacion;
  bool _buscandoUbicacion = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _cargar());
  }

  Future<void> _cargar() async {
    final state = AppState.of(context);
    setState(() => _error = null);
    try {
      final plantas = await state.asistenciaService.misPlantas();
      final prefs = await SharedPreferences.getInstance();
      final ultima = prefs.getInt(_keyUltima);
      // La última planta elegida va primero
      plantas.sort((a, b) => (a.id == ultima ? 0 : 1).compareTo(b.id == ultima ? 0 : 1));
      if (!mounted) return;
      setState(() => _plantas = plantas);
      if (plantas.length == 1 && widget.entrarDirecto) {
        _abrir(plantas.first, varias: false);
        return;
      }
      _leerUbicacion(state.ubicacionService);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'No se pudieron cargar tus plantas. Revisa tu conexión.');
    }
  }

  Future<void> _leerUbicacion(UbicacionService servicio) async {
    setState(() => _buscandoUbicacion = true);
    final u = await servicio.leer();
    if (!mounted) return;
    setState(() {
      _ubicacion = u;
      _buscandoUbicacion = false;
    });
  }

  Future<void> _abrir(MiPlanta planta, {required bool varias}) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setInt(_keyUltima, planta.id);
    if (!mounted) return;
    Navigator.of(context).pushReplacement(rutaApp(PlantaScreen(planta: planta, varias: varias)));
  }

  Future<void> _cerrarSesion() async {
    final ok = await confirmar(context,
        titulo: '¿Cerrar sesión?',
        mensaje: 'Las marcaciones que estén pendientes de envío se conservan en el teléfono.',
        accion: 'Cerrar sesión',
        destructiva: true);
    if (!ok || !mounted) return;
    final state = AppState.of(context);
    await state.cerrarSesion();
    if (!mounted) return;
    Navigator.of(context).pushAndRemoveUntil(rutaApp(const LoginScreen()), (_) => false);
  }

  @override
  Widget build(BuildContext context) {
    final nombre = AppState.of(context).encargada?.nombre;
    final primero = nombre?.trim().split(RegExp(r'\s+')).first;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Mis plantas'),
        actions: [
          IconButton(tooltip: 'Cerrar sesión', icon: const Icon(Icons.logout_rounded), onPressed: _cerrarSesion),
          const SizedBox(width: AppTokens.s4),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: _cargar,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(AppTokens.s20, AppTokens.s8, AppTokens.s20, AppTokens.s32),
          physics: const AlwaysScrollableScrollPhysics(),
          children: [
            if (primero != null && primero.isNotEmpty)
              Text('Hola, $primero', style: AppTextStyles.titulo).entrada(context),
            const SizedBox(height: AppTokens.s4),
            Text('Elige la planta en la que estás para registrar la asistencia.',
                    style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario))
                .entrada(context, indice: 1),
            const SizedBox(height: AppTokens.s20),
            if (_error != null) _Aviso(texto: _error!, alReintentar: _cargar),
            if (_plantas == null && _error == null)
              for (var i = 0; i < 2; i++) const _TarjetaCargando(),
            if (_plantas != null && _plantas!.isEmpty)
              const _Vacio(texto: 'No tienes plantas asignadas. Contacta al administrador.'),
            for (final (i, p) in (_plantas ?? const <MiPlanta>[]).indexed)
              _TarjetaPlanta(
                planta: p,
                ubicacion: _ubicacion,
                buscandoUbicacion: _buscandoUbicacion,
                onTap: () => _abrir(p, varias: _plantas!.length > 1),
              ).entrada(context, indice: i + 2),
          ],
        ),
      ),
    );
  }
}

class _Aviso extends StatelessWidget {
  final String texto;
  final Future<void> Function() alReintentar;
  const _Aviso({required this.texto, required this.alReintentar});

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(AppTokens.s16),
        decoration: BoxDecoration(color: AppColors.errorFondo, borderRadius: BorderRadius.circular(AppTokens.r12)),
        child: Row(
          children: [
            const Icon(Icons.wifi_off_rounded, color: AppColors.error, size: 20),
            const SizedBox(width: AppTokens.s12),
            Expanded(child: Text(texto, style: AppTextStyles.cuerpo.copyWith(color: AppColors.error))),
            TextButton(onPressed: alReintentar, child: const Text('Reintentar')),
          ],
        ),
      );
}

class _Vacio extends StatelessWidget {
  final String texto;
  const _Vacio({required this.texto});

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 48),
        child: Column(
          children: [
            Container(
              width: 64,
              height: 64,
              decoration: const BoxDecoration(color: AppColors.relleno, shape: BoxShape.circle),
              child: const Icon(Icons.factory_outlined, size: 28, color: AppColors.textoSecundario),
            ),
            const SizedBox(height: AppTokens.s16),
            Text(texto, textAlign: TextAlign.center, style: AppTextStyles.cuerpo),
          ],
        ),
      );
}

/// Esqueleto mientras cargan las plantas (sin saltos de diseño).
class _TarjetaCargando extends StatelessWidget {
  const _TarjetaCargando();

  @override
  Widget build(BuildContext context) {
    Widget barra(double ancho) => Container(
        width: ancho,
        height: 12,
        decoration: BoxDecoration(color: AppColors.relleno, borderRadius: BorderRadius.circular(6)));
    return Card(
      margin: const EdgeInsets.only(bottom: AppTokens.s12),
      child: Padding(
        padding: const EdgeInsets.all(AppTokens.s16),
        child: Row(
          children: [
            Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(color: AppColors.relleno, borderRadius: BorderRadius.circular(AppTokens.r12))),
            const SizedBox(width: 14),
            Column(crossAxisAlignment: CrossAxisAlignment.start, children: [barra(140), const SizedBox(height: 8), barra(90)]),
          ],
        ),
      ),
    );
  }
}

class _TarjetaPlanta extends StatelessWidget {
  final MiPlanta planta;
  final UbicacionCelular? ubicacion;
  final bool buscandoUbicacion;
  final VoidCallback onTap;

  const _TarjetaPlanta({
    required this.planta,
    required this.ubicacion,
    required this.buscandoUbicacion,
    required this.onTap,
  });

  /// "Estás en la planta" / "Estás a 2,3 km", o null si no se puede calcular.
  (String, Color)? _distancia() {
    final u = ubicacion;
    if (u == null || !planta.tieneUbicacion) return null;
    final d = UbicacionService.distanciaMetros(planta.latitud!, planta.longitud!, u.latitud, u.longitud);
    if (d <= planta.radioMetros + u.precisionMetros) return ('Estás en la planta', AppColors.dentro);
    return ('Estás a ${UbicacionService.formatoDistancia(d)}', AppColors.pendiente);
  }

  @override
  Widget build(BuildContext context) {
    final acento = Theme.of(context).colorScheme.primary;
    final distancia = _distancia();
    return Card(
      margin: const EdgeInsets.only(bottom: AppTokens.s12),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(AppTokens.s16),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: acento.withValues(alpha: 0.08),
                  borderRadius: BorderRadius.circular(AppTokens.r12),
                ),
                child: Icon(Icons.factory_outlined, color: acento),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(planta.nombre, style: AppTextStyles.subtitulo),
                    if (planta.direccion != null && planta.direccion!.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(top: 2),
                        child: Text(planta.direccion!, style: AppTextStyles.etiqueta),
                      ),
                    const SizedBox(height: AppTokens.s12),
                    Wrap(
                      spacing: AppTokens.s8,
                      runSpacing: AppTokens.s8,
                      children: [
                        _Dato(icono: Icons.groups_2_outlined, texto: '${planta.trabajadores} trabajadores'),
                        _Dato(icono: Icons.login_rounded, texto: '${planta.enTurno} en turno', color: AppColors.dentro),
                      ],
                    ),
                    AnimatedSwitcher(
                      duration: AppTokens.media,
                      child: distancia != null
                          ? Padding(
                              key: const ValueKey('distancia'),
                              padding: const EdgeInsets.only(top: AppTokens.s8),
                              child: Row(children: [
                                Icon(Icons.place_outlined, size: 14, color: distancia.$2),
                                const SizedBox(width: 4),
                                Text(distancia.$1,
                                    style: AppTextStyles.etiqueta.copyWith(color: distancia.$2, fontWeight: FontWeight.w600)),
                              ]),
                            )
                          : buscandoUbicacion && planta.tieneUbicacion
                              ? Padding(
                                  key: const ValueKey('buscando'),
                                  padding: const EdgeInsets.only(top: AppTokens.s8),
                                  child: Text('Buscando tu ubicación…', style: AppTextStyles.etiqueta),
                                )
                              : const SizedBox(key: ValueKey('nada')),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right_rounded, color: AppColors.textoSecundario),
            ],
          ),
        ),
      ),
    );
  }
}

class _Dato extends StatelessWidget {
  final IconData icono;
  final String texto;
  final Color color;
  const _Dato({required this.icono, required this.texto, this.color = AppColors.textoSecundario});

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        decoration: BoxDecoration(color: AppColors.relleno, borderRadius: BorderRadius.circular(AppTokens.r8)),
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          Icon(icono, size: 14, color: color),
          const SizedBox(width: 4),
          Text(texto, style: AppTextStyles.etiqueta.copyWith(color: AppColors.marino)),
        ]),
      );
}
