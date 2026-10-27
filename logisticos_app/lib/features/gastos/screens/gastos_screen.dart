import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:intl/intl.dart';
import 'package:file_picker/file_picker.dart';
import '../../../core/theme/app_colors.dart';
import '../../../models/solicitud_compra.dart';
import '../../../state/app_state.dart';

class _MilesSeparatorFormatter extends TextInputFormatter {
  final _fmt = NumberFormat('#,###', 'es_CO');

  @override
  TextEditingValue formatEditUpdate(
    TextEditingValue oldValue,
    TextEditingValue newValue,
  ) {
    final digits = newValue.text.replaceAll(RegExp(r'[^\d]'), '');
    if (digits.isEmpty) return newValue.copyWith(text: '');
    final formatted = _fmt.format(int.parse(digits));
    return TextEditingValue(
      text: formatted,
      selection: TextSelection.collapsed(offset: formatted.length),
    );
  }
}

class GastosScreen extends StatefulWidget {
  const GastosScreen({super.key});

  @override
  State<GastosScreen> createState() => _GastosScreenState();
}

class _GastosScreenState extends State<GastosScreen>
    with SingleTickerProviderStateMixin {
  TabController? _tabCtrl;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_tabCtrl == null) {
      final logistico = AppState.of(context).logistico;
      _tabCtrl = TabController(
        length: logistico?.esAdmin == true ? 2 : 1,
        vsync: this,
      );
    }
  }

  @override
  void dispose() {
    _tabCtrl?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final logistico = AppState.of(context).logistico;
    final esAdmin = logistico?.esAdmin == true;

    return Scaffold(
      backgroundColor: AppColors.backgroundWarm,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        title: Text(
          'Gastos',
          style: GoogleFonts.montserrat(
            fontSize: 20,
            fontWeight: FontWeight.w700,
            color: AppColors.white,
          ),
        ),
        bottom: esAdmin
            ? TabBar(
                controller: _tabCtrl!,
                indicatorColor: AppColors.gold,
                labelColor: AppColors.white,
                unselectedLabelColor: AppColors.white.withValues(alpha: 0.6),
                labelStyle: GoogleFonts.inter(
                  fontSize: 13,
                  fontWeight: FontWeight.w600,
                ),
                tabs: const [
                  Tab(text: 'Mis Gastos'),
                  Tab(text: 'Pendientes'),
                ],
              )
            : null,
      ),
      body: esAdmin
          ? TabBarView(
              controller: _tabCtrl!,
              children: const [
                _MisGastosList(),
                _PendientesList(),
              ],
            )
          : const _MisGastosList(),
      floatingActionButton: FloatingActionButton.extended(
        backgroundColor: AppColors.gold,
        foregroundColor: AppColors.darkBrown,
        onPressed: () => _abrirFormulario(context),
        icon: const Icon(Icons.add),
        label: Text(
          'Nuevo gasto',
          style: GoogleFonts.montserrat(
            fontSize: 13,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
    );
  }

  void _abrirFormulario(BuildContext context) {
    Navigator.of(context).push(
      MaterialPageRoute(builder: (_) => const CrearGastoScreen()),
    );
  }
}

class _MisGastosList extends StatefulWidget {
  const _MisGastosList();
  @override
  State<_MisGastosList> createState() => _MisGastosListState();
}

class _MisGastosListState extends State<_MisGastosList> {
  List<SolicitudCompra> _gastos = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  Future<void> _load() async {
    final state = AppState.of(context);
    final logistico = state.logistico;
    if (logistico == null) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final gastos = await state.gastoService.getMisGastos(int.parse(logistico.id));
      if (!mounted) return;
      setState(() {
        _gastos = gastos;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = e.toString();
      });
    }
  }

  Future<void> _subirComprobante(SolicitudCompra gasto) async {
    try {
      final result = await FilePicker.platform.pickFiles(type: FileType.image);
      if (result == null || result.files.single.path == null) return;

      final state = AppState.of(context);
      await state.gastoService.subirComprobante(gasto.id, result.files.single.path!);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: const Text('Comprobante subido exitosamente'),
          backgroundColor: AppColors.green,
        ),
      );
      _load();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Error: $e'), backgroundColor: AppColors.primary),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return const Center(
        child: CircularProgressIndicator(
          valueColor: AlwaysStoppedAnimation(AppColors.primary),
        ),
      );
    }
    if (_error != null) {
      return _buildError();
    }
    if (_gastos.isEmpty) {
      return _buildEmpty();
    }
    return RefreshIndicator(
      color: AppColors.primary,
      onRefresh: _load,
      child: ListView.builder(
        padding: const EdgeInsets.all(16),
        itemCount: _gastos.length,
        itemBuilder: (_, i) => _GastoCard(
          gasto: _gastos[i],
          onSubirComprobante: _gastos[i].isAprobada ? () => _subirComprobante(_gastos[i]) : null,
        ),
      ),
    );
  }

  Widget _buildError() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.wifi_off, size: 48, color: AppColors.grayBrown),
            const SizedBox(height: 12),
            Text(
              _error!,
              textAlign: TextAlign.center,
              style: GoogleFonts.inter(fontSize: 14, color: AppColors.grayBrown),
            ),
            const SizedBox(height: 16),
            GestureDetector(
              onTap: _load,
              child: Text(
                'Reintentar',
                style: GoogleFonts.montserrat(
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  color: AppColors.primary,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildEmpty() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.receipt_long_outlined,
                size: 56, color: AppColors.beige),
            const SizedBox(height: 14),
            Text(
              'No has registrado gastos',
              style: GoogleFonts.montserrat(
                fontSize: 15,
                fontWeight: FontWeight.w700,
                color: AppColors.grayBrown,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              'Toca el botón para crear tu primer gasto',
              style: GoogleFonts.inter(fontSize: 13, color: AppColors.grayBrown),
            ),
          ],
        ),
      ),
    );
  }
}

class _PendientesList extends StatefulWidget {
  const _PendientesList();
  @override
  State<_PendientesList> createState() => _PendientesListState();
}

class _PendientesListState extends State<_PendientesList> {
  List<SolicitudCompra> _gastos = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  Future<void> _load() async {
    final state = AppState.of(context);
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final gastos = await state.gastoService.getPendientes();
      if (!mounted) return;
      setState(() {
        _gastos = gastos;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = e.toString();
      });
    }
  }

  Future<void> _aprobar(SolicitudCompra gasto) async {
    final state = AppState.of(context);
    final logistico = state.logistico;
    if (logistico == null) return;
    try {
      await state.gastoService.aprobar(gasto.id, int.parse(logistico.id));
      await _load();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Error: $e'),
          backgroundColor: AppColors.primary,
        ),
      );
    }
  }

  Future<void> _rechazar(SolicitudCompra gasto) async {
    final notaCtrl = TextEditingController();
    final result = await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(
          'Rechazar gasto',
          style: GoogleFonts.montserrat(
            fontSize: 16,
            fontWeight: FontWeight.w700,
            color: AppColors.darkBrown,
          ),
        ),
        content: TextField(
          controller: notaCtrl,
          maxLines: 2,
          decoration: InputDecoration(
            hintText: 'Motivo del rechazo (opcional)',
            hintStyle: GoogleFonts.inter(color: AppColors.grayBrown),
            border: OutlineInputBorder(
              borderRadius: BorderRadius.circular(12),
              borderSide: const BorderSide(color: AppColors.beige),
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('Cancelar'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(ctx, notaCtrl.text),
            child: Text(
              'Rechazar',
              style: GoogleFonts.inter(
                color: AppColors.primary,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
        ],
      ),
    );
    if (result == null) return;
    try {
      final state = AppState.of(context);
      await state.gastoService.rechazar(gasto.id, nota: result.isNotEmpty ? result : null);
      await _load();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Error: $e'), backgroundColor: AppColors.primary),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return const Center(
        child: CircularProgressIndicator(
          valueColor: AlwaysStoppedAnimation(AppColors.primary),
        ),
      );
    }
    if (_error != null) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.wifi_off, size: 48, color: AppColors.grayBrown),
            const SizedBox(height: 12),
            Text(_error!,
                textAlign: TextAlign.center,
                style: GoogleFonts.inter(fontSize: 14, color: AppColors.grayBrown)),
            const SizedBox(height: 16),
            TextButton(onPressed: _load, child: const Text('Reintentar')),
          ],
        ),
      );
    }
    if (_gastos.isEmpty) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.check_circle_outline,
                size: 56, color: AppColors.beige),
            const SizedBox(height: 14),
            Text(
              'No hay gastos pendientes',
              style: GoogleFonts.montserrat(
                fontSize: 15,
                fontWeight: FontWeight.w700,
                color: AppColors.grayBrown,
              ),
            ),
          ],
        ),
      );
    }
    return RefreshIndicator(
      color: AppColors.primary,
      onRefresh: _load,
      child: ListView.builder(
        padding: const EdgeInsets.all(16),
        itemCount: _gastos.length,
        itemBuilder: (_, i) => _PendienteCard(
          gasto: _gastos[i],
          onAprobar: () => _aprobar(_gastos[i]),
          onRechazar: () => _rechazar(_gastos[i]),
        ),
      ),
    );
  }
}

class _GastoCard extends StatelessWidget {
  final SolicitudCompra gasto;
  final VoidCallback? onSubirComprobante;
  const _GastoCard({required this.gasto, this.onSubirComprobante});

  @override
  Widget build(BuildContext context) {
    final f = NumberFormat.currency(locale: 'es_CO', symbol: '\$', decimalDigits: 0);

    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.white,
        borderRadius: BorderRadius.circular(16),
        boxShadow: [
          BoxShadow(
            color: AppColors.darkBrown.withValues(alpha: 0.06),
            blurRadius: 12,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              _CategoriaIcon(categoria: gasto.categoria),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  gasto.motivo,
                  style: GoogleFonts.inter(
                    fontSize: 14,
                    fontWeight: FontWeight.w600,
                    color: AppColors.darkBrown,
                  ),
                ),
              ),
              _EstadoBadge(estado: gasto.estado),
            ],
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Text(
                f.format(gasto.monto),
                style: GoogleFonts.montserrat(
                  fontSize: 17,
                  fontWeight: FontWeight.w700,
                  color: AppColors.darkBrown,
                ),
              ),
              const Spacer(),
              Text(
                _formatFecha(gasto.createdAt),
                style: GoogleFonts.inter(fontSize: 11, color: AppColors.grayBrown),
              ),
            ],
          ),
          if (gasto.notaRechazo != null) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: AppColors.primary.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(10),
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Icon(Icons.info_outline, size: 16, color: AppColors.primary),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      gasto.notaRechazo!,
                      style: GoogleFonts.inter(fontSize: 12, color: AppColors.primary),
                    ),
                  ),
                ],
              ),
            ),
          ],
          if (gasto.isAprobada && gasto.comprobanteTransferenciaPresignedUrl == null) ...[
            const SizedBox(height: 12),
            Container(
              width: double.infinity,
              height: 42,
              decoration: BoxDecoration(
                color: AppColors.gold.withValues(alpha: 0.15),
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: AppColors.gold.withValues(alpha: 0.4)),
              ),
              child: Center(
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(Icons.upload_file, size: 18, color: AppColors.darkBrown),
                    const SizedBox(width: 8),
                    Text(
                      'Subir comprobante',
                      style: GoogleFonts.inter(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: AppColors.darkBrown,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }

  String _formatFecha(String? iso) {
    if (iso == null) return '';
    try {
      final dt = DateTime.parse(iso);
      final meses = [
        '', 'ene', 'feb', 'mar', 'abr', 'may', 'jun',
        'jul', 'ago', 'sep', 'oct', 'nov', 'dic',
      ];
      return '${dt.day} ${meses[dt.month]} ${dt.year}';
    } catch (_) {
      return iso;
    }
  }
}

class _PendienteCard extends StatelessWidget {
  final SolicitudCompra gasto;
  final VoidCallback onAprobar;
  final VoidCallback onRechazar;

  const _PendienteCard({
    required this.gasto,
    required this.onAprobar,
    required this.onRechazar,
  });

  @override
  Widget build(BuildContext context) {
    final f = NumberFormat.currency(locale: 'es_CO', symbol: '\$', decimalDigits: 0);

    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.white,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: AppColors.gold.withValues(alpha: 0.4)),
        boxShadow: [
          BoxShadow(
            color: AppColors.darkBrown.withValues(alpha: 0.06),
            blurRadius: 12,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 36,
                height: 36,
                decoration: BoxDecoration(
                  color: AppColors.darkBrown,
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Center(
                  child: Text(
                    gasto.personalNombre.split(' ').where((p) => p.isNotEmpty).map((p) => p[0]).take(2).join(),
                    style: GoogleFonts.montserrat(
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                      color: AppColors.white,
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      gasto.personalNombre,
                      style: GoogleFonts.inter(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: AppColors.darkBrown,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      gasto.motivo,
                      style: GoogleFonts.inter(fontSize: 12, color: AppColors.grayBrown),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ],
                ),
              ),
              _CategoriaIcon(categoria: gasto.categoria, small: true),
            ],
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Text(
                f.format(gasto.monto),
                style: GoogleFonts.montserrat(
                  fontSize: 18,
                  fontWeight: FontWeight.w700,
                  color: AppColors.darkBrown,
                ),
              ),
              const Spacer(),
              if (gasto.fotoPresignedUrl != null)
                GestureDetector(
                  onTap: () => _verFoto(context),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                    decoration: BoxDecoration(
                      color: AppColors.beige,
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.image, size: 14, color: AppColors.darkBrown),
                        const SizedBox(width: 4),
                        Text(
                          'Ver recibo',
                          style: GoogleFonts.inter(
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                            color: AppColors.darkBrown,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: GestureDetector(
                  onTap: onRechazar,
                  child: Container(
                    height: 42,
                    decoration: BoxDecoration(
                      border: Border.all(color: AppColors.primary.withValues(alpha: 0.3)),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Center(
                      child: Text(
                        'Rechazar',
                        style: GoogleFonts.inter(
                          fontSize: 13,
                          fontWeight: FontWeight.w600,
                          color: AppColors.primary,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                flex: 2,
                child: GestureDetector(
                  onTap: onAprobar,
                  child: Container(
                    height: 42,
                    decoration: BoxDecoration(
                      color: AppColors.green,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Center(
                      child: Text(
                        'Aprobar',
                        style: GoogleFonts.inter(
                          fontSize: 13,
                          fontWeight: FontWeight.w700,
                          color: AppColors.white,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  void _verFoto(BuildContext context) {
    if (gasto.fotoPresignedUrl == null) return;
    showDialog(
      context: context,
      builder: (_) => Dialog(
        backgroundColor: Colors.transparent,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(16),
              child: Image.network(
                gasto.fotoPresignedUrl!,
                fit: BoxFit.contain,
              ),
            ),
            const SizedBox(height: 12),
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: Text(
                'Cerrar',
                style: GoogleFonts.inter(
                  color: AppColors.white,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _CategoriaIcon extends StatelessWidget {
  final String categoria;
  final bool small;
  const _CategoriaIcon({required this.categoria, this.small = false});

  @override
  Widget build(BuildContext context) {
    IconData icon;
    Color color;

    switch (categoria) {
      case 'TRANSPORTE':
        icon = Icons.local_shipping;
        color = AppColors.green;
        break;
      case 'ALIMENTACION':
        icon = Icons.restaurant;
        color = AppColors.gold;
        break;
      case 'INSUMOS':
        icon = Icons.inventory;
        color = AppColors.primary;
        break;
      default:
        icon = Icons.more_horiz;
        color = AppColors.grayBrown;
    }

    final size = small ? 28.0 : 36.0;

    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.1),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Icon(icon, color: color, size: small ? 16 : 20),
    );
  }
}

class _EstadoBadge extends StatelessWidget {
  final String estado;
  const _EstadoBadge({required this.estado});

  @override
  Widget build(BuildContext context) {
    Color color;
    String label;
    switch (estado) {
      case 'PENDIENTE':
        color = AppColors.gold;
        label = 'Pendiente';
        break;
      case 'APROBADA':
        color = AppColors.green;
        label = 'Aprobada';
        break;
      case 'RECHAZADA':
        color = AppColors.primary;
        label = 'Rechazada';
        break;
      default:
        color = AppColors.grayBrown;
        label = estado;
    }

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Text(
        label,
        style: GoogleFonts.inter(
          fontSize: 11,
          fontWeight: FontWeight.w600,
          color: color,
        ),
      ),
    );
  }
}

class CrearGastoScreen extends StatefulWidget {
  const CrearGastoScreen({super.key});

  @override
  State<CrearGastoScreen> createState() => _CrearGastoScreenState();
}

class _CrearGastoScreenState extends State<CrearGastoScreen> {
  final _motivoCtrl = TextEditingController();
  final _montoCtrl = TextEditingController();
  String _categoria = 'TRANSPORTE';
  bool _loading = false;
  String? _error;

  final _categorias = {
    'TRANSPORTE': 'Transporte',
    'ALIMENTACION': 'Alimentación',
    'INSUMOS': 'Insumos',
    'OTROS': 'Otros',
  };

  @override
  void dispose() {
    _motivoCtrl.dispose();
    _montoCtrl.dispose();
    super.dispose();
  }

  Future<void> _crear() async {
    final motivo = _motivoCtrl.text.trim();
    final montoText = _montoCtrl.text.trim();

    if (motivo.isEmpty || montoText.isEmpty) {
      setState(() => _error = 'Completa todos los campos');
      return;
    }

    final monto = double.tryParse(montoText.replaceAll('.', '').replaceAll(',', ''));
    if (monto == null || monto <= 0) {
      setState(() => _error = 'Ingresa un monto válido');
      return;
    }

    setState(() {
      _loading = true;
      _error = null;
    });

    try {
      final state = AppState.of(context);
      final logistico = state.logistico;
      if (logistico == null) return;

      await state.gastoService.crearGasto(
        personalId: int.parse(logistico.id),
        motivo: motivo,
        monto: monto,
        categoria: _categoria,
      );

      if (!mounted) return;
      Navigator.of(context).pop(true);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = e.toString();
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.backgroundWarm,
      appBar: AppBar(
        backgroundColor: AppColors.primary,
        title: Text(
          'Registrar Gasto',
          style: GoogleFonts.montserrat(
            fontSize: 18,
            fontWeight: FontWeight.w700,
            color: AppColors.white,
          ),
        ),
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'CATEGORÍA',
              style: GoogleFonts.montserrat(
                fontSize: 11,
                fontWeight: FontWeight.w700,
                color: AppColors.darkBrown,
                letterSpacing: 1.2,
              ),
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: _categorias.entries.map((entry) {
                final selected = _categoria == entry.key;
                return GestureDetector(
                  onTap: () => setState(() => _categoria = entry.key),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                    decoration: BoxDecoration(
                      color: selected ? AppColors.primary : AppColors.white,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(
                        color: selected ? AppColors.primary : AppColors.beige,
                      ),
                    ),
                    child: Text(
                      entry.value,
                      style: GoogleFonts.inter(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: selected ? AppColors.white : AppColors.darkBrown,
                      ),
                    ),
                  ),
                );
              }).toList(),
            ),
            const SizedBox(height: 24),
            Text(
              'MOTIVO',
              style: GoogleFonts.montserrat(
                fontSize: 11,
                fontWeight: FontWeight.w700,
                color: AppColors.darkBrown,
                letterSpacing: 1.2,
              ),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _motivoCtrl,
              maxLines: 3,
              style: GoogleFonts.inter(fontSize: 14, color: AppColors.darkBrown),
              decoration: InputDecoration(
                hintText: 'Describe el gasto',
                hintStyle: GoogleFonts.inter(color: AppColors.grayBrown),
                filled: true,
                fillColor: AppColors.white,
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.beige),
                ),
                enabledBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.beige),
                ),
                focusedBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.primary),
                ),
              ),
            ),
            const SizedBox(height: 20),
            Text(
              'MONTO',
              style: GoogleFonts.montserrat(
                fontSize: 11,
                fontWeight: FontWeight.w700,
                color: AppColors.darkBrown,
                letterSpacing: 1.2,
              ),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _montoCtrl,
              keyboardType: TextInputType.number,
              inputFormatters: [_MilesSeparatorFormatter()],
              style: GoogleFonts.inter(fontSize: 14, color: AppColors.darkBrown),
              decoration: InputDecoration(
                hintText: '\$ 0',
                hintStyle: GoogleFonts.inter(color: AppColors.grayBrown),
                prefixIcon: const Padding(
                  padding: EdgeInsets.only(left: 16, right: 8, top: 14),
                  child: Text('\$',
                      style: TextStyle(
                          fontSize: 18,
                          fontWeight: FontWeight.w700,
                          color: AppColors.darkBrown)),
                ),
                filled: true,
                fillColor: AppColors.white,
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.beige),
                ),
                enabledBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.beige),
                ),
                focusedBorder: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: const BorderSide(color: AppColors.primary),
                ),
              ),
            ),
            if (_error != null) ...[
              const SizedBox(height: 16),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: AppColors.primary.withValues(alpha: 0.08),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Text(
                  _error!,
                  style: GoogleFonts.inter(fontSize: 13, color: AppColors.primary),
                ),
              ),
            ],
            const SizedBox(height: 32),
            SizedBox(
              width: double.infinity,
              height: 52,
              child: ElevatedButton(
                onPressed: _loading ? null : _crear,
                style: ElevatedButton.styleFrom(
                  backgroundColor: AppColors.primary,
                  foregroundColor: AppColors.white,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                  ),
                ),
                child: _loading
                    ? const SizedBox(
                        width: 22,
                        height: 22,
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          valueColor: AlwaysStoppedAnimation(AppColors.white),
                        ),
                      )
                    : Text(
                        'Registrar Gasto',
                        style: GoogleFonts.montserrat(
                          fontSize: 15,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
