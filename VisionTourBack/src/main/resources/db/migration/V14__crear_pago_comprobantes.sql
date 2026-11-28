-- Tabla de versiones de comprobantes de pago (máximo 2 versiones por pago).
CREATE TABLE pago_comprobantes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pago_id BIGINT NOT NULL,
    numero_version TINYINT NOT NULL,
    metodo_pago VARCHAR(20) NOT NULL,
    ruta_archivo VARCHAR(500) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    fecha_envio DATETIME NOT NULL,
    revisado_por BIGINT NULL,
    fecha_revision DATETIME NULL,
    motivo_rechazo VARCHAR(500) NULL,

    CONSTRAINT pk_pago_comprobantes PRIMARY KEY (id),
    CONSTRAINT fk_pago_comprobantes_pago FOREIGN KEY (pago_id) REFERENCES pagos(id),
    CONSTRAINT fk_pago_comprobantes_revisor FOREIGN KEY (revisado_por) REFERENCES usuarios(id),
    CONSTRAINT chk_pago_comprobantes_version CHECK (numero_version IN (1, 2)),
    CONSTRAINT uq_comprobante_pago_version UNIQUE (pago_id, numero_version)
) ENGINE = InnoDB;
