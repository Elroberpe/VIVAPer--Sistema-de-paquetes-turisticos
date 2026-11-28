-- Tablas del módulo de Paquetes Turísticos y Salidas Programadas (Sprint 2).
CREATE TABLE paquetes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    destino_id BIGINT NOT NULL,
    nombre VARCHAR(150) NOT NULL,
    subtitulo VARCHAR(150) NULL,
    descripcion TEXT NOT NULL,
    precio DECIMAL(10, 2) NOT NULL,
    duracion_dias INT NOT NULL,
    imagen_principal VARCHAR(500) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    fecha_creacion DATETIME NOT NULL,

    CONSTRAINT pk_paquetes PRIMARY KEY (id),
    CONSTRAINT fk_paquetes_destino FOREIGN KEY (destino_id) REFERENCES destinos(id_destino),
    CONSTRAINT chk_paquetes_precio CHECK (precio > 0),
    CONSTRAINT chk_paquetes_duracion_dias CHECK (duracion_dias >= 1)
) ENGINE = InnoDB;

CREATE INDEX idx_paquetes_estado_fecha ON paquetes (estado, fecha_creacion, id);

CREATE TABLE paquete_servicios (
    id BIGINT NOT NULL AUTO_INCREMENT,
    paquete_id BIGINT NOT NULL,
    proveedor_servicio_id BIGINT NOT NULL,

    CONSTRAINT pk_paquete_servicios PRIMARY KEY (id),
    CONSTRAINT fk_paq_serv_paquete FOREIGN KEY (paquete_id) REFERENCES paquetes(id),
    CONSTRAINT fk_paq_serv_prov_serv FOREIGN KEY (proveedor_servicio_id) REFERENCES proveedor_servicio(id),
    CONSTRAINT uq_paquete_servicio UNIQUE (paquete_id, proveedor_servicio_id)
) ENGINE = InnoDB;

CREATE TABLE paquete_itinerarios (
    id BIGINT NOT NULL AUTO_INCREMENT,
    paquete_id BIGINT NOT NULL,
    numero_dia INT NOT NULL,
    descripcion TEXT NOT NULL,

    CONSTRAINT pk_paquete_itinerarios PRIMARY KEY (id),
    CONSTRAINT fk_itinerarios_paquete FOREIGN KEY (paquete_id) REFERENCES paquetes(id),
    CONSTRAINT uq_paquete_itinerario_dia UNIQUE (paquete_id, numero_dia),
    CONSTRAINT chk_itinerarios_numero_dia CHECK (numero_dia >= 1)
) ENGINE = InnoDB;

CREATE TABLE salidas_programadas (
    id BIGINT NOT NULL AUTO_INCREMENT,
    paquete_id BIGINT NOT NULL,
    fecha_salida DATE NOT NULL,
    cupos_totales INT NOT NULL,
    estado VARCHAR(20) NOT NULL,

    CONSTRAINT pk_salidas_programadas PRIMARY KEY (id),
    CONSTRAINT fk_salidas_paquete FOREIGN KEY (paquete_id) REFERENCES paquetes(id),
    CONSTRAINT uq_salida_paquete_fecha UNIQUE (paquete_id, fecha_salida),
    CONSTRAINT chk_salidas_cupos_totales CHECK (cupos_totales > 0)
) ENGINE = InnoDB;
