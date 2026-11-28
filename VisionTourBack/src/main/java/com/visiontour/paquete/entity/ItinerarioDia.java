package com.visiontour.paquete.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Actividad planificada para un día específico del itinerario de un paquete.
 */
@Entity
@Table(name = "paquete_itinerarios")
@Getter
@Setter
@NoArgsConstructor
public class ItinerarioDia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paquete_id", nullable = false)
    private PaqueteTuristico paquete;

    @Column(name = "numero_dia", nullable = false)
    private int numeroDia;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String descripcion;
}
