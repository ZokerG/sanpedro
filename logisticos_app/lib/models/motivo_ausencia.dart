/// Por qué un trabajador no vino. Con [otro], el detalle es obligatorio (máximo 100 caracteres).
enum MotivoAusencia {
  injustificada('INJUSTIFICADA', 'Falta injustificada'),
  incapacidad('INCAPACIDAD', 'Incapacidad médica'),
  permiso('PERMISO', 'Permiso'),
  vacaciones('VACACIONES', 'Vacaciones'),
  calamidad('CALAMIDAD', 'Calamidad doméstica'),
  licencia('LICENCIA', 'Licencia'),
  otro('OTRO', 'Otro');

  final String codigo;
  final String etiqueta;
  const MotivoAusencia(this.codigo, this.etiqueta);

  static const int maxDetalle = 100;

  static MotivoAusencia? deCodigo(String? codigo) {
    for (final m in values) {
      if (m.codigo == codigo) return m;
    }
    return null;
  }
}
