#!/usr/bin/env node
// Prueba del modo "HTTP Listening" del lector Hikvision: recibe lo que el lector envía y lo muestra.
// No guarda fotos (solo informa su tamaño). Los JSON recibidos se guardan en ./eventos-recibidos/ para analizarlos.
//
//   node deploy/lector/escuchar-eventos.mjs            (puerto 9200)
//   PUERTO=9300 node deploy/lector/escuchar-eventos.mjs
import http from "node:http";
import fs from "node:fs";
import path from "node:path";

const PUERTO = Number(process.env.PUERTO || 9200);
const CARPETA = path.join(path.dirname(new URL(import.meta.url).pathname), "eventos-recibidos");
fs.mkdirSync(CARPETA, { recursive: true });
let contador = 0;

/** Separa un cuerpo multipart en partes { cabeceras, cuerpo(Buffer) }. */
function partesMultipart(cuerpo, contentType) {
  const m = /boundary="?([^";]+)"?/i.exec(contentType || "");
  if (!m) return null;
  const separador = Buffer.from("--" + m[1]);
  const partes = [];
  let inicio = cuerpo.indexOf(separador);
  while (inicio !== -1) {
    const siguiente = cuerpo.indexOf(separador, inicio + separador.length);
    if (siguiente === -1) break;
    const bloque = cuerpo.subarray(inicio + separador.length, siguiente);
    const finCab = bloque.indexOf("\r\n\r\n");
    if (finCab !== -1) {
      const cabeceras = bloque.subarray(0, finCab).toString("utf8").trim();
      let datos = bloque.subarray(finCab + 4);
      if (datos.subarray(-2).toString() === "\r\n") datos = datos.subarray(0, -2);
      partes.push({ cabeceras, cuerpo: datos });
    }
    inicio = siguiente;
  }
  return partes;
}

/** Resumen corto de un evento JSON del lector. */
function resumen(json) {
  const ace = json.AccessControllerEvent || {};
  return {
    tipo: json.eventType,
    fecha: json.dateTime,
    major: ace.majorEventType,
    minor: ace.subEventType,
    empleado: ace.employeeNoString ?? ace.employeeNo,
    verificacion: ace.currentVerifyMode,
    atributo: ace.attendanceStatus,
    puerta: ace.doorNo,
    fotos: ace.picturesNumber,
  };
}

function procesarJson(texto, origen) {
  try {
    const json = JSON.parse(texto);
    const n = ++contador;
    fs.writeFileSync(path.join(CARPETA, `evento-${String(n).padStart(3, "0")}.json`), JSON.stringify(json, null, 2));
    console.log(`  [${origen}] evento #${n}`, resumen(json));
  } catch {
    console.log(`  [${origen}] texto no JSON (${texto.length} bytes):`, texto.slice(0, 300).replace(/\s+/g, " "));
  }
}

/** Muestra un XML del lector: lo guarda y enseña sus etiquetas principales. */
function mostrarXml(texto, origen) {
  const n = ++contador;
  fs.writeFileSync(path.join(CARPETA, `evento-${String(n).padStart(3, "0")}.xml`), texto);
  const campo = (et) => (new RegExp(`<${et}>([^<]*)</${et}>`).exec(texto) || [])[1];
  console.log(`  [${origen}] evento XML #${n}`, {
    tipo: campo("eventType"), estado: campo("eventState"), fecha: campo("dateTime"),
    major: campo("majorEventType"), minor: campo("subEventType"), empleado: campo("employeeNoString"),
  });
}

http
  .createServer((req, res) => {
    const trozos = [];
    req.on("data", (t) => trozos.push(t));
    req.on("end", () => {
      const cuerpo = Buffer.concat(trozos);
      const tipo = req.headers["content-type"] || "(sin content-type)";
      console.log(`\n${new Date().toLocaleTimeString()} ${req.method} ${req.url} desde ${req.socket.remoteAddress} · ${tipo} · ${cuerpo.length} bytes`);

      const partes = partesMultipart(cuerpo, tipo);
      if (partes) {
        for (const p of partes) {
          const cab = p.cabeceras.replace(/\r?\n/g, " | ");
          if (/json/i.test(cab) || p.cuerpo.subarray(0, 1).toString() === "{") procesarJson(p.cuerpo.toString("utf8"), "multipart");
          else if (/xml/i.test(cab) || p.cuerpo.subarray(0, 1).toString() === "<") mostrarXml(p.cuerpo.toString("utf8"), "multipart");
          else if (/image|jpeg/i.test(cab)) console.log(`  [multipart] imagen de ${p.cuerpo.length} bytes (no se guarda) · ${cab}`);
          else console.log(`  [multipart] parte de ${p.cuerpo.length} bytes · ${cab}`);
        }
      } else if (/json/i.test(tipo) || cuerpo.subarray(0, 1).toString() === "{") {
        procesarJson(cuerpo.toString("utf8"), "json");
      } else if (/xml/i.test(tipo) || cuerpo.subarray(0, 1).toString() === "<") {
        mostrarXml(cuerpo.toString("utf8"), "xml");
      } else {
        console.log("  cuerpo:", cuerpo.toString("utf8").slice(0, 500).replace(/\s+/g, " "));
      }
      // El lector espera una respuesta rápida; si no la recibe, reintenta.
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end('{"statusCode":1,"statusString":"OK"}');
    });
  })
  .listen(PUERTO, "0.0.0.0", () => console.log(`Escuchando eventos del lector en el puerto ${PUERTO} · JSON en ${CARPETA}`));
