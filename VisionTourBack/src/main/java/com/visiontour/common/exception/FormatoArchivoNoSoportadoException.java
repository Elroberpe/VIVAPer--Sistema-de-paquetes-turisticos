package com.visiontour.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepción cuando el formato o contenido real de un archivo no es compatible (HTTP 415).
 */
@ResponseStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
public class FormatoArchivoNoSoportadoException extends RuntimeException {
    public FormatoArchivoNoSoportadoException(String mensaje) {
        super(mensaje);
    }
}
