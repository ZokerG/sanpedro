import 'dart:async';

import 'package:flutter/material.dart';
import 'package:intl/intl.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_text_styles.dart';
import '../../../core/theme/tokens.dart';
import '../../../core/widgets/hoja.dart';
import '../../../core/widgets/movimiento.dart';
import '../../../core/widgets/ruta_app.dart';
import '../../../models/mi_planta.dart';
import '../../../models/planta_hoy.dart';
import '../../../services/api_client.dart';
import '../../../services/cola_marcaciones.dart';
import '../../../services/ubicacion_service.dart';
import '../../../state/app_state.dart';
import '../../auth/screens/login_screen.dart';
import '../../captura/captura_rostro_screen.dart';
import '../../cuenta/cambiar_password_sheet.dart';
import '../../plantas/mis_plantas_screen.dart';
import '../../registro/registro_facial_screen.dart';
import '../ausencia_sheet.dart';
import '../widgets/contadores.dart';
import '../widgets/tarjeta_trabajador.dart';

/// Pantalla principal de la encargada: su planta y el registro de entrada/salida con foto.
class PlantaScreen extends StatefulWidget {
  /// Planta elegida en "Mis plantas".
  final MiPlanta planta;

  /// true si la encargada tiene varias plantas (muestra "Cambiar planta").
  final bool varias;

  const PlantaScreen({super.key, required this.planta, this.varias = false});

  @override
  State<PlantaScreen> createState() => _PlantaScreenState();
}

class _PlantaScreenState extends State<PlantaScreen> {
  PlantaHoy? _planta;
  String? _error;
  bool _cargando = true;
  String _busqueda = '';
  EstadoHoy? _filtro;
  ColaMarcaciones? _cola;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      // Cuando una marcación pendiente llega al servidor, se refresca la lista
      _cola = AppState.of(context).cola..onEnviadas = _cargar;
      _cargar();
    });
  }

  @override
  void dispose() {
    // La cola vive más que la pantalla: que no llame a una pantalla cerrada
    if (_cola?.onEnviadas == _cargar) _cola!.onEnviadas = null;
    super.dispose();
  }

  Future<void> _cargar() async {
    if (!mounted) return;
    try {
      final planta = await AppState.of(context).asistenciaService.obtenerPlanta(widget.planta.id);
      if (!mounted) return;
      setState(() {
        _planta = planta;
        _error = null;
        _cargando = false;
      });
    } catch (e) {
      debugPrint('Planta: no se pudo cargar (${e.runtimeType})');
      if (!mounted) return;
      setState(() {
        _error = 'No se pudo actualizar la planta. Revisa tu conexión.';
        _cargando = false;
      });
    }
  }

  /// Un toque: cámara de inmediato (el GPS se lee en paralelo), y el envío sigue en la tarjeta.
  Future<void> _marcar(TrabajadorPlanta t) async {
    final state = AppState.of(context);
    final marcaciones = state.marcaciones;
    if (marcaciones.enCurso(t.personalId)) return;
    final esEntrada = t.estado == EstadoHoy.sinMarcar;
    // Sin registro facial no se puede marcar la entrada: primero se registra el rostro
    if (esEntrada && t.biometria == Biometria.sinRegistro) return _registrarRostro(t);
    marcaciones.descartar(t.personalId);

    final lectura = state.ubicacionService.leer();
    // Si el GPS es confiable y está claramente lejos, la cámara lo avisa y no captura
    final rechazo = lectura.then((u) {
      final lejos = _distanciaFuera(u);
      return lejos == null
          ? null
          : 'Estás a ${UbicacionService.formatoDistancia(lejos)} de la planta. Debes estar en la planta para marcar.';
    });

    final titulo = esEntrada ? 'Entrada' : 'Salida';
    final foto = await Navigator.of(context).push<String>(
      rutaApp(CapturaRostroScreen(titulo: titulo, nombre: t.nombre, rechazoUbicacion: rechazo)),
    );
    if (foto == null || !mounted) return;

    final cola = state.cola;
    final plantaId = widget.planta.id;
    unawaited(marcaciones
        .enviar(
          t.personalId,
          () async => cola.registrar(
            tipo: esEntrada ? 'entrada' : 'salida',
            plantaId: plantaId,
            ubicacion: await lectura,
            personalId: t.personalId,
            nombre: t.nombre,
            fotoTemporal: foto,
          ),
        )
        .then((r) {
      if (r != null && r.resultado != ResultadoMarcacion.rechazada) _cargar();
    }));
  }

  /// Metros a los que está fuera del radio, solo si el GPS es confiable; null si está dentro o no se sabe.
  /// El servidor vuelve a validar: esto solo evita tomar la foto en vano.
  int? _distanciaFuera(UbicacionCelular? u) {
    final p = widget.planta;
    if (u == null || !p.tieneUbicacion || u.precisionMetros > UbicacionService.precisionMaxima) return null;
    final d = UbicacionService.distanciaMetros(p.latitud!, p.longitud!, u.latitud, u.longitud);
    return d > p.radioMetros + u.precisionMetros ? d : null;
  }

  void _aviso(String texto, {Color? color}) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(texto), backgroundColor: color));
  }

  Future<void> _registrarRostro(TrabajadorPlanta t) async {
    final ok = await mostrarRegistroFacial(context, plantaId: widget.planta.id, trabajador: t);
    if (ok != true || !mounted) return;
    _aviso('Registro facial de ${t.nombre} guardado', color: AppColors.dentro);
    _cargar();
  }

  /// "No vino": elige el motivo y lo registra. Necesita conexión (no pasa por la cola).
  Future<void> _noVino(TrabajadorPlanta t) async {
    final elegido = await AusenciaSheet.show(context, t.nombre);
    if (elegido == null || !mounted) return;
    final (motivo, detalle) = elegido;
    final servicio = AppState.of(context).asistenciaService;
    await _accionAusencia(
      () => servicio.registrarAusencia(
        plantaId: widget.planta.id,
        personalId: t.personalId,
        motivo: motivo,
        detalle: detalle,
      ),
      'Ausencia de ${t.nombre} registrada: ${motivo.etiqueta}',
    );
  }

  Future<void> _quitarAusencia(TrabajadorPlanta t) async {
    final servicio = AppState.of(context).asistenciaService;
    final ok = await confirmar(
      context,
      titulo: '¿Quitar la ausencia?',
      mensaje: '${t.nombre} volverá a aparecer sin marcar y podrás registrar su entrada.',
      accion: 'Quitar',
    );
    if (!ok || !mounted) return;
    await _accionAusencia(
      () => servicio.quitarAusencia(plantaId: widget.planta.id, personalId: t.personalId),
      'Ausencia de ${t.nombre} quitada',
    );
  }

  Future<void> _accionAusencia(Future<void> Function() accion, String exito) async {
    try {
      await accion();
      if (!mounted) return;
      _aviso(exito, color: AppColors.dentro);
      _cargar();
    } on ApiException catch (e) {
      if (!mounted) return;
      _aviso(e.message, color: AppColors.error);
      _cargar();
    } catch (e) {
      debugPrint('Ausencia sin enviar (${e.runtimeType})');
      if (mounted) _aviso('Sin conexión: intenta de nuevo', color: AppColors.error);
    }
  }

  /// Opciones al tocar la tarjeta de un trabajador.
  void _opciones(TrabajadorPlanta t) {
    Widget opcion(IconData icono, String texto, VoidCallback accion) => Builder(
          builder: (c) => ListTile(
            contentPadding: EdgeInsets.zero,
            leading: Icon(icono, color: AppColors.marino),
            title: Text(texto, style: AppTextStyles.cuerpo.copyWith(fontSize: 15)),
            onTap: () {
              Navigator.of(c).pop();
              accion();
            },
          ),
        );
    mostrarHoja<void>(
      context,
      titulo: t.nombre,
      cuerpo: (_) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            switch (t.biometria) {
              Biometria.registrado => 'Rostro registrado (${t.fotosReferencia} fotos)',
              Biometria.noAutoriza => 'No autorizó el registro facial',
              Biometria.sinRegistro => 'Sin registro facial',
            },
            style: AppTextStyles.etiqueta,
          ),
          const SizedBox(height: AppTokens.s8),
          if (t.estado == EstadoHoy.sinMarcar) opcion(Icons.event_busy_outlined, 'No vino', () => _noVino(t)),
          if (t.estado == EstadoHoy.ausente) opcion(Icons.undo_rounded, 'Quitar ausencia', () => _quitarAusencia(t)),
          opcion(
            Icons.face_retouching_natural,
            t.biometria == Biometria.registrado ? 'Volver a registrar rostro' : 'Registrar rostro',
            () => _registrarRostro(t),
          ),
        ],
      ),
    );
  }

  Future<void> _cerrarSesion() async {
    final state = AppState.of(context);
    final pendientes = state.cola.pendientes.length;
    final ok = await confirmar(
      context,
      titulo: '¿Cerrar sesión?',
      mensaje: pendientes > 0
          ? 'Tienes $pendientes marcación(es) sin enviar. Se enviarán cuando vuelvas a entrar.'
          : 'Tendrás que volver a ingresar con tu correo y contraseña.',
      accion: 'Cerrar sesión',
      destructiva: true,
    );
    if (!ok || !mounted) return;
    await state.cerrarSesion();
    if (!mounted) return;
    Navigator.of(context).pushAndRemoveUntil(rutaApp(const LoginScreen()), (_) => false);
  }

  Future<void> _cambiarClave() async {
    final ok = await CambiarPasswordSheet.show(context);
    if (ok == true && mounted) _aviso('Contraseña actualizada', color: AppColors.dentro);
  }

  @override
  Widget build(BuildContext context) {
    final state = AppState.of(context);
    final fecha = DateFormat("EEEE d 'de' MMMM", 'es_CO').format(DateTime.now());
    return Scaffold(
      appBar: AppBar(
        titleSpacing: AppTokens.s20,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(_planta?.plantaNombre ?? widget.planta.nombre, overflow: TextOverflow.ellipsis),
            Text('${fecha[0].toUpperCase()}${fecha.substring(1)}', style: AppTextStyles.etiqueta),
          ],
        ),
        actions: [
          if (widget.varias)
            IconButton(
              tooltip: 'Cambiar planta',
              icon: const Icon(Icons.swap_horiz_rounded),
              onPressed: () => Navigator.of(context).pushReplacement(
                rutaApp(const MisPlantasScreen(entrarDirecto: false)),
              ),
            ),
          PopupMenuButton<String>(
            tooltip: 'Más opciones',
            icon: const Icon(Icons.more_vert_rounded),
            onSelected: (v) => v == 'clave' ? _cambiarClave() : _cerrarSesion(),
            itemBuilder: (_) => const [
              PopupMenuItem(value: 'clave', child: Text('Cambiar contraseña')),
              PopupMenuItem(value: 'salir', child: Text('Cerrar sesión')),
            ],
          ),
        ],
      ),
      body: _cargando
          ? const Center(child: CircularProgressIndicator())
          : RefreshIndicator(
              onRefresh: () async {
                await state.cola.procesar();
                await _cargar();
              },
              child: ListenableBuilder(
                listenable: Listenable.merge([state.cola, state.marcaciones]),
                builder: (context, _) => _lista(state),
              ),
            ),
    );
  }

  Widget _lista(AppStateController state) {
    final cola = state.cola;
    final planta = _planta;
    final q = _busqueda.trim().toLowerCase();
    final trabajadores = (planta?.trabajadores ?? [])
        .where((t) => _filtro == null || t.estado == _filtro)
        .where((t) => q.isEmpty || t.nombre.toLowerCase().contains(q) || t.documento.contains(q))
        .toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(AppTokens.s16, AppTokens.s8, AppTokens.s16, AppTokens.s32),
      physics: const AlwaysScrollableScrollPhysics(),
      children: [
        if (_error != null) _Aviso(texto: _error!, color: AppColors.error, icono: Icons.cloud_off_outlined),
        if (cola.pendientes.isNotEmpty)
          _Aviso(
            texto: '${cola.pendientes.length} marcación(es) esperando señal. Se enviarán automáticamente.',
            color: AppColors.pendiente,
            icono: Icons.cloud_upload_outlined,
          ),
        ...cola.rechazadas.map(
          (m) => _Aviso(
            texto: 'No se registró la ${m.tipo} de ${m.nombre}: ${m.error}',
            color: AppColors.error,
            icono: Icons.error_outline,
            onCerrar: () => cola.descartar(m.clave),
          ),
        ),
        if (planta != null) ...[
          Contadores(
            planta: planta,
            filtro: _filtro,
            alTocar: (e) => setState(() => _filtro = _filtro == e ? null : e),
          ),
          const SizedBox(height: AppTokens.s12),
          TextField(
            onChanged: (v) => setState(() => _busqueda = v),
            textInputAction: TextInputAction.search,
            decoration: const InputDecoration(
              hintText: 'Buscar por nombre o documento',
              prefixIcon: Icon(Icons.search_rounded),
              contentPadding: EdgeInsets.symmetric(vertical: 12),
            ),
          ),
          const SizedBox(height: AppTokens.s12),
          if (planta.total == 0)
            const _Vacio(texto: 'Esta planta aún no tiene trabajadores asignados.')
          else if (trabajadores.isEmpty)
            const _Vacio(texto: 'Nadie coincide con la búsqueda.')
          else
            for (final (i, t) in trabajadores.indexed)
              KeyedSubtree(
                key: ValueKey(t.personalId),
                child: TarjetaTrabajador(
                  t: t,
                  envio: state.marcaciones.de(t.personalId),
                  pendienteEnCola: cola.tienePendiente(t.personalId),
                  alMarcar: () => _marcar(t),
                  alRegistrar: () => _registrarRostro(t),
                  alOpciones: () => _opciones(t),
                  alNoVino: () => _noVino(t),
                  alQuitarAusencia: () => _quitarAusencia(t),
                  alDescartar: () => state.marcaciones.descartar(t.personalId),
                ).entrada(context, indice: i),
              ),
        ],
      ],
    );
  }
}

class _Aviso extends StatelessWidget {
  final String texto;
  final Color color;
  final IconData icono;
  final VoidCallback? onCerrar;

  const _Aviso({required this.texto, required this.color, required this.icono, this.onCerrar});

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: AppTokens.s12),
      padding: const EdgeInsets.fromLTRB(AppTokens.s12, 10, AppTokens.s4, 10),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.1),
        borderRadius: BorderRadius.circular(AppTokens.r12),
      ),
      child: Row(
        children: [
          Icon(icono, color: color, size: 20),
          const SizedBox(width: 10),
          Expanded(child: Text(texto, style: AppTextStyles.cuerpo.copyWith(fontSize: 13))),
          if (onCerrar != null)
            IconButton(
              tooltip: 'Descartar',
              icon: const Icon(Icons.close_rounded, size: 18),
              onPressed: onCerrar,
              color: AppColors.textoSecundario,
            ),
        ],
      ),
    );
  }
}

class _Vacio extends StatelessWidget {
  final String texto;
  const _Vacio({required this.texto});

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 40),
        child: Text(texto, textAlign: TextAlign.center, style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario)),
      );
}
