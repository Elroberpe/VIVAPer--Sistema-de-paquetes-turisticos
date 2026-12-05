package com.visiontour.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración centralizada de reloj en zona horaria America/Lima.
 */
@Configuration
public class TimeConfig {

    // Bean compartido para validar fechas y plazos sin depender de la zona del sistema operativo.
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("America/Lima"));
    }
}
