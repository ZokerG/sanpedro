import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/core/theme/app_theme.dart';
import 'package:logisticos_app/features/auth/screens/login_screen.dart';
import 'package:logisticos_app/state/app_state.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'support/fuentes.dart';

Widget _app(Widget w) {
  final controller = AppStateController();
  return AppState(
    controller: controller,
    child: MaterialApp(theme: AppTheme.light, navigatorKey: controller.navigatorKey, home: w),
  );
}

EditableText _clave(WidgetTester t) => t.widget<EditableText>(
    find.descendant(of: find.byKey(const Key('campo-clave')), matching: find.byType(EditableText)));

void main() {
  testWidgets('recuerda el último correo y pone el foco en la contraseña', (t) => sinErroresDeFuentes(() async {
        SharedPreferences.setMockInitialValues({'ultimo_correo': 'ana@alpha.com'});
        await t.pumpWidget(_app(const LoginScreen()));
        await t.pumpAndSettle();
        expect(find.text('ana@alpha.com'), findsOneWidget);
        expect(_clave(t).focusNode.hasFocus, isTrue);
      }));

  testWidgets('sin datos muestra el error junto al campo, sin ventana', (t) => sinErroresDeFuentes(() async {
        SharedPreferences.setMockInitialValues({});
        await t.pumpWidget(_app(const LoginScreen()));
        await t.pumpAndSettle();
        await t.tap(find.text('Ingresar'));
        await t.pumpAndSettle();
        expect(find.text('Escribe tu correo'), findsOneWidget);
        expect(find.text('Escribe tu contraseña'), findsOneWidget);
        expect(find.byType(Dialog), findsNothing);
      }));

  testWidgets('el ojo muestra y oculta la contraseña', (t) => sinErroresDeFuentes(() async {
        SharedPreferences.setMockInitialValues({});
        await t.pumpWidget(_app(const LoginScreen()));
        await t.pumpAndSettle();
        expect(_clave(t).obscureText, isTrue);
        await t.tap(find.byKey(const Key('ver-clave')));
        await t.pump();
        expect(_clave(t).obscureText, isFalse);
      }));
}
