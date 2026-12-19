import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/theme/app_colors.dart';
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
      setState(() => _error = 'No se pudieron cargar tus plantas: $e');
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
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => PlantaScreen(planta: planta, varias: varias)),
    );
  }

  Future<void> _cerrarSesion() async {
    final state = AppState.of(context);
    await state.cerrarSesion();
    if (!mounted) return;
    Navigator.of(context).pushAndRemoveUntil(
      MaterialPageRoute(builder: (_) => const LoginScreen()),
      (_) => false,
    );
  }

  @override
  Widget build(BuildContext context) {
    final nombre = AppState.of(context).encargada?.nombre;
    return Scaffold(
      backgroundColor: AppColors.backgroundWarm,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        foregroundColor: AppColors.white,
        title: Text('Mis plantas', style: GoogleFonts.montserrat(fontSize: 18, fontWeight: FontWeight.w700)),
        actions: [
          IconButton(
            tooltip: 'Cerrar sesión',
            icon: const Icon(Icons.logout),
            onPressed: _cerrarSesion,
          ),
        ],
      ),
      body: RefreshIndicator(
        color: AppColors.primary,
        onRefresh: _cargar,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
          physics: const AlwaysScrollableScrollPhysics(),
          children: [
            if (nombre != null)
              Padding(
                padding: const EdgeInsets.only(bottom: 4),
                child: Text('Hola, $nombre',
                    style: GoogleFonts.montserrat(fontSize: 18, fontWeight: FontWeight.w700, color: AppColors.darkBrown)),
              ),
            Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: Text('Elige la planta en la que estás para registrar la asistencia.',
                  style: GoogleFonts.inter(fontSize: 13, color: AppColors.grayBrown)),
            ),
            if (_error != null)
              Text(_error!, style: GoogleFonts.inter(fontSize: 13, color: AppColors.primary)),
            if (_plantas == null && _error == null)
              const Padding(
                padding: EdgeInsets.only(top: 48),
                child: Center(child: CircularProgressIndicator(color: AppColors.primary)),
              ),
            if (_plantas != null && _plantas!.isEmpty)
              Padding(
                padding: const EdgeInsets.only(top: 48),
                child: Column(
                  children: [
                    const Icon(Icons.factory_outlined, size: 48, color: AppColors.grayBrown),
                    const SizedBox(height: 12),
                    Text('No tienes plantas asignadas. Contacta al administrador.',
                        textAlign: TextAlign.center,
                        style: GoogleFonts.inter(fontSize: 14, color: AppColors.darkBrown)),
                  ],
                ),
              ),
            ...?_plantas?.map((p) => _TarjetaPlanta(
                  planta: p,
                  ubicacion: _ubicacion,
                  buscandoUbicacion: _buscandoUbicacion,
                  onTap: () => _abrir(p, varias: _plantas!.length > 1),
                )),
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
    if (d <= planta.radioMetros + u.precisionMetros) return ('Estás en la planta', AppColors.green);
    return ('Estás a ${UbicacionService.formatoDistancia(d)}', AppColors.gold);
  }

  @override
  Widget build(BuildContext context) {
    final distancia = _distancia();
    return Card(
      color: AppColors.white,
      elevation: 0,
      margin: const EdgeInsets.only(bottom: 12),
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: const BorderSide(color: AppColors.beige),
      ),
      child: InkWell(
        borderRadius: BorderRadius.circular(16),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: AppColors.primary.withValues(alpha: 0.1),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: const Icon(Icons.factory_outlined, color: AppColors.primary),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(planta.nombre,
                        style: GoogleFonts.montserrat(fontSize: 16, fontWeight: FontWeight.w700, color: AppColors.darkBrown)),
                    if (planta.direccion != null && planta.direccion!.isNotEmpty)
                      Text(planta.direccion!, style: GoogleFonts.inter(fontSize: 12, color: AppColors.grayBrown)),
                    const SizedBox(height: 6),
                    Text('${planta.trabajadores} trabajadores · ${planta.enTurno} en turno',
                        style: GoogleFonts.inter(fontSize: 12, color: AppColors.darkBrown)),
                    if (distancia != null)
                      Padding(
                        padding: const EdgeInsets.only(top: 4),
                        child: Row(
                          children: [
                            Icon(Icons.place, size: 14, color: distancia.$2),
                            const SizedBox(width: 4),
                            Text(distancia.$1,
                                style: GoogleFonts.inter(fontSize: 12, fontWeight: FontWeight.w600, color: distancia.$2)),
                          ],
                        ),
                      )
                    else if (buscandoUbicacion && planta.tieneUbicacion)
                      Padding(
                        padding: const EdgeInsets.only(top: 4),
                        child: Text('Buscando tu ubicación…',
                            style: GoogleFonts.inter(fontSize: 12, color: AppColors.grayBrown)),
                      ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right, color: AppColors.grayBrown),
            ],
          ),
        ),
      ),
    );
  }
}
