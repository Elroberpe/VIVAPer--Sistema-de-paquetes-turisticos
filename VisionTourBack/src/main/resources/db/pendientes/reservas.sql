-- BORRADOR DV1: fuera de db/migration. No ejecutar en una BD compartida.
-- Asignar versión después de integrar y verificar Paquetes/Salidas de DV3.
CREATE TABLE reservas (
    id BIGINT NOT NULL AUTO_INCREMENT,
    cliente_id BIGINT NOT NULL,
    salida_id BIGINT NOT NULL,
    cantidad_personas INT NOT NULL,
    precio_unitario DECIMAL(10,2) NOT NULL,
    precio_total DECIMAL(12,2) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    fecha_reserva DATETIME NOT NULL,
    fecha_vencimiento_correccion DATETIME NULL,
    reenvio_utilizado BOOLEAN NOT NULL DEFAULT FALSE,
    requiere_revision_manual BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_reservas PRIMARY KEY (id),
    CONSTRAINT fk_reservas_cliente FOREIGN KEY (cliente_id) REFERENCES usuarios(id),
    CONSTRAINT fk_reservas_salida FOREIGN KEY (salida_id) REFERENCES salidas_programadas(id),
    CONSTRAINT chk_reservas_personas CHECK (cantidad_personas > 0),
    CONSTRAINT chk_reservas_unitario CHECK (precio_unitario > 0),
    CONSTRAINT chk_reservas_total CHECK (precio_total > 0),
    CONSTRAINT chk_reservas_estado CHECK (estado IN ('PENDIENTE', 'OBSERVADA', 'CONFIRMADA', 'VENCIDA', 'CANCELADA'))
) ENGINE = InnoDB;
CREATE INDEX idx_reservas_salida_estado ON reservas (salida_id, estado);
CREATE INDEX idx_reservas_cliente_fecha ON reservas (cliente_id, fecha_reserva);
CREATE INDEX idx_reservas_estado_plazo ON reservas (estado, fecha_vencimiento_correccion);
