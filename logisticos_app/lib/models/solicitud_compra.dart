class SolicitudCompra {
  final int id;
  final int personalId;
  final String personalNombre;
  final String motivo;
  final double monto;
  final String categoria;
  final String? fotoPresignedUrl;
  final String estado;
  final int? aprobadorId;
  final String? aprobadorNombre;
  final String? fechaAprobacion;
  final String? comprobanteTransferenciaPresignedUrl;
  final String? fechaTransferencia;
  final String? notaRechazo;
  final String? createdAt;

  const SolicitudCompra({
    required this.id,
    required this.personalId,
    required this.personalNombre,
    required this.motivo,
    required this.monto,
    required this.categoria,
    this.fotoPresignedUrl,
    required this.estado,
    this.aprobadorId,
    this.aprobadorNombre,
    this.fechaAprobacion,
    this.comprobanteTransferenciaPresignedUrl,
    this.fechaTransferencia,
    this.notaRechazo,
    this.createdAt,
  });

  bool get isPendiente => estado == 'PENDIENTE';
  bool get isAprobada => estado == 'APROBADA';
  bool get isRechazada => estado == 'RECHAZADA';

  factory SolicitudCompra.fromJson(Map<String, dynamic> json) {
    return SolicitudCompra(
      id: json['id'] as int,
      personalId: json['personalId'] as int,
      personalNombre: json['personalNombre'] as String,
      motivo: json['motivo'] as String,
      monto: (json['monto'] as num).toDouble(),
      categoria: json['categoria'] as String,
      fotoPresignedUrl: json['fotoPresignedUrl'] as String?,
      estado: json['estado'] as String,
      aprobadorId: json['aprobadorId'] as int?,
      aprobadorNombre: json['aprobadorNombre'] as String?,
      fechaAprobacion: json['fechaAprobacion'] as String?,
      comprobanteTransferenciaPresignedUrl: json['comprobanteTransferenciaPresignedUrl'] as String?,
      fechaTransferencia: json['fechaTransferencia'] as String?,
      notaRechazo: json['notaRechazo'] as String?,
      createdAt: json['createdAt'] as String?,
    );
  }
}
