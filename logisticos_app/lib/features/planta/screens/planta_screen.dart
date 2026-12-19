import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:intl/intl.dart';

import '../../../core/theme/app_colors.dart';
import '../../../models/mi_planta.dart';
import '../../../models/planta_hoy.dart';
import '../../../services/api_client.dart';
import '../ausencia_sheet.dart';
import '../../../services/ubicacion_service.dart';
import '../../../services/cola_marcaciones.dart';
import '../../../state/app_state.dart';
import '../../auth/screens/login_screen.dart';
import '../../captura/captura_rostro_screen.dart';
import '../../cuenta/cambiar_password_sheet.dart';
import '../../plantas/mis_plantas_screen.dart';
import '../../registro/registro_facial_screen.dart';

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

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      // Cuando una marcación pendiente llega al servidor, se refresca la lista
      AppState.of(context).cola.onEnviadas = _cargar;
      _cargar();
    });
  }

  Future<void> _cargar() async {
    try {
      final planta = await AppState.of(
        context,
      ).asistenciaService.obtenerPlanta(widget.planta.id);
      if (!mounted) return;
      setState(() {
        _planta = planta;
        _error = null;
        _cargando = false;
      });
    } catch (e, st) {
      debugPrint('ERROR CARGANDO PLANTA: $e\n$st');
      if (!mounted) return;
      setState(() {
        _error = 'No se pudo cargar la planta: $e';
        _cargando = false;
      });
    }
  }

  Future<void> _marcar(TrabajadorPlanta t) async {
    final esEntrada = t.estado == EstadoHoy.sinMarcar;
    // Sin registro facial no se puede marcar la entrada: primero se registra el rostro
    if (esEntrada && t.biometria == Biometria.sinRegistro) {
      return _registrarRostro(t);
    }
    final titulo = esEntrada ? 'Entrada' : 'Salida';
    final state = AppState.of(context);

    // Antes de abrir la cámara: si el GPS es confiable y está claramente lejos, ni se intenta
    final ubicacion = await _conProgreso(state.ubicacionService.leer(), 'Verificando tu ubicación...');
    if (!mounted) return;
    final lejos = _distanciaFuera(ubicacion);
    if (lejos != null) {
      await _mostrarRechazo(titulo,
          'Estás a ${UbicacionService.formatoDistancia(lejos)} de la planta. Debes estar en la planta para marcar.');
      return;
    }

    final foto = await Navigator.of(context).push<String>(
      MaterialPageRoute(
        builder: (_) => CapturaRostroScreen(titulo: titulo, nombre: t.nombre),
      ),
    );
    if (foto == null || !mounted) return;

    final cola = state.cola;
    final respuesta = await _conProgreso(
      cola.registrar(
        tipo: esEntrada ? 'entrada' : 'salida',
        plantaId: widget.planta.id,
        ubicacion: ubicacion,
        personalId: t.personalId,
        nombre: t.nombre,
        fotoTemporal: foto,
      ),
      'Verificando identidad...',
    );
    if (!mounted) return;

    switch (respuesta.resultado) {
      case ResultadoMarcacion.enviada:
        await _mostrarRegistrada(titulo, t.nombre, respuesta.verificacion, respuesta.ubicacion);
        _cargar();
      case ResultadoMarcacion.pendiente:
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text('Sin señal: la $titulo de ${t.nombre} se enviará automáticamente'),
            backgroundColor: AppColors.gold,
          ),
        );
        _cargar();
      case ResultadoMarcacion.rechazada:
        final repetir = await _mostrarRechazo(titulo, respuesta.mensaje);
        if (repetir == true && mounted) return _marcar(t);
    }
  }

  /// Metros a los que está fuera del radio, solo si el GPS es confiable; null si está dentro o no se sabe.
  /// El servidor vuelve a validar: esto solo evita abrir la cámara en vano.
  int? _distanciaFuera(UbicacionCelular? u) {
    final p = widget.planta;
    if (u == null || !p.tieneUbicacion || u.precisionMetros > UbicacionService.precisionMaxima) return null;
    final d = UbicacionService.distanciaMetros(p.latitud!, p.longitud!, u.latitud, u.longitud);
    return d > p.radioMetros + u.precisionMetros ? d : null;
  }

  /// Muestra un indicador mientras se espera (GPS o servidor; tarda unos segundos).
  Future<T> _conProgreso<T>(Future<T> tarea, String texto) async {
    showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (_) => PopScope(
        canPop: false,
        child: AlertDialog(
          content: Row(
            children: [
              const SizedBox(width: 24, height: 24, child: CircularProgressIndicator(strokeWidth: 2.5)),
              const SizedBox(width: 16),
              Expanded(child: Text(texto)),
            ],
          ),
        ),
      ),
    );
    try {
      return await tarea;
    } finally {
      if (mounted) Navigator.of(context, rootNavigator: true).pop();
    }
  }

  Future<void> _mostrarRegistrada(String titulo, String nombre, String? verificacion, String? ubicacion) {
    final (icono, color, detalle) = switch (verificacion) {
      'VERIFICADA' => (Icons.verified_user, AppColors.green, 'Identidad verificada.'),
      'SIN_BIOMETRIA' => (
        Icons.check_circle,
        AppColors.green,
        'Registrada sin verificación facial: el trabajador no autorizó el uso de su rostro.',
      ),
      _ => (
        Icons.check_circle,
        AppColors.green,
        'La verificación facial se completará en unos minutos.',
      ),
    };
    return showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        icon: Icon(icono, color: color, size: 48),
        title: Text('$titulo registrada'),
        content: Text(
          ubicacion == 'NO_VERIFICADA'
              ? '$nombre\n$detalle\nUbicación no verificada: un administrativo la revisará.'
              : '$nombre\n$detalle',
          textAlign: TextAlign.center,
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Listo')),
        ],
      ),
    );
  }

  /// Devuelve true si la encargada quiere tomar la foto de nuevo.
  Future<bool?> _mostrarRechazo(String titulo, String? mensaje) {
    final texto = mensaje ?? 'No se pudo registrar la ${titulo.toLowerCase()}.';
    final noIdentificado = texto.toLowerCase().contains('rostro');
    final porUbicacion = texto.contains('de la planta') || texto.contains('simulada');
    final puedeRepetir = !porUbicacion && (noIdentificado || texto.toLowerCase().contains('foto'));
    return showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        icon: Icon(
          porUbicacion ? Icons.location_off_outlined : noIdentificado ? Icons.person_off_outlined : Icons.error_outline,
          color: AppColors.primary,
          size: 48,
        ),
        title: Text(noIdentificado ? 'Trabajador no identificado' : 'No se registró la ${titulo.toLowerCase()}'),
        content: Text(texto, textAlign: TextAlign.center),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: Text(puedeRepetir ? 'Cancelar' : 'Entendido'),
          ),
          if (puedeRepetir)
            TextButton(
              onPressed: () => Navigator.pop(ctx, true),
              child: const Text('Tomar foto de nuevo'),
            ),
        ],
      ),
    );
  }

  Future<void> _registrarRostro(TrabajadorPlanta t) async {
    final ok = await Navigator.of(context).push<bool>(
      MaterialPageRoute(builder: (_) => RegistroFacialScreen(trabajador: t, plantaId: widget.planta.id)),
    );
    if (ok != true || !mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text('Registro facial de ${t.nombre} guardado'),
        backgroundColor: AppColors.green,
      ),
    );
    _cargar();
  }

  /// "No vino": elige el motivo y lo registra. Necesita conexión (no pasa por la cola).
  Future<void> _noVino(TrabajadorPlanta t) async {
    final elegido = await AusenciaSheet.show(context, t.nombre);
    if (elegido == null || !mounted) return;
    final (motivo, detalle) = elegido;
    await _accionAusencia(
      () => AppState.of(context).asistenciaService.registrarAusencia(
            plantaId: widget.planta.id,
            personalId: t.personalId,
            motivo: motivo,
            detalle: detalle,
          ),
      'Ausencia de ${t.nombre} registrada: ${motivo.etiqueta}',
    );
  }

  Future<void> _quitarAusencia(TrabajadorPlanta t) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('¿Quitar la ausencia?'),
        content: Text('${t.nombre} volverá a aparecer sin marcar y podrás registrar su entrada.'),
        actions: [
          TextButton(onPressed: () => Navigator.of(ctx).pop(false), child: const Text('Cancelar')),
          TextButton(onPressed: () => Navigator.of(ctx).pop(true), child: const Text('Quitar')),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    await _accionAusencia(
      () => AppState.of(context).asistenciaService.quitarAusencia(
            plantaId: widget.planta.id,
            personalId: t.personalId,
          ),
      'Ausencia de ${t.nombre} quitada',
    );
  }

  Future<void> _accionAusencia(Future<void> Function() accion, String exito) async {
    final mensajero = ScaffoldMessenger.of(context);
    try {
      await _conProgreso(accion(), 'Guardando...');
      mensajero.showSnackBar(SnackBar(content: Text(exito), backgroundColor: AppColors.green));
      _cargar();
    } on ApiException catch (e) {
      mensajero.showSnackBar(SnackBar(content: Text(e.message), backgroundColor: AppColors.primary));
      _cargar();
    } catch (e) {
      debugPrint('Ausencia sin enviar: $e');
      mensajero.showSnackBar(const SnackBar(
        content: Text('Sin conexión: intenta de nuevo'),
        backgroundColor: AppColors.primary,
      ));
    }
  }

  /// Opciones al tocar la tarjeta de un trabajador.
  void _opciones(TrabajadorPlanta t) {
    showModalBottomSheet<void>(
      context: context,
      backgroundColor: AppColors.white,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
      ),
      builder: (ctx) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              title: Text(
                t.nombre,
                style: GoogleFonts.inter(fontWeight: FontWeight.w700),
              ),
              subtitle: Text(switch (t.biometria) {
                Biometria.registrado =>
                  'Rostro registrado (${t.fotosReferencia} fotos)',
                Biometria.noAutoriza => 'No autorizó el registro facial',
                Biometria.sinRegistro => 'Sin registro facial',
              }),
            ),
            const Divider(height: 1),
            if (t.estado == EstadoHoy.sinMarcar)
              ListTile(
                leading: const Icon(Icons.event_busy),
                title: const Text('No vino'),
                onTap: () {
                  Navigator.of(ctx).pop();
                  _noVino(t);
                },
              ),
            if (t.estado == EstadoHoy.ausente)
              ListTile(
                leading: const Icon(Icons.undo),
                title: const Text('Quitar ausencia'),
                onTap: () {
                  Navigator.of(ctx).pop();
                  _quitarAusencia(t);
                },
              ),
            ListTile(
              leading: const Icon(Icons.face_retouching_natural),
              title: Text(
                t.biometria == Biometria.registrado
                    ? 'Volver a registrar rostro'
                    : 'Registrar rostro',
              ),
              onTap: () {
                Navigator.of(ctx).pop();
                _registrarRostro(t);
              },
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _cerrarSesion() async {
    final state = AppState.of(context);
    final pendientes = state.cola.pendientes.length;
    final confirmar = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('¿Cerrar sesión?'),
        content: Text(
          pendientes > 0
              ? 'Tienes $pendientes marcación(es) sin enviar. Si cierras sesión, se enviarán cuando vuelvas a entrar.'
              : 'Tendrás que volver a ingresar con tu correo y contraseña.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancelar'),
          ),
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(true),
            child: const Text('Cerrar sesión'),
          ),
        ],
      ),
    );
    if (confirmar != true || !mounted) return;
    await state.cerrarSesion();
    if (!mounted) return;
    Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()),
      (_) => false,
    );
  }

  @override
  Widget build(BuildContext context) {
    final state = AppState.of(context);
    return Scaffold(
      backgroundColor: AppColors.backgroundWarm,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        foregroundColor: AppColors.white,
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              _planta?.plantaNombre ?? widget.planta.nombre,
              style: GoogleFonts.montserrat(
                fontSize: 18,
                fontWeight: FontWeight.w700,
              ),
            ),
            Text(
              DateFormat("EEEE d 'de' MMMM", 'es_CO').format(DateTime.now()),
              style: GoogleFonts.inter(fontSize: 12, color: Colors.white70),
            ),
          ],
        ),
        actions: [
          if (widget.varias)
            IconButton(
              tooltip: 'Cambiar planta',
              icon: const Icon(Icons.swap_horiz),
              onPressed: () => Navigator.of(context).pushReplacement(
                MaterialPageRoute(builder: (_) => const MisPlantasScreen(entrarDirecto: false)),
              ),
            ),
          PopupMenuButton<String>(
            onSelected: (v) {
              if (v == 'clave') {
                CambiarPasswordSheet.show(context).then((ok) {
                  if (ok == true && mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(
                        content: Text('Contraseña actualizada'),
                        backgroundColor: AppColors.green,
                      ),
                    );
                  }
                });
              }
              if (v == 'salir') _cerrarSesion();
            },
            itemBuilder: (_) => [
              PopupMenuItem(
                value: 'clave',
                child: Text('Cambiar contraseña', style: GoogleFonts.inter()),
              ),
              PopupMenuItem(
                value: 'salir',
                child: Text('Cerrar sesión', style: GoogleFonts.inter()),
              ),
            ],
          ),
        ],
      ),
      body: _cargando
          ? const Center(
              child: CircularProgressIndicator(color: AppColors.primary),
            )
          : RefreshIndicator(
              color: AppColors.primary,
              onRefresh: () async {
                await state.cola.procesar();
                await _cargar();
              },
              child: ListenableBuilder(
                listenable: state.cola,
                builder: (context, _) => _buildLista(state.cola),
              ),
            ),
    );
  }

  Widget _buildLista(ColaMarcaciones cola) {
    final planta = _planta;
    final q = _busqueda.trim().toLowerCase();
    final trabajadores = (planta?.trabajadores ?? [])
        .where((t) => _filtro == null || t.estado == _filtro)
        .where(
          (t) =>
              q.isEmpty ||
              t.nombre.toLowerCase().contains(q) ||
              t.documento.contains(q),
        )
        .toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
      physics: const AlwaysScrollableScrollPhysics(),
      children: [
        if (_error != null)
          _Aviso(
            texto: _error!,
            color: AppColors.primary,
            icono: Icons.cloud_off_outlined,
          ),
        if (cola.pendientes.isNotEmpty)
          _Aviso(
            texto:
                '${cola.pendientes.length} marcación(es) esperando señal. Se enviarán automáticamente.',
            color: AppColors.gold,
            icono: Icons.cloud_upload_outlined,
          ),
        ...cola.rechazadas.map(
          (m) => _Aviso(
            texto: 'No se registró la ${m.tipo} de ${m.nombre}: ${m.error}',
            color: AppColors.primary,
            icono: Icons.error_outline,
            onCerrar: () => cola.descartar(m.clave),
          ),
        ),
        if (planta != null) ...[
          Row(
            children: [
              _Contador(
                titulo: 'Sin marcar',
                valor: planta.sinMarcar,
                color: AppColors.grayBrown,
                activo: _filtro == EstadoHoy.sinMarcar,
                onTap: () => _alternarFiltro(EstadoHoy.sinMarcar),
              ),
              const SizedBox(width: 8),
              _Contador(
                titulo: 'En turno',
                valor: planta.enTurno,
                color: AppColors.green,
                activo: _filtro == EstadoHoy.enTurno,
                onTap: () => _alternarFiltro(EstadoHoy.enTurno),
              ),
              const SizedBox(width: 8),
              _Contador(
                titulo: 'Salieron',
                valor: planta.finalizados,
                color: AppColors.darkBrown,
                activo: _filtro == EstadoHoy.finalizado,
                onTap: () => _alternarFiltro(EstadoHoy.finalizado),
              ),
              const SizedBox(width: 8),
              _Contador(
                titulo: 'Ausentes',
                valor: planta.ausentes,
                color: AppColors.primary,
                activo: _filtro == EstadoHoy.ausente,
                onTap: () => _alternarFiltro(EstadoHoy.ausente),
              ),
            ],
          ),
          const SizedBox(height: 14),
          TextField(
            onChanged: (v) => setState(() => _busqueda = v),
            decoration: InputDecoration(
              hintText: 'Buscar por nombre o documento',
              prefixIcon: const Icon(Icons.search),
              filled: true,
              fillColor: AppColors.white,
              contentPadding: const EdgeInsets.symmetric(vertical: 12),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(14),
                borderSide: BorderSide.none,
              ),
            ),
          ),
          const SizedBox(height: 12),
          if (planta.total == 0)
            _Vacio(texto: 'Esta planta aún no tiene trabajadores asignados.')
          else if (trabajadores.isEmpty)
            _Vacio(texto: 'Nadie coincide con la búsqueda.')
          else
            ...trabajadores.map(
              (t) => _TarjetaTrabajador(
                t: t,
                pendiente: cola.tienePendiente(t.personalId),
                onMarcar: () => _marcar(t),
                onRegistrar: () => _registrarRostro(t),
                onOpciones: () => _opciones(t),
                onNoVino: () => _noVino(t),
                onQuitarAusencia: () => _quitarAusencia(t),
              ),
            ),
        ],
      ],
    );
  }

  void _alternarFiltro(EstadoHoy estado) =>
      setState(() => _filtro = _filtro == estado ? null : estado);
}

String _hora(DateTime dt) => DateFormat('h:mm a', 'es_CO').format(dt);

class _TarjetaTrabajador extends StatelessWidget {
  final TrabajadorPlanta t;
  final bool pendiente;
  final VoidCallback onMarcar;
  final VoidCallback onRegistrar;
  final VoidCallback onOpciones;
  final VoidCallback onNoVino;
  final VoidCallback onQuitarAusencia;

  const _TarjetaTrabajador({
    required this.t,
    required this.pendiente,
    required this.onMarcar,
    required this.onRegistrar,
    required this.onOpciones,
    required this.onNoVino,
    required this.onQuitarAusencia,
  });

  @override
  Widget build(BuildContext context) {
    final iniciales = t.nombre
        .split(' ')
        .where((w) => w.isNotEmpty)
        .take(2)
        .map((w) => w[0])
        .join()
        .toUpperCase();
    final detalle = [
      t.areaNombre,
      if (t.turnoNombre != null)
        '${t.turnoNombre} ${t.horarioTurno ?? ''}'.trim(),
    ].whereType<String>().join(' · ');
    final estado = switch (t.estado) {
      EstadoHoy.sinMarcar => null,
      EstadoHoy.enTurno =>
        'Entró ${_hora(t.horaEntrada!)}${t.minutosTarde > 0 ? ' · tarde ${t.minutosTarde} min' : ''}',
      EstadoHoy.finalizado => 'Salió ${_hora(t.horaSalida!)}',
      EstadoHoy.ausente => [
          'Ausente · ${t.motivoAusencia?.etiqueta ?? 'sin motivo'}',
          if (t.detalleAusencia != null) t.detalleAusencia!,
        ].join(' · '),
    };

    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      decoration: BoxDecoration(
        color: AppColors.white,
        borderRadius: BorderRadius.circular(16),
      ),
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onOpciones,
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              CircleAvatar(
                radius: 22,
                backgroundColor: AppColors.darkBrown,
                child: Text(
                  iniciales,
                  style: GoogleFonts.montserrat(
                    color: Colors.white,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.nombre,
                      style: GoogleFonts.inter(
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                        color: AppColors.darkBrown,
                      ),
                    ),
                    if (detalle.isNotEmpty)
                      Text(
                        detalle,
                        style: GoogleFonts.inter(
                          fontSize: 12,
                          color: AppColors.grayBrown,
                        ),
                      ),
                    if (pendiente)
                      Text(
                        'Pendiente de envío',
                        style: GoogleFonts.inter(
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                          color: AppColors.gold,
                        ),
                      )
                    else if (estado != null)
                      Text(
                        estado,
                        style: GoogleFonts.inter(
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                          color:
                              t.estado == EstadoHoy.ausente ||
                                  (t.minutosTarde > 0 &&
                                      t.estado == EstadoHoy.enTurno)
                              ? AppColors.primary
                              : AppColors.green,
                        ),
                      ),
                    const SizedBox(height: 4),
                    _EstadoBiometria(t: t, onRegistrar: onRegistrar),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  _BotonMarcar(
                    t: t,
                    pendiente: pendiente,
                    onMarcar: onMarcar,
                    onRegistrar: onRegistrar,
                  ),
                  if (t.estado == EstadoHoy.sinMarcar && !pendiente) ...[
                    const SizedBox(height: 6),
                    OutlinedButton(
                      onPressed: onNoVino,
                      style: OutlinedButton.styleFrom(
                        foregroundColor: AppColors.primary,
                        side: const BorderSide(color: AppColors.primary),
                        minimumSize: const Size(0, 34),
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                      ),
                      child: const Text('No vino'),
                    ),
                  ],
                  if (t.estado == EstadoHoy.ausente)
                    TextButton(
                      onPressed: onQuitarAusencia,
                      style: TextButton.styleFrom(
                        foregroundColor: AppColors.darkBrown,
                        minimumSize: const Size(0, 34),
                        padding: const EdgeInsets.symmetric(horizontal: 8),
                      ),
                      child: const Text('Quitar ausencia'),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _EstadoBiometria extends StatelessWidget {
  final TrabajadorPlanta t;
  final VoidCallback onRegistrar;

  const _EstadoBiometria({required this.t, required this.onRegistrar});

  @override
  Widget build(BuildContext context) {
    switch (t.biometria) {
      case Biometria.registrado:
        return Row(
          children: [
            const Icon(
              Icons.verified_user_outlined,
              size: 14,
              color: AppColors.green,
            ),
            const SizedBox(width: 4),
            Text(
              'Rostro registrado',
              style: GoogleFonts.inter(fontSize: 11, color: AppColors.green),
            ),
          ],
        );
      case Biometria.noAutoriza:
        return Text(
          'No autorizó registro facial',
          style: GoogleFonts.inter(fontSize: 11, color: AppColors.grayBrown),
        );
      case Biometria.sinRegistro:
        return GestureDetector(
          onTap: onRegistrar,
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
            decoration: BoxDecoration(
              color: AppColors.gold.withOpacity(0.15),
              borderRadius: BorderRadius.circular(20),
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(
                  Icons.face_retouching_natural,
                  size: 14,
                  color: AppColors.darkBrown,
                ),
                const SizedBox(width: 4),
                Text(
                  'Registrar rostro',
                  style: GoogleFonts.inter(
                    fontSize: 11,
                    fontWeight: FontWeight.w600,
                    color: AppColors.darkBrown,
                  ),
                ),
              ],
            ),
          ),
        );
    }
  }
}

class _BotonMarcar extends StatelessWidget {
  final TrabajadorPlanta t;
  final bool pendiente;
  final VoidCallback onMarcar;
  final VoidCallback onRegistrar;

  const _BotonMarcar({
    required this.t,
    required this.pendiente,
    required this.onMarcar,
    required this.onRegistrar,
  });

  @override
  Widget build(BuildContext context) {
    if (pendiente) {
      return const Icon(Icons.cloud_upload_outlined, color: AppColors.gold);
    }
    if (t.estado == EstadoHoy.finalizado) {
      return const Icon(Icons.check_circle, color: AppColors.green);
    }
    if (t.estado == EstadoHoy.ausente) {
      return const Icon(Icons.event_busy, color: AppColors.primary);
    }
    final entrada = t.estado == EstadoHoy.sinMarcar;
    if (entrada && t.biometria == Biometria.sinRegistro) {
      // Primero el registro facial (3 fotos y autorización firmada)
      return OutlinedButton.icon(
        onPressed: onRegistrar,
        icon: const Icon(Icons.face_retouching_natural, size: 18),
        label: const Text('Registrar rostro'),
        style: OutlinedButton.styleFrom(
          foregroundColor: AppColors.darkBrown,
          side: const BorderSide(color: AppColors.gold, width: 1.5),
          minimumSize: const Size(0, 40),
          padding: const EdgeInsets.symmetric(horizontal: 10),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
        ),
      );
    }
    return ElevatedButton.icon(
      onPressed: onMarcar,
      icon: Icon(entrada ? Icons.login : Icons.logout, size: 18),
      label: Text(entrada ? 'Entrada' : 'Salida'),
      style: ElevatedButton.styleFrom(
        backgroundColor: entrada ? AppColors.green : AppColors.primary,
        foregroundColor: Colors.white,
        // El tema global da ancho infinito a los botones; en una fila se necesita su tamaño natural
        minimumSize: const Size(0, 40),
        padding: const EdgeInsets.symmetric(horizontal: 12),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      ),
    );
  }
}

class _Contador extends StatelessWidget {
  final String titulo;
  final int valor;
  final Color color;
  final bool activo;
  final VoidCallback onTap;

  const _Contador({
    required this.titulo,
    required this.valor,
    required this.color,
    required this.activo,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        child: Container(
          padding: const EdgeInsets.symmetric(vertical: 12),
          decoration: BoxDecoration(
            color: AppColors.white,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
              color: activo ? color : Colors.transparent,
              width: 2,
            ),
          ),
          child: Column(
            children: [
              Text(
                '$valor',
                style: GoogleFonts.montserrat(
                  fontSize: 22,
                  fontWeight: FontWeight.w800,
                  color: color,
                ),
              ),
              Text(
                titulo,
                style: GoogleFonts.inter(
                  fontSize: 11,
                  color: AppColors.grayBrown,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Aviso extends StatelessWidget {
  final String texto;
  final Color color;
  final IconData icono;
  final VoidCallback? onCerrar;

  const _Aviso({
    required this.texto,
    required this.color,
    required this.icono,
    this.onCerrar,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.fromLTRB(12, 10, 4, 10),
      decoration: BoxDecoration(
        color: color.withOpacity(0.12),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Icon(icono, color: color, size: 20),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              texto,
              style: GoogleFonts.inter(
                fontSize: 13,
                color: AppColors.darkBrown,
              ),
            ),
          ),
          if (onCerrar != null)
            IconButton(
              icon: const Icon(Icons.close, size: 18),
              onPressed: onCerrar,
              color: AppColors.grayBrown,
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
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 40),
      child: Text(
        texto,
        textAlign: TextAlign.center,
        style: GoogleFonts.inter(color: AppColors.grayBrown),
      ),
    );
  }
}
