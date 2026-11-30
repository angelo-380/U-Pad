import { api } from './apiClient.js';

export const notificacionesService = {
  /** Avisos del tutor (los últimos 30 días, máx. 50), del más reciente al más antiguo. */
  async listar() {
    const res = await api.get('/api/notificaciones');
    return res?.data?.notificaciones || [];
  },
};
