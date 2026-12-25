// Dos pacientes se pelean por el mismo turno: node scripts/demo.mjs
import { readFileSync } from "node:fs";

const env = Object.fromEntries(readFileSync(new URL("../.env", import.meta.url), "utf8")
  .split(/\r?\n/).filter((l) => /^\w+=/.test(l)).map((l) => [l.slice(0, l.indexOf("=")), l.slice(l.indexOf("=") + 1)]));
const AGENDA = "http://localhost:9180/api";
const PACIENTES = "http://localhost:9182/api/pacientes";
const CORREO = "http://localhost:9190/api/v1/messages";
const esperar = (ms) => new Promise((listo) => setTimeout(listo, ms));

async function entrar(username) {
  const r = await fetch("http://localhost:9181/realms/turnosalud/protocol/openid-connect/token", {
    method: "POST", body: new URLSearchParams({ grant_type: "password", client_id: "web", username, password: env.DEMO_CLAVE }) });
  if (!r.ok) throw new Error(`Keycloak respondió ${r.status}`);
  return (await r.json()).access_token;
}
async function pedir(token, url, method = "GET", cuerpo) {
  const r = await fetch(url, { method, body: cuerpo && JSON.stringify(cuerpo),
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` } });
  return { estado: r.status, datos: await r.json().catch(() => null) };
}
function comprobar(nombre, real, esperado) {
  const bien = real === esperado;
  console.log(`${bien ? "bien" : "MAL "}  ${nombre}: ${real}`);
  if (!bien) process.exitCode = 1;
}

const [ana, luis] = [await entrar("ana"), await entrar("luis")];
await pedir(ana, `${PACIENTES}/yo`, "PUT", { nombre: "Ana", correo: "ana@ejemplo.test" });
await pedir(luis, `${PACIENTES}/yo`, "PUT", { nombre: "Luis", correo: "luis@ejemplo.test" });
const correosAntes = (await (await fetch(CORREO)).json()).total;

const medico = (await pedir(ana, `${AGENDA}/medicos`)).datos[0];
let turnos = [];
for (let d = 3; !turnos.length; d++) { // el domingo no hay turnos
  const dia = new Date(Date.now() + d * 864e5).toISOString().slice(0, 10);
  turnos = (await pedir(ana, `${AGENDA}/medicos/${medico.id}/turnos?dia=${dia}`)).datos;
}
const reserva = { medicoId: medico.id, inicio: turnos[0] };
const intentos = await Promise.all([ana, luis].map((t) => pedir(t, `${AGENDA}/citas`, "POST", reserva)));
comprobar("El mismo turno a la vez", intentos.map((i) => i.estado).sort().join(" y "), "201 y 409");

const gano = intentos[0].estado === 201 ? [ana, luis] : [luis, ana];
const cita = intentos.find((i) => i.estado === 201).datos;
comprobar("Cancelar la cita de otra persona", (await pedir(gano[1], `${AGENDA}/citas/${cita.id}`, "DELETE")).estado, 404);
comprobar("Cancelar la propia", (await pedir(gano[0], `${AGENDA}/citas/${cita.id}`, "DELETE")).datos.estado, "CANCELADA");
comprobar("Una persona no lee contactos ajenos", (await pedir(ana, `${PACIENTES}/${cita.pacienteId}/contacto`)).estado, 403);

let correos = 0;
for (let i = 0; i < 60 && correos < 2; i++) {
  await esperar(500);
  correos = (await (await fetch(CORREO)).json()).total - correosAntes;
}
comprobar("Correos enviados (reserva y cancelación)", correos, 2);
await pedir(ana, `${AGENDA}/citas`, "POST", reserva);
