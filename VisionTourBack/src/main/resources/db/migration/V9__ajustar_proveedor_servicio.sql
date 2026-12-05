-- Reestructura proveedor_servicio para usar id surrogate y conservar unicidad (id_proveedor, id_servicio).
-- Se retiran y restauran las FKs para que tanto MySQL 8 como H2 MODE=MySQL permitan eliminar la PK compuesta previa.
ALTER TABLE proveedor_servicio
    DROP FOREIGN KEY fk_ps_proveedor;

ALTER TABLE proveedor_servicio
    DROP FOREIGN KEY fk_ps_servicio;

ALTER TABLE proveedor_servicio
    DROP PRIMARY KEY;

ALTER TABLE proveedor_servicio
    ADD COLUMN id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY FIRST;

ALTER TABLE proveedor_servicio
    ADD CONSTRAINT uq_proveedor_servicio UNIQUE (id_proveedor, id_servicio);

ALTER TABLE proveedor_servicio
    ADD CONSTRAINT fk_ps_proveedor FOREIGN KEY (id_proveedor) REFERENCES proveedores(id_proveedor);

ALTER TABLE proveedor_servicio
    ADD CONSTRAINT fk_ps_servicio FOREIGN KEY (id_servicio) REFERENCES servicios(id_servicio);
