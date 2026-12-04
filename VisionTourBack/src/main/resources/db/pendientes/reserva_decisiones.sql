-- BORRADOR DV1: asignar versión y ejecutar únicamente después de reservas.
CREATE TABLE reserva_decisiones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    actor_id BIGINT NULL,
    accion VARCHAR(30) NOT NULL,
    motivo VARCHAR(500) NULL,
    fecha DATETIME NOT NULL,
    CONSTRAINT pk_reserva_decisiones PRIMARY KEY (id),
    CONSTRAINT fk_decisiones_reserva FOREIGN KEY (reserva_id) REFERENCES reservas(id),
    CONSTRAINT fk_decisiones_actor FOREIGN KEY (actor_id) REFERENCES usuarios(id),
    CONSTRAINT chk_decisiones_accion CHECK (accion IN ('RETENCION', 'CONFIRMACION', 'CANCELACION', 'VENCIMIENTO')),
    CONSTRAINT chk_decisiones_actor CHECK (actor_id IS NOT NULL OR accion IN ('RETENCION', 'VENCIMIENTO'))
) ENGINE = InnoDB;
CREATE INDEX idx_decisiones_reserva_fecha_id ON reserva_decisiones (reserva_id, fecha, id);
