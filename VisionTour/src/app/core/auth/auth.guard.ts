import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthSessionService, destinoAdminSeguro } from './auth-session.service';

export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthSessionService);
  const router = inject(Router);
  try {
    const sesion = await auth.restaurar();
    return sesion && auth.esPersonal() ? true : router.createUrlTree(['/admin/login'], { queryParams: { returnUrl: destinoAdminSeguro(state.url) } });
  } catch {
    return router.createUrlTree(['/admin/login'], { queryParams: { returnUrl: destinoAdminSeguro(state.url), motivo: 'conexion' } });
  }
};

export const administradorGuard: CanActivateFn = async () => {
  const auth = inject(AuthSessionService);
  const router = inject(Router);
  await auth.restaurar();
  return auth.esAdministrador() || router.createUrlTree(['/admin/acceso-denegado']);
};

// Protege rutas exclusivas del viajero autenticado (por ejemplo /mis-reservas).
export const clienteGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthSessionService);
  const router = inject(Router);
  try {
    const sesion = await auth.restaurar();
    if (sesion && auth.esCliente()) return true;
    if (sesion) return router.createUrlTree(['/']);
    return router.createUrlTree(['/iniciar-sesion'], { queryParams: { returnUrl: state.url } });
  } catch {
    return router.createUrlTree(['/iniciar-sesion'], { queryParams: { returnUrl: state.url, motivo: 'conexion' } });
  }
};
