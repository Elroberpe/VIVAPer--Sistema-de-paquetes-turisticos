-- Historial mínimo de decisiones administrativas y de vencimiento sobre reservas.
CREATE TABLE reserva_decisiones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    actor_id BIGINT NULL,
    accion VARCHAR(30) NOT NULL,
    motivo VARCHAR(500) NULL,
    fecha DATETIME NOT NULL,

    CONSTRAINT pk_reserva_decisiones PRIMARY KEY (id),
    CONSTRAINT fk_reserva_decisiones_reserva FOREIGN KEY (reserva_id) REFERENCES reservas(id),
    CONSTRAINT fk_reserva_decisiones_actor FOREIGN KEY (actor_id) REFERENCES usuarios(id)
) ENGINE = InnoDB;

CREATE INDEX idx_reserva_decisiones_reserva_fecha_id ON reserva_decisiones (reserva_id, fecha, id);
