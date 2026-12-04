
package com.visiontour.pago.entity;

import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.MetodoPago;

import jakarta.persistence.*;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;
@Getter
@Setter

@Entity
@Table(
        name = "pago_comprobantes",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_comprobante_version",
                        columnNames = {"pago_id", "numero_version"}
                )
        }
)
public class PagoComprobante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_id", nullable = false)
    private Pago pago;

    @Column(name = "numero_version", nullable = false)
    private Integer numeroVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", nullable = false, length = 20)
    private MetodoPago metodoPago;

    @Column(name = "ruta_archivo", nullable = false, length = 500)
    private String rutaArchivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoComprobante estado;

    @Column(name = "fecha_envio", nullable = false)
    private LocalDateTime fechaEnvio;

    @Column(name = "revisado_por")
    private Long revisadoPor;

    @Column(name = "fecha_revision")
    private LocalDateTime fechaRevision;

    @Column(name = "motivo_rechazo", length = 500)
    private String motivoRechazo;

    protected PagoComprobante() {
    }
    public PagoComprobante(
            Pago pago,
            Integer numeroVersion,
            MetodoPago metodoPago,
            String rutaArchivo,
            EstadoComprobante estado,
            LocalDateTime fechaEnvio) {

        this.pago = pago;
        this.numeroVersion = numeroVersion;
        this.metodoPago = metodoPago;
        this.rutaArchivo = rutaArchivo;
        this.estado = estado;
        this.fechaEnvio = fechaEnvio;
    }
}
