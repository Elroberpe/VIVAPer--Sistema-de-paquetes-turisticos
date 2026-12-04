package com.visiontour.pago.dto.request;
import com.visiontour.pago.dto.request.MovimientoVerificadoRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AprobarPagoRequest(

        @NotNull
        @Min(1)
        @Max(2)
        Integer numeroVersion,

        @NotNull
        @Valid
        MovimientoVerificadoRequest movimiento

) {}