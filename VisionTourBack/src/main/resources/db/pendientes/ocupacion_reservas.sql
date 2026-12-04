-- Consulta de referencia DV1 para el futuro repositorio compartido.
-- :limiteSalida = fecha_salida a las 00:00 Lima; :ahora procede del Clock.
-- No es una migración ni se ejecuta al arrancar.
SELECT COALESCE(SUM(cantidad_personas), 0)
FROM reservas
WHERE salida_id = :salidaId AND (
    estado IN ('PENDIENTE', 'CONFIRMADA') OR
    (estado = 'OBSERVADA' AND (
        requiere_revision_manual = TRUE OR
        fecha_vencimiento_correccion >= :limiteSalida OR
        fecha_vencimiento_correccion > :ahora OR
        fecha_vencimiento_correccion IS NULL
    ))
);
