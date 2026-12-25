const $ = (id) => document.getElementById(id);
const KEYCLOAK = `${location.protocol}//${location.hostname}:9181/realms/turnosalud/protocol/openid-connect`;
const INICIO = `${location.origin}/`;
const COLORES = ["#0b6bcb", "#0f7f6c", "#a1476f", "#8a5a12", "#5b57a8"];
const lima = (opciones) => new Intl.DateTimeFormat("es-PE", { timeZone: "America/Lima", ...opciones });
const hora = lima({ hour: "numeric", minute: "2-digit" });
const largo = lima({ weekday: "long", day: "numeric", month: "long" });
const clave = lima({ year: "numeric", month: "2-digit", day: "2-digit" });

let token = null; // solo en memoria: al recargar, Keycloak recuerda la sesión
let medicos = [];
let medico = null;
let dia = null;
let turno = null;

function elemento(tag, texto, clase) {
  const e = document.createElement(tag);
  if (texto) e.textContent = texto; // textContent y no innerHTML: el contenido viene de fuera
  if (clase) e.className = clase;
  return e;
}

/* ---------- Sesión: OpenID Connect con código de autorización y PKCE ---------- */

const base64url = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const azar = () => base64url(crypto.getRandomValues(new Uint8Array(32)));

async function entrar(silencioso = false) {
  const verificador = azar();
  const estado = azar();
  sessionStorage.setItem("pkce", JSON.stringify({ verificador, estado }));
  const reto = base64url(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(verificador))));
  location.assign(`${KEYCLOAK}/auth?${new URLSearchParams({
    client_id: "web", response_type: "code", scope: "openid", redirect_uri: INICIO, state: estado,
    code_challenge: reto, code_challenge_method: "S256", ...(silencioso && { prompt: "none" }) })}`);
}

/** Al volver de Keycloak cambia el código por el token. Devuelve si hay sesión. */
async function volver() {
  const p = new URLSearchParams(location.search);
  const guardado = JSON.parse(sessionStorage.getItem("pkce") ?? "null");
  sessionStorage.removeItem("pkce");
  if (p.size) history.replaceState(null, "", INICIO);
  if (!p.has("code") || !guardado || p.get("state") !== guardado.estado) return false;
  const r = await fetch(`${KEYCLOAK}/token`, { method: "POST", body: new URLSearchParams({
    grant_type: "authorization_code", client_id: "web", code: p.get("code"), redirect_uri: INICIO, code_verifier: guardado.verificador }) });
  if (!r.ok) return false;
  const datos = await r.json();
  token = datos.access_token;
  sessionStorage.setItem("sesion", datos.id_token); // solo sirve para cerrar la sesión
  const cuerpo = datos.id_token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
  const quien = JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(cuerpo), (c) => c.charCodeAt(0))));
  $("saludo").textContent = `Hola, ${quien.given_name ?? quien.preferred_username}. ¿Cuándo te atendemos?`;
  $("persona").textContent = quien.name ?? quien.preferred_username;
  return true;
}

async function pedir(ruta, method = "GET", cuerpo) {
  const r = await fetch(`api/${ruta}`, { method, body: cuerpo && JSON.stringify(cuerpo),
    headers: { "content-type": "application/json", authorization: `Bearer ${token}` } });
  if (r.status === 401) {
    entrar(true); // el token venció; si la sesión sigue viva, vuelve sin preguntar
    return new Promise(() => {});
  }
  if (!r.ok) throw new Error((await r.json().catch(() => ({}))).detail ?? "No se pudo completar");
  return r.json();
}

/* ---------- Pantalla ---------- */

const iso = (fecha) => { // aaaa-mm-dd en hora de Lima
  const p = Object.fromEntries(clave.formatToParts(fecha).map((x) => [x.type, x.value]));
  return `${p.year}-${p.month}-${p.day}`;
};
const iniciales = (nombre) => nombre.replace(/^(Dra?\.)\s*/, "").split(" ").slice(0, 2).map((x) => x[0]).join("");
const opcion = (activa, alElegir) => {
  const b = elemento("button");
  b.type = "button";
  b.setAttribute("aria-pressed", activa);
  b.onclick = alElegir;
  return b;
};

function pintarMedicos() {
  $("medicos").replaceChildren(...medicos.map((m, i) => {
    const b = opcion(m.id === medico.id, () => { medico = m; turno = null; pintarMedicos(); cargarHoras(); });
    const cara = elemento("span", iniciales(m.nombre), "cara");
    cara.style.setProperty("--c", COLORES[i % COLORES.length]);
    const texto = elemento("span");
    texto.append(elemento("strong", m.nombre), elemento("small", m.especialidad));
    b.append(cara, texto);
    return b;
  }));
}

function pintarDias() {
  const proximos = [];
  for (let d = 1; proximos.length < 7; d++) {
    const fecha = new Date(Date.now() + d * 864e5);
    if (lima({ weekday: "short" }).format(fecha).startsWith("dom")) continue; // el domingo no se atiende
    proximos.push(fecha);
  }
  dia ??= iso(proximos[0]);
  $("dias").replaceChildren(...proximos.map((fecha) => {
    const b = opcion(iso(fecha) === dia, () => { dia = iso(fecha); turno = null; pintarDias(); cargarHoras(); });
    b.setAttribute("aria-label", largo.format(fecha));
    b.append(elemento("span", lima({ weekday: "short" }).format(fecha)), elemento("strong", lima({ day: "numeric" }).format(fecha)),
      elemento("span", lima({ month: "short" }).format(fecha)));
    return b;
  }));
}

async function cargarHoras() {
  pintarResumen();
  const pedido = `${medico.id}|${dia}`;
  const libres = new Set((await pedir(`medicos/${medico.id}/turnos?dia=${dia}`)).map((t) => Date.parse(t)));
  if (pedido !== `${medico.id}|${dia}`) return; // ya eligió otra cosa
  const pintar = () => $("horas").replaceChildren(...Array.from({ length: 20 }, (_, i) => {
    const t = Date.parse(`${dia}T08:00:00-05:00`) + i * 18e5;
    const b = opcion(t === turno, () => { turno = t; pintar(); pintarResumen(); });
    b.textContent = hora.format(t);
    b.disabled = !libres.has(t);
    if (b.disabled) b.title = "Ocupado";
    return b;
  }));
  pintar();
}

function pintarResumen(aviso = "") {
  const caja = $("resumen");
  const nota = elemento("p", aviso, "aviso");
  nota.setAttribute("role", "alert");
  if (!turno) {
    caja.replaceChildren(elemento("p", "Tu cita"), elemento("p", "Elige una hora libre", "cuando"), nota);
    return;
  }
  const b = elemento("button", "Reservar cita", "fuerte");
  b.type = "button";
  b.onclick = async () => {
    b.disabled = true;
    try {
      await pedir("citas", "POST", { medicoId: medico.id, inicio: new Date(turno).toISOString() });
      turno = null;
      await Promise.all([cargarHoras(), cargarCitas()]);
      pintarResumen("Listo, tu cita quedó reservada.");
    } catch (e) { // otra persona la tomó antes
      turno = null;
      await cargarHoras();
      pintarResumen(e.message);
    }
  };
  caja.replaceChildren(elemento("p", "Tu cita"), elemento("p", `${largo.format(turno)}, ${hora.format(turno)}`, "cuando"),
    elemento("p", medico.nombre), elemento("p", medico.especialidad), b, nota);
}

async function cargarCitas() {
  const citas = (await pedir("citas")).filter((c) => c.estado === "RESERVADA" && Date.parse(c.fin) > Date.now())
    .sort((a, b) => Date.parse(a.inicio) - Date.parse(b.inicio));
  $("citas").replaceChildren(...citas.map((c) => {
    const inicio = new Date(c.inicio);
    const m = medicos.find((x) => x.id === c.medicoId);
    const fecha = elemento("span", "", "fecha");
    fecha.append(elemento("b", lima({ day: "numeric" }).format(inicio)), lima({ month: "short" }).format(inicio));
    const texto = elemento("span", m?.nombre);
    texto.append(elemento("small", `${lima({ weekday: "long" }).format(inicio)}, ${hora.format(inicio)}`));
    const b = elemento("button", "Cancelar");
    b.type = "button";
    b.onclick = async () => {
      if (b.textContent === "Cancelar") { b.textContent = "¿Seguro?"; return; } // un segundo toque confirma
      b.disabled = true;
      const aviso = await pedir(`citas/${c.id}`, "DELETE").then(() => "Tu cita fue cancelada.", (e) => e.message);
      await Promise.all([cargarHoras(), cargarCitas()]);
      pintarResumen(aviso);
    };
    const li = elemento("li");
    li.append(fecha, texto, b);
    return li;
  }));
  if (!citas.length) $("citas").append(elemento("li", "Todavía no tienes citas.", "nada"));
}

$("entrar").onclick = () => entrar();
$("salir").onclick = () => {
  const pista = sessionStorage.getItem("sesion");
  sessionStorage.clear();
  location.assign(`${KEYCLOAK}/logout?${new URLSearchParams({ client_id: "web", id_token_hint: pista, post_logout_redirect_uri: INICIO })}`);
};

(async () => {
  const primera = !location.search; // con parámetros, Keycloak ya respondió
  if (await volver().catch(() => false)) {
    medicos = await pedir("medicos");
    medico = medicos[0];
    $("reserva").hidden = $("salir").hidden = false;
    pintarMedicos();
    pintarDias();
    await Promise.all([cargarHoras(), cargarCitas()]);
  } else if (primera && sessionStorage.getItem("sesion")) {
    entrar(true); // se recargó la página: si la sesión sigue viva, entra sin preguntar
  } else {
    sessionStorage.removeItem("sesion");
    $("portada").hidden = false;
  }
})();
