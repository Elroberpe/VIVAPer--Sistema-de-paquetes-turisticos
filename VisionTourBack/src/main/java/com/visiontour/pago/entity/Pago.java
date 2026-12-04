
package com.visiontour.pago.entity;

import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.reserva.entity.Reserva;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Getter
@Setter
@Entity
@Table(
        name = "pagos",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_pago_movimiento",
                        columnNames = {"cuenta_receptora", "referencia_operacion"}
                )
        }
)
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_id", nullable = false, unique = true)
    private Reserva reserva;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoPago estadoPago;

    @Column(name = "cuenta_receptora", length = 30)
    private String cuentaReceptora;

    @Column(name = "referencia_operacion", length = 100)
    private String referenciaOperacion;

    protected Pago() {
    }
    public Pago(Reserva reserva, EstadoPago estadoPago) {
        this.reserva = reserva;
        this.estadoPago = estadoPago;
    }
}
