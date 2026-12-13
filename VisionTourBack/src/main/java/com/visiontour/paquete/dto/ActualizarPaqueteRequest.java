package com.visiontour.paquete.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ActualizarPaqueteRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 150) String subtitulo,
        @NotBlank String descripcion,
        @NotNull @DecimalMin(value = "0.00", inclusive = false)
        @Digits(integer = 8, fraction = 2) BigDecimal precio,
        @NotNull @Positive Integer duracionDias,
        @NotEmpty List<@NotNull @Valid PaqueteServicioRequest> servicios,
        @NotEmpty List<@NotNull @Valid ItinerarioDiaRequest> itinerario
) {
}
