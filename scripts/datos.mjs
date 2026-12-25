// Reserva citas inventadas para ver la agenda con vida: node scripts/datos.mjs
import { readFileSync } from "node:fs";

const clave = readFileSync(new URL("../.env", import.meta.url), "utf8").match(/^DEMO_CLAVE=(.*)$/m)[1].trim();
const AGENDA = "http://localhost:9180/api";

async function entrar(username) {
  const r = await fetch("http://localhost:9181/realms/turnosalud/protocol/openid-connect/token", {
    method: "POST", body: new URLSearchParams({ grant_type: "password", client_id: "web", username, password: clave }) });
  if (!r.ok) throw new Error(`Keycloak respondió ${r.status}`);
  return (await r.json()).access_token;
}
async function pedir(token, url, method = "GET", cuerpo) {
  const r = await fetch(url, { method, body: cuerpo && JSON.stringify(cuerpo),
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` } });
  return { ok: r.ok, datos: await r.json().catch(() => null) };
}

const [ana, luis] = [await entrar("ana"), await entrar("luis")];
for (const [token, nombre] of [[ana, "Ana"], [luis, "Luis"]]) {
  await pedir(token, "http://localhost:9182/api/pacientes/yo", "PUT", { nombre, correo: `${nombre.toLowerCase()}@ejemplo.test` });
}
const medicos = (await pedir(ana, `${AGENDA}/medicos`)).datos;
let citas = 0;
for (let d = 1; d <= 8; d++) {
  const dia = new Date(Date.now() + d * 864e5).toISOString().slice(0, 10);
  // Luis toma varios turnos repartidos: nadie puede estar en dos citas a la vez
  for (let i = d % 3; i < 20; i += 2 + ((i + d) % 2)) {
    const medicoId = medicos[(i + d) % medicos.length].id;
    const inicio = new Date(Date.parse(`${dia}T08:00:00-05:00`) + i * 18e5).toISOString();
    citas += (await pedir(luis, `${AGENDA}/citas`, "POST", { medicoId, inicio })).ok;
  }
}
for (const [d, hora, m] of [[3, "10:30", 2], [6, "16:00", 1]]) {
  const dia = new Date(Date.now() + d * 864e5).toISOString().slice(0, 10);
  citas += (await pedir(ana, `${AGENDA}/citas`, "POST", { medicoId: medicos[m].id, inicio: `${dia}T${hora}:00-05:00` })).ok;
}
console.log(`${citas} citas listas en http://localhost:9180`);
