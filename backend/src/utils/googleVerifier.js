import { OAuth2Client } from 'google-auth-library';
import { AppError } from './AppError.js';

/**
 * Verificación de la credencial (ID token) que entrega Google Identity Services en la web.
 * La librería oficial comprueba la firma con las claves públicas de Google, la audiencia
 * (uno de los GOOGLE_CLIENT_ID), el emisor y la caducidad. Además se exige que el correo esté verificado.
 */

/**
 * Client IDs públicos de Google (no son secretos). `GOOGLE_CLIENT_ID` admite uno o varios separados por comas:
 * el primero es el cliente Web (el que la web y la app Android usan como `serverClientId`) y los demás son
 * audiencias extra que se aceptan al verificar. Lista vacía si no está configurado.
 */
export const googleClientIds = () =>
  (process.env.GOOGLE_CLIENT_ID || '')
    .split(',')
    .map((v) => v.trim())
    .filter(Boolean);

/** Client ID que se entrega a la web y a la app (el primero). null si no está configurado. */
export const googleClientId = () => googleClientIds()[0] || null;

let clienteOAuth = null;
let clienteParaId = null;
// Solo para tests: permite sustituir la clase OAuth2Client para comprobar con qué audiencia se verifica.
let fabricaClienteOAuth = (id) => new OAuth2Client(id);
export const establecerFabricaClienteOAuth = (fn) => {
  fabricaClienteOAuth = typeof fn === 'function' ? fn : (id) => new OAuth2Client(id);
  clienteOAuth = null;
  clienteParaId = null;
};

const verificarConGoogle = async (credential, audiencias) => {
  const llave = audiencias.join(',');
  if (!clienteOAuth || clienteParaId !== llave) {
    clienteOAuth = fabricaClienteOAuth(audiencias[0]);
    clienteParaId = llave;
  }
  const ticket = await clienteOAuth.verifyIdToken({ idToken: credential, audience: audiencias });
  return ticket.getPayload();
};

// Solo para tests: permite simular a Google (no se pueden firmar tokens reales de Google en los tests).
let verificadorPersonalizado = null;
export const establecerVerificadorGoogle = (fn) => {
  verificadorPersonalizado = typeof fn === 'function' ? fn : null;
};

/** Devuelve { sub, email, nombre } de una credencial válida de Google, o lanza AppError. */
export const verificarCredencialGoogle = async (credential) => {
  const audiencias = googleClientIds();
  if (audiencias.length === 0) {
    throw new AppError('El inicio de sesión con Google no está configurado en el servidor.', 503, { code: 'GOOGLE_NO_CONFIGURADO' });
  }
  if (typeof credential !== 'string' || !credential.trim()) {
    throw new AppError('Falta la credencial de Google.', 400, { code: 'GOOGLE_CREDENCIAL_REQUERIDA' });
  }

  let payload;
  try {
    payload = verificadorPersonalizado
      ? await verificadorPersonalizado(credential, audiencias)
      : await verificarConGoogle(credential, audiencias);
  } catch (e) {
    throw new AppError('No se pudo verificar la cuenta de Google. Inténtalo de nuevo.', 401, { code: 'GOOGLE_TOKEN_INVALIDO' });
  }

  if (!payload?.sub || !payload?.email) {
    throw new AppError('No se pudo verificar la cuenta de Google. Inténtalo de nuevo.', 401, { code: 'GOOGLE_TOKEN_INVALIDO' });
  }
  if (payload.email_verified !== true) {
    throw new AppError('El correo de esta cuenta de Google no está verificado.', 401, { code: 'GOOGLE_EMAIL_NO_VERIFICADO' });
  }

  const email = String(payload.email).toLowerCase().trim();
  const nombre = typeof payload.name === 'string' && payload.name.trim() ? payload.name.trim().slice(0, 100) : email.split('@')[0];
  return { sub: String(payload.sub), email, nombre };
};
