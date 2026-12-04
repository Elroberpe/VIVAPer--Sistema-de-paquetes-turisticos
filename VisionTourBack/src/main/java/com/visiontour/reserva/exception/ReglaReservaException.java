package com.visiontour.reserva.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Error de negocio; integrar su código en el handler al habilitar la API. */
public class ReglaReservaException extends ResponseStatusException {
    private final String codigo;

    public ReglaReservaException(HttpStatus status, String codigo, String mensaje) {
        super(status, mensaje);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
