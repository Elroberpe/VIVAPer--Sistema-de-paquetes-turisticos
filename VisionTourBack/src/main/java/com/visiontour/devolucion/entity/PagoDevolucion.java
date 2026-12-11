package com.visiontour.devolucion.entity;

import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pago_devoluciones")
@Getter
@Setter
@NoArgsConstructor
public class PagoDevolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pago_id", nullable = false, unique = true)
    private Pago pago;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDevolucion estado;

    @Column(name = "monto_devuelto", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal montoDevuelto;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDateTime fechaSolicitud;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_devolucion", length = 20)
    private MetodoPago metodoDevolucion;

    @Enumerated(EnumType.STRING)
    @Column(name = "cuenta_origen", length = 30)
    private CuentaReceptora cuentaOrigen;

    @Column(name = "referencia_operacion", length = 100)
    private String referenciaOperacion;

    @Column(name = "destino_devolucion", length = 120)
    private String destinoDevolucion;

    @Column(name = "ruta_comprobante", length = 500)
    private String rutaComprobante;

    @Column(name = "procesado_por")
    private Long procesadoPor;

    @Column(name = "fecha_devolucion")
    private LocalDateTime fechaDevolucion;
}