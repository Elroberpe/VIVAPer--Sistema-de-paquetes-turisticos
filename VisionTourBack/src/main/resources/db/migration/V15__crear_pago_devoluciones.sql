CREATE TABLE pago_devoluciones (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pago_id BIGINT NOT NULL,
    estado VARCHAR(20) NOT NULL,
    monto_devuelto DECIMAL(12, 2) NOT NULL,
    fecha_solicitud DATETIME NOT NULL,

    metodo_devolucion VARCHAR(20) NULL,
    cuenta_origen VARCHAR(30) NULL,
    referencia_operacion VARCHAR(100) NULL,
    destino_devolucion VARCHAR(120) NULL,
    ruta_comprobante VARCHAR(500) NULL,
    procesado_por BIGINT NULL,
    fecha_devolucion DATETIME NULL,

    CONSTRAINT pk_pago_devoluciones PRIMARY KEY (id),
    CONSTRAINT fk_devoluciones_pago FOREIGN KEY (pago_id) REFERENCES pagos(id),
    CONSTRAINT fk_devoluciones_procesador FOREIGN KEY (procesado_por) REFERENCES usuarios(id),
    CONSTRAINT uq_devoluciones_pago UNIQUE (pago_id),
    CONSTRAINT uq_devoluciones_movimiento UNIQUE (cuenta_origen, referencia_operacion),
    CONSTRAINT chk_devoluciones_monto_devuelto CHECK (monto_devuelto > 0)
) ENGINE = InnoDB;

CREATE INDEX idx_devoluciones_estado_solicitud
ON pago_devoluciones (estado, fecha_solicitud);

CREATE INDEX idx_devoluciones_estado_fecha_dev
ON pago_devoluciones (estado, fecha_devolucion);