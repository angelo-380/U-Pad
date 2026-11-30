// Limpia las cuentas de pruebas de carga (test_k6_*@upad.cloud y *@carga.upad.test) del servidor indicado en BASE_URL
// (por defecto, producción). Las crea k6 (npm run carga:10k).
// Usa la consola SQL del developer (POST /api/admin/sql-execute). La contraseña se lee oculta y no se guarda.
// Uso: cd backend && npm run limpiar:pruebas:dry   (solo cuenta)  |  npm run limpiar:pruebas   (borra, pide escribir BORRAR)
// Otro destino: BASE_URL=http://localhost:3000 npm run limpiar:pruebas
// Las variables LIMPIEZA_EMAIL, LIMPIEZA_PASSWORD y LIMPIEZA_CONFIRMA existen solo para ensayos automáticos locales:
// no las uses con la contraseña de producción (quedaría en el historial de la terminal).
import fs from 'node:fs';
import readline from 'node:readline';

const BASE = process.env.BASE_URL || 'https://upad-backend-service-466241893446.us-central1.run.app';
const SQL = new URL('./limpiar-cuentas-prueba.sql', import.meta.url);
const DRY = process.argv.includes('--dry');

const PRUEBA = "(email LIKE 'test\\_k6\\_%@upad.cloud' ESCAPE '\\' OR email LIKE '%@carga.upad.test')";

function preguntar(texto, oculto = false) {
  return new Promise((resolve) => {
    const rl = readline.createInterface({ input: process.stdin, output: process.stdout, terminal: true });
    if (oculto) {
      rl._writeToOutput = (s) => { if (s.includes(texto)) rl.output.write(s); };
    }
    rl.question(texto, (r) => { rl.close(); if (oculto) process.stdout.write('\n'); resolve(r); });
  });
}

async function api(ruta, { metodo = 'GET', token, cuerpo } = {}) {
  const r = await fetch(BASE + ruta, {
    method: metodo,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  let j = null;
  try { j = await r.json(); } catch { /* sin cuerpo */ }
  return { status: r.status, json: j };
}

const salir = (m) => { console.error('\n✗ ' + m); process.exit(1); };

const email = (process.env.LIMPIEZA_EMAIL ?? await preguntar('Correo del developer: ')).trim();
const password = process.env.LIMPIEZA_PASSWORD ?? await preguntar('Contraseña (oculta): ', true);

const login = await api('/api/auth/login', { metodo: 'POST', cuerpo: { email, password } });
const token = login.json?.data?.token;
if (login.status !== 200 || !token) salir(`login falló (HTTP ${login.status}): ${login.json?.error?.code || login.json?.message || ''}`);
if (login.json.data.usuario?.rol !== 'developer') salir('esa cuenta no es developer');
console.log('✓ sesión de developer iniciada');

async function sql(query) {
  const r = await api('/api/admin/sql-execute', { metodo: 'POST', token, cuerpo: { query } });
  if (r.status !== 200) salir(`SQL falló (HTTP ${r.status}): ${r.json?.error?.message || ''}\n  ${query.slice(0, 90)}…`);
  return r.json;
}
const contar = async (tabla, donde = '') => (await sql(`SELECT COUNT(*) AS n FROM ${tabla} ${donde}`)).data[0].n;

async function resumen() {
  return {
    usuarios: await contar('usuarios'),
    organizaciones: await contar('organizaciones'),
    rutinas: await contar('rutinas'),
    hijos: await contar('child_devices'),
    pruebas: await contar('usuarios', `WHERE ${PRUEBA}`),
    reales: await contar('usuarios', `WHERE NOT ${PRUEBA}`),
    developers: await contar('usuarios', `WHERE NOT ${PRUEBA} AND rol = 'developer'`),
  };
}

console.log('\n— Estado actual de producción —');
const antes = await resumen();
console.table(antes);

// Salvaguardas: si el patrón no coincide con lo esperado, no se toca nada.
if (antes.developers < 1) salir('no queda ningún developer fuera del patrón de pruebas; abortado');
if (antes.reales > 60) salir(`hay ${antes.reales} cuentas fuera del patrón (se esperaban ~12); puede haber usuarios reales nuevos. Abortado: revisa antes de borrar`);
if (antes.pruebas === 0) { console.log('No hay cuentas de prueba que borrar.'); process.exit(0); }

if (DRY) { console.log('\n(--dry) No se borró nada.'); process.exit(0); }

console.log(`\nSe borrarán ${antes.pruebas} cuentas de prueba y todo lo que dependa de ellas.`);
console.log(`Se conservan ${antes.reales} cuentas (incluido el developer).`);
const ok = (process.env.LIMPIEZA_CONFIRMA ?? await preguntar("Escribe BORRAR para continuar: ")).trim();
if (ok !== 'BORRAR') { console.log('Cancelado. No se borró nada.'); process.exit(0); }

console.log('\n— Backup previo —');
const b = await api('/api/admin/backups', { metodo: 'POST', token });
if (b.status >= 300) salir(`no se pudo crear el backup (HTTP ${b.status}); no se borró nada`);
console.log('✓ backup creado:', b.json?.data?.filename || b.json?.data?.nombre || JSON.stringify(b.json?.data || {}).slice(0, 120));

console.log('\n— Borrando —');
const lineas = fs.readFileSync(SQL, 'utf8').split('\n').map((l) => l.trim()).filter(Boolean);
for (const q of lineas) {
  const r = await api('/api/admin/sql-execute', { metodo: 'POST', token, cuerpo: { query: q } });
  const nombre = q.split(' WHERE')[0].slice(0, 60);
  if (r.status === 400 && /no such table/i.test(r.json?.error?.message || '')) {
    console.log(`  omitida · ${nombre} (la tabla no existe en esta base)`);
    continue;
  }
  if (r.status !== 200) salir(`SQL falló (HTTP ${r.status}): ${r.json?.error?.message || ''}\n  ${q.slice(0, 90)}…`);
  console.log(`  ${String(r.json.changes).padStart(5)} filas · ${nombre}`);
}

console.log('\n— Estado final —');
const despues = await resumen();
console.table(despues);
if (despues.pruebas !== 0) console.log('⚠ quedan cuentas de prueba: vuelve a ejecutar.');
if (despues.reales !== antes.reales) salir(`el número de cuentas reales cambió (${antes.reales} → ${despues.reales}); revisa YA`);
console.log('✓ cuentas reales intactas:', despues.reales);
