package com.visiontour.devolucion.dto;

import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CompletarDevolucionRequest(

        @NotNull
        MetodoPago metodoDevolucion,

        @NotNull
        CuentaReceptora cuentaOrigen,

        @NotBlank
        @Size(max = 100)
        String referenciaOperacion,

        @Size(max = 120)
        String destinoDevolucion,

        @Size(max = 500)
        String observacion

) {}