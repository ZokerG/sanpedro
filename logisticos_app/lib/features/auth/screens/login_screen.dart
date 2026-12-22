import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_text_styles.dart';
import '../../../core/theme/tokens.dart';
import '../../../core/widgets/boton_principal.dart';
import '../../../core/widgets/brand_logo.dart';
import '../../../core/widgets/campo_texto.dart';
import '../../../core/widgets/hoja.dart';
import '../../../core/widgets/movimiento.dart';
import '../../../core/widgets/ruta_app.dart';
import '../../../services/api_client.dart';
import '../../../state/app_state.dart';
import '../../plantas/mis_plantas_screen.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _form = GlobalKey<FormState>();
  final _correo = TextEditingController();
  final _clave = TextEditingController();
  final _focoCorreo = FocusNode();
  final _focoClave = FocusNode();

  bool _cargando = false;
  bool _ocultarClave = true;
  String? _errorServidor;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _recordarCorreo());
  }

  Future<void> _recordarCorreo() async {
    final ultimo = await AppState.of(context).authService.ultimoCorreo();
    if (!mounted) return;
    if (ultimo != null && ultimo.isNotEmpty && _correo.text.isEmpty) {
      _correo.text = ultimo;
      _focoClave.requestFocus();
    }
  }

  @override
  void dispose() {
    _correo.dispose();
    _clave.dispose();
    _focoCorreo.dispose();
    _focoClave.dispose();
    super.dispose();
  }

  Future<void> _ingresar() async {
    setState(() => _errorServidor = null);
    if (!(_form.currentState?.validate() ?? false)) return;
    FocusScope.of(context).unfocus();
    setState(() => _cargando = true);
    try {
      final state = AppState.of(context);
      final encargada = await state.authService.login(_correo.text.trim(), _clave.text);
      TextInput.finishAutofillContext();
      state.iniciarSesion(encargada);
      if (!mounted) return;
      Navigator.of(context).pushReplacement(rutaApp(const MisPlantasScreen()));
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _cargando = false;
        _errorServidor = e.message;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _cargando = false;
        _errorServidor = 'No se pudo conectar. Revisa tu conexión e inténtalo de nuevo.';
      });
    }
  }

  void _olvideClave() {
    mostrarHoja<void>(
      context,
      titulo: '¿Olvidaste tu contraseña?',
      cuerpo: (_) => Text(
        'Pídele al administrador del panel que te asigne una nueva. Luego podrás cambiarla desde la app.',
        style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario, fontSize: 15),
      ),
      acciones: [Builder(builder: (c) => ElevatedButton(onPressed: () => Navigator.of(c).pop(), child: const Text('Entendido')))],
    );
  }

  @override
  Widget build(BuildContext context) {
    final marca = AppState.maybeOf(context)?.marca;
    var i = 0;
    return Scaffold(
      backgroundColor: AppColors.superficie,
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.symmetric(horizontal: AppTokens.s24, vertical: AppTokens.s32),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Form(
                key: _form,
                child: AutofillGroup(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      const Center(child: BrandLogo(alto: 96, conNombre: false)).entrada(context, indice: i++),
                      const SizedBox(height: AppTokens.s24),
                      Text('Hola de nuevo', style: AppTextStyles.titulo.copyWith(fontSize: 32), textAlign: TextAlign.center)
                          .entrada(context, indice: i++),
                      const SizedBox(height: AppTokens.s4),
                      Text(
                        'Ingresa para registrar la asistencia${marca != null ? ' en ${marca.nombreComercial}' : ''}.',
                        style: AppTextStyles.cuerpo.copyWith(color: AppColors.textoSecundario),
                        textAlign: TextAlign.center,
                      ).entrada(context, indice: i++),
                      const SizedBox(height: AppTokens.s32),
                      CampoTexto(
                        key: const Key('campo-correo'),
                        etiqueta: 'Correo',
                        controller: _correo,
                        focusNode: _focoCorreo,
                        hint: 'tu@correo.com',
                        teclado: TextInputType.emailAddress,
                        accion: TextInputAction.next,
                        autofillHints: const [AutofillHints.email, AutofillHints.username],
                        alEnviar: (_) => _focoClave.requestFocus(),
                        validator: (v) => (v ?? '').trim().isEmpty ? 'Escribe tu correo' : null,
                      ).entrada(context, indice: i++),
                      const SizedBox(height: AppTokens.s16),
                      CampoTexto(
                        key: const Key('campo-clave'),
                        etiqueta: 'Contraseña',
                        controller: _clave,
                        focusNode: _focoClave,
                        oculto: _ocultarClave,
                        accion: TextInputAction.done,
                        autofillHints: const [AutofillHints.password],
                        alEnviar: (_) => _ingresar(),
                        alCambiar: (_) {
                          if (_errorServidor != null) setState(() => _errorServidor = null);
                        },
                        validator: (v) => (v ?? '').isEmpty ? 'Escribe tu contraseña' : null,
                        errorTexto: _errorServidor,
                        sufijo: IconButton(
                          key: const Key('ver-clave'),
                          tooltip: _ocultarClave ? 'Mostrar contraseña' : 'Ocultar contraseña',
                          icon: Icon(_ocultarClave ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                              color: AppColors.textoSecundario),
                          onPressed: () => setState(() => _ocultarClave = !_ocultarClave),
                        ),
                      ).entrada(context, indice: i++),
                      Align(
                        alignment: Alignment.centerRight,
                        child: TextButton(onPressed: _olvideClave, child: const Text('¿Olvidaste tu contraseña?')),
                      ),
                      const SizedBox(height: AppTokens.s8),
                      BotonPrincipal(texto: 'Ingresar', cargando: _cargando, alPresionar: _ingresar)
                          .entrada(context, indice: i++),
                      if (marca != null) ...[
                        const SizedBox(height: AppTokens.s32),
                        Text(marca.nombreComercial, style: AppTextStyles.etiqueta, textAlign: TextAlign.center),
                      ],
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
