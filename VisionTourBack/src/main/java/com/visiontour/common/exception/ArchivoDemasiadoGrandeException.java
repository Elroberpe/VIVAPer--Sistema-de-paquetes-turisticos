package com.visiontour.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepción cuando un archivo cargado excede el límite permitido (HTTP 413).
 */
@ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
public class ArchivoDemasiadoGrandeException extends RuntimeException {
    public ArchivoDemasiadoGrandeException(String mensaje) {
        super(mensaje);
    }
}
