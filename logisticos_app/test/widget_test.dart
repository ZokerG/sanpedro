import 'package:flutter_test/flutter_test.dart';
import 'package:logisticos_app/features/auth/screens/login_screen.dart';
import 'package:logisticos_app/main.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'support/fuentes.dart';

void main() {
  testWidgets('sin sesión guardada, la app arranca y llega al login', (tester) => sinErroresDeFuentes(() async {
        SharedPreferences.setMockInitialValues({});
        await tester.pumpWidget(const LogisticosApp());
        await tester.pump(const Duration(seconds: 3));
        await tester.pumpAndSettle();
        expect(find.byType(LoginScreen), findsOneWidget);
      }));
}
