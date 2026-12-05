package com.visiontour.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepción para accesos denegados por propiedad o rol dentro de los servicios (HTTP 403).
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class AccesoDenegadoNegocioException extends RuntimeException {
    public AccesoDenegadoNegocioException(String mensaje) {
        super(mensaje);
    }
}
