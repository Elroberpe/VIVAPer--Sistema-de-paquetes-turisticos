package com.visiontour.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Utilidades para extraer el identificador y rol del actor autenticado desde Spring Security.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    // Obtiene el ID numérico del usuario desde el subject del JWT o del nombre de autenticación.
    public static Long obtenerActorId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Es necesario autenticarse para acceder al recurso.");
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return obtenerActorId(jwt);
        }
        try {
            return Long.valueOf(authentication.getName());
        } catch (NumberFormatException ex) {
            throw new AuthenticationCredentialsNotFoundException("No se pudo identificar al usuario autenticado.");
        }
    }

    // Extrae el ID numérico del subject de un token JWT validado.
    public static Long obtenerActorId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AuthenticationCredentialsNotFoundException("Token JWT sin identificador de usuario.");
        }
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new AuthenticationCredentialsNotFoundException("Identificador de usuario inválido en el token.");
        }
    }

    // Indica si el usuario autenticado posee el rol administrador.
    public static boolean esAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}
