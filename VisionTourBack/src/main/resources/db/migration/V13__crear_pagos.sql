-- Tabla de Pagos asociados 1 a 1 con reservas y unicidad de movimiento bancario.
CREATE TABLE pagos (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reserva_id BIGINT NOT NULL,
    estado VARCHAR(20) NOT NULL,
    cuenta_receptora VARCHAR(30) NULL,
    referencia_operacion VARCHAR(100) NULL,

    CONSTRAINT pk_pagos PRIMARY KEY (id),
    CONSTRAINT fk_pagos_reserva FOREIGN KEY (reserva_id) REFERENCES reservas(id),
    CONSTRAINT uq_pagos_reserva UNIQUE (reserva_id),
    CONSTRAINT uq_pagos_movimiento UNIQUE (cuenta_receptora, referencia_operacion)
) ENGINE = InnoDB;
