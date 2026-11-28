package com.visiontour.reserva.entity;

import com.visiontour.reserva.enums.AccionReserva;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Registro mínimo de decisión administrativa o automática (retención, confirmación, cancelación o vencimiento).
 */
@Entity
@Table(name = "reserva_decisiones")
@Getter
@Setter
@NoArgsConstructor
public class ReservaDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reserva_id", nullable = false)
    private Reserva reserva;

    // NULL cuando la decisión es ejecutada automáticamente por el scheduler.
    @Column(name = "actor_id")
    private Long actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AccionReserva accion;

    @Column(length = 500)
    private String motivo;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
