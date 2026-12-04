package com.visiontour.reserva.entity;

import com.visiontour.reserva.enums.EstadoReserva;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Modelo de dominio de DV1 (11 campos). Todavía no es entidad JPA:
 * el mapeo a Usuario/Salida y su migración se integrarán con Paquetes.
 * No registrar como @Entity antes de contar con esas tablas y relaciones reales.
 */
@Getter
@Setter
@NoArgsConstructor
public class Reserva {
    private Long id;
    private Long clienteId;
    private Long salidaId;
    private int cantidadPersonas;
    private BigDecimal precioUnitario;
    private BigDecimal precioTotal;
    private EstadoReserva estado;
    private LocalDateTime fechaReserva;
    private LocalDateTime fechaVencimientoCorreccion;
    private boolean reenvioUtilizado;
    private boolean requiereRevisionManual;
}
