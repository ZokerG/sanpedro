import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:logisticos_app/models/marca.dart';
import 'package:logisticos_app/services/api_client.dart';
import 'package:logisticos_app/services/marca_service.dart';
import 'package:shared_preferences/shared_preferences.dart';

Future<SharedPreferences> _prefsVacias() async {
  SharedPreferences.setMockInitialValues({});
  return SharedPreferences.getInstance();
}

void main() {
  test('lee el color hexadecimal del servidor', () {
    final m = Marca.fromJson({'nombreComercial': 'Alpha Digital', 'colorPrimario': '#1623D4', 'logoVersion': 7});
    expect(m.colorPrimario, const Color(0xFF1623D4));
    expect(m.logoVersion, 7);
  });

  test('un color inválido usa el de por defecto', () {
    expect(Marca.fromJson({'nombreComercial': 'X', 'colorPrimario': 'azul'}).colorPrimario, Marca.defecto.colorPrimario);
  });

  test('sin red y sin marca guardada arranca con la de por defecto', () async {
    final api = ApiClient(client: MockClient((_) async => throw const SocketException('sin red')));
    final s = MarcaService(api, prefs: await _prefsVacias(), carpeta: Directory.systemTemp.createTempSync());
    final g = await s.guardada();
    expect(g.nombreComercial, 'Alpha Digital');
    expect(await s.actualizar(g), isNull);
  });

  test('guarda la marca nueva y la recupera en el siguiente arranque', () async {
    final prefs = await _prefsVacias();
    final carpeta = Directory.systemTemp.createTempSync();
    final api = ApiClient(client: MockClient((r) async => r.url.path.endsWith('/logo')
        ? http.Response.bytes([1, 2, 3], 200)
        : http.Response('{"nombreComercial":"Petro Sur","colorPrimario":"#0F766E","logoVersion":3}', 200)));
    final s = MarcaService(api, prefs: prefs, carpeta: carpeta);
    final nueva = await s.actualizar(await s.guardada());
    expect(nueva!.nombreComercial, 'Petro Sur');
    expect(File(nueva.logoRuta!).readAsBytesSync(), [1, 2, 3]);
    final otra = MarcaService(api, prefs: prefs, carpeta: carpeta);
    final g = await otra.guardada();
    expect(g.nombreComercial, 'Petro Sur');
    expect(g.colorPrimario, const Color(0xFF0F766E));
  });

  test('no vuelve a descargar el logo si logoVersion no cambió', () async {
    var pedidosLogo = 0;
    final api = ApiClient(client: MockClient((r) async {
      if (r.url.path.endsWith('/logo')) {
        pedidosLogo++;
        return http.Response.bytes([1, 2, 3], 200);
      }
      return http.Response('{"nombreComercial":"Alpha Digital","colorPrimario":"#1623D4","logoVersion":5}', 200);
    }));
    final s = MarcaService(api, prefs: await _prefsVacias(), carpeta: Directory.systemTemp.createTempSync());
    final m1 = await s.actualizar(await s.guardada());
    await s.actualizar(m1!);
    expect(pedidosLogo, 1);
  });
}
