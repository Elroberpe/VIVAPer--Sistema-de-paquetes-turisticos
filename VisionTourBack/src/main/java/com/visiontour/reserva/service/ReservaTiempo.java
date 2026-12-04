package com.visiontour.reserva.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Conversión del Clock inyectado, sin modificar el reloj UTC de seguridad. */
public final class ReservaTiempo {
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private ReservaTiempo() {}

    public static LocalDateTime ahora(Clock clock) {
        return LocalDateTime.ofInstant(Objects.requireNonNull(clock).instant(), LIMA)
                .truncatedTo(ChronoUnit.SECONDS);
    }
}
