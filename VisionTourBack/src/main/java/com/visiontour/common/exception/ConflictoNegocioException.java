package com.visiontour.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepción de conflicto de negocio (HTTP 409) con código de error opcional para el frontend.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class ConflictoNegocioException extends RuntimeException {

    private final String codigo;

    public ConflictoNegocioException(String mensaje) {
        super(mensaje);
        this.codigo = null;
    }

    public ConflictoNegocioException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
