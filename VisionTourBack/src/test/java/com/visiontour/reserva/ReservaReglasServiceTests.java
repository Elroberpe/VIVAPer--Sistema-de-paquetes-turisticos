package com.visiontour.reserva;

import com.visiontour.reserva.entity.Reserva;
import com.visiontour.reserva.enums.AccionReserva;
import com.visiontour.reserva.enums.EstadoReserva;
import com.visiontour.reserva.enums.ResultadoCierre;
import com.visiontour.reserva.exception.ReglaReservaException;
import com.visiontour.reserva.service.ReservaReglasService;
import com.visiontour.reserva.service.ReservaReglasService.DatosSalida;
import com.visiontour.reserva.service.ReservaTiempo;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservaReglasServiceTests {
    private final ReservaReglasService reglas = new ReservaReglasService();
    private final LocalDate salida = LocalDate.of(2026, 12, 28);
    private final LocalDateTime inicio = salida.atStartOfDay();
    private final LocalDateTime ahora = LocalDateTime.of(2026, 12, 25, 10, 0);

    private DatosSalida datos(int cupos) {
        return new DatosSalida(10L, salida, cupos, new BigDecimal("400.00"), true, true);
    }

    private Reserva pendiente() {
        Reserva r = reglas.crearPendiente(7L, datos(15), 2, new BigDecimal("400.0"), 0, ahora);
        r.setId(51L);
        return r;
    }

    private Reserva observada(LocalDateTime observacion, boolean retener) {
        Reserva r = pendiente();
        reglas.observar(r, salida, 3L, retener, "Comprobante ilegible", observacion);
        return r;
    }

    @Test
    void creaConPrecioCongeladoSinConfiarEnTotalDelCliente() {
        Reserva r = pendiente();
        assertThat(r.getPrecioUnitario()).isEqualByComparingTo("400.00");
        assertThat(r.getPrecioTotal()).isEqualByComparingTo("800.00");
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(r.isReenvioUtilizado()).isFalse();
        assertThat(r.isRequiereRevisionManual()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"2026-12-26T23:59:59,true", "2026-12-27T00:00:00,false", "2026-12-28T00:00:00,false"})
    void aplicaDosDiasCalendarioDeAnticipacion(String fecha, boolean aceptada) {
        LocalDateTime instante = LocalDateTime.parse(fecha);
        assertThat(reglas.consultarDisponibilidad(datos(15), 0, instante).permiteReservar()).isEqualTo(aceptada);
        if (aceptada) {
            assertThat(reglas.crearPendiente(7L, datos(15), 1, new BigDecimal("400"), 0, instante)).isNotNull();
        } else {
            assertThatThrownBy(() -> reglas.crearPendiente(7L, datos(15), 1, new BigDecimal("400"), 0, instante))
                .isInstanceOfSatisfying(ReglaReservaException.class,
                    ex -> assertThat(ex.getCodigo()).isEqualTo("PLAZO_RESERVA_CERRADO"));
        }
    }

    @Test
    void relojLimaRespetaCambioDeDiaSinModificarUtcDeSeguridad() {
        Clock reloj = Clock.fixed(Instant.parse("2026-12-27T04:59:59.987Z"), ZoneOffset.UTC);
        assertThat(ReservaTiempo.ahora(reloj)).isEqualTo(LocalDateTime.parse("2026-12-26T23:59:59"));
        assertThat(reloj.getZone()).isEqualTo(ZoneOffset.UTC);
        Clock siguiente = Clock.fixed(Instant.parse("2026-12-27T05:00:00Z"), ZoneOffset.UTC);
        assertThat(ReservaTiempo.ahora(siguiente)).isEqualTo(LocalDateTime.parse("2026-12-27T00:00:00"));
    }

    @Test
    void rechazaCambioDePrecioYTotalQueNoCabeEnDecimal() {
        assertThatThrownBy(() -> reglas.crearPendiente(7L, datos(15), 1, new BigDecimal("399"), 0, ahora))
            .isInstanceOfSatisfying(ReglaReservaException.class,
                ex -> assertThat(ex.getCodigo()).isEqualTo("PRECIO_CAMBIADO"));
        DatosSalida cara = new DatosSalida(10L, salida, 1000, new BigDecimal("99999999.99"), true, true);
        assertThatThrownBy(() -> reglas.crearPendiente(7L, cara, 101, cara.precio(), 0, ahora))
            .isInstanceOf(ReglaReservaException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rechazaCantidadNoPositiva(int personas) {
        assertThatThrownBy(() -> reglas.crearPendiente(7L, datos(15), personas, new BigDecimal("400"), 0, ahora))
            .isInstanceOf(ReglaReservaException.class);
    }

    @Test
    void disponibilidadNoDesbordaYNoOcultaOcupacionInconsistente() {
        var disponibilidad = reglas.consultarDisponibilidad(datos(15), 9, ahora);
        assertThat(disponibilidad.cuposDisponibles()).isEqualTo(6);
        assertThat(disponibilidad.permiteReservar()).isTrue();
        assertThat(reglas.consultarDisponibilidad(datos(15), Long.MAX_VALUE, ahora).cuposDisponibles()).isZero();
        assertThat(reglas.consultarDisponibilidad(datos(15), Long.MAX_VALUE, ahora).permiteReservar()).isFalse();
        assertThatThrownBy(() -> reglas.crearPendiente(7L, datos(15), 1, new BigDecimal("400"), Long.MAX_VALUE, ahora))
            .isInstanceOfSatisfying(ReglaReservaException.class,
                ex -> assertThat(ex.getCodigo()).isEqualTo("CUPOS_INSUFICIENTES"));
    }

    @Test
    void ultimoCupoRequiereRecalcularConOcupacionActual() {
        assertThat(reglas.crearPendiente(7L, datos(1), 1, new BigDecimal("400"), 0, ahora)).isNotNull();
        assertThatThrownBy(() -> reglas.crearPendiente(8L, datos(1), 1, new BigDecimal("400"), 1, ahora))
            .isInstanceOf(ReglaReservaException.class);
        // Esto verifica la regla; los locks concurrentes se probarán con MySQL al integrar.
    }

    @ParameterizedTest
    @CsvSource({"false,true", "true,false", "false,false"})
    void paqueteOSalidaNoElegibles(boolean publicado, boolean disponible) {
        DatosSalida noElegible = new DatosSalida(10L, salida, 15, new BigDecimal("400"), publicado, disponible);
        assertThat(reglas.consultarDisponibilidad(noElegible, 0, ahora).permiteReservar()).isFalse();
        assertThatThrownBy(() -> reglas.crearPendiente(7L, noElegible, 1, new BigDecimal("400"), 0, ahora))
            .isInstanceOfSatisfying(ReglaReservaException.class,
                ex -> assertThat(ex.getCodigo()).isEqualTo("SALIDA_NO_ELEGIBLE"));
    }

    @Test
    void primeraObservacionAbre24HorasYUnSoloReenvio() {
        Reserva r = observada(ahora, false);
        assertThat(r.getFechaVencimientoCorreccion()).isEqualTo(ahora.plusHours(24));
        assertThat(reglas.calcularIndicadores(r, salida, true, 1, 7L, false, ahora).permiteReenvio()).isTrue();
        reglas.reenviar(r, salida, 7L, ahora.plusHours(2));
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(r.isReenvioUtilizado()).isTrue();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        var decisiones = reglas.observar(r, salida, 3L, false, "Sigue ilegible", ahora.plusHours(3));
        assertThat(decisiones).extracting(d -> d.getAccion()).containsExactly(AccionReserva.RETENCION);
        assertThat(r.isRequiereRevisionManual()).isTrue();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThatThrownBy(() -> reglas.reenviar(r, salida, 7L, ahora.plusHours(4)))
            .isInstanceOf(ReglaReservaException.class);
    }

    @ParameterizedTest
    @CsvSource({"-1,true", "0,false", "1,false"})
    void reenvioSoloAntesDelLimite(long segundos, boolean permitido) {
        Reserva r = observada(ahora, false);
        LocalDateTime instante = ahora.plusHours(24).plusSeconds(segundos);
        assertThat(reglas.calcularIndicadores(r, salida, true, 1, 7L, false, instante).permiteReenvio())
            .isEqualTo(permitido);
        if (permitido) reglas.reenviar(r, salida, 7L, instante);
        else assertThatThrownBy(() -> reglas.reenviar(r, salida, 7L, instante)).isInstanceOf(ReglaReservaException.class);
    }

    @ParameterizedTest
    @CsvSource({"true,1,7,true", "false,1,7,false", "true,2,7,false", "true,1,8,false"})
    void indicadorDependeDelPagoVersionYPropiedad(boolean rechazado, int version, long actor, boolean esperado) {
        Reserva r = observada(ahora, false);
        assertThat(reglas.calcularIndicadores(r, salida, rechazado, version, actor, false, ahora).permiteReenvio())
            .isEqualTo(esperado);
        assertThat(reglas.calcularIndicadores(r, salida, rechazado, version, actor, true, ahora).permiteReenvio()).isFalse();
    }

    @Test
    void otroClienteNoPuedeReenviarNiModificarLaReserva() {
        Reserva r = observada(ahora, false);
        assertThatThrownBy(() -> reglas.reenviar(r, salida, 8L, ahora))
            .isInstanceOfSatisfying(ReglaReservaException.class, ex -> assertThat(ex.getStatusCode().value()).isEqualTo(403));
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(r.isReenvioUtilizado()).isFalse();
    }

    @Test
    void retencionConservaPlazoYNoSePierdeAlReenviar() {
        Reserva r = pendiente();
        var primera = reglas.observar(r, salida, 3L, true, "Posible abono", ahora);
        assertThat(primera).hasSize(1);
        assertThat(r.getFechaVencimientoCorreccion()).isEqualTo(ahora.plusHours(24));
        reglas.reenviar(r, salida, 7L, ahora.plusHours(1));
        assertThat(r.isRequiereRevisionManual()).isTrue();
        assertThat(reglas.observar(r, salida, 3L, false, "Segunda imagen", ahora.plusHours(2))).isEmpty();
        assertThat(r.isRequiereRevisionManual()).isTrue();
    }

    @Test
    void vencimientoOrdinarioLiberaAntesDeSchedulerYNoSeRetieneTarde() {
        Reserva r = observada(ahora, false);
        assertThat(reglas.ocupaCupos(r, salida, ahora.plusHours(24))).isFalse();
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThatThrownBy(() -> reglas.retener(r, salida, 3L, "Tarde", inicio)).isInstanceOf(ReglaReservaException.class);
        var decisiones = reglas.procesarLimites(r, salida, inicio.plusDays(1));
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.VENCIDA);
        assertThat(decisiones).extracting(d -> d.getAccion()).containsExactly(AccionReserva.VENCIMIENTO);
        assertThat(decisiones.getFirst().getActorId()).isNull();
        assertThat(reglas.procesarLimites(r, salida, inicio.plusDays(2))).isEmpty();
        assertThat(reglas.resultadoCierre(r)).isEqualTo(ResultadoCierre.CORRECCION_VENCIDA);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 10})
    void limitePorSalidaIncluyeIgualdadYNoLiberaCupos(int horas) {
        LocalDateTime observacion = inicio.minusDays(1).plusHours(horas);
        Reserva r = observada(observacion, false);
        assertThat(r.getFechaVencimientoCorreccion()).isEqualTo(observacion.plusHours(24));
        assertThat(reglas.calcularIndicadores(r, salida, true, 1, 7L, false, inicio.minusSeconds(1))
            .fechaVencimientoCorreccion()).isEqualTo(inicio);
        var indicadores = reglas.calcularIndicadores(r, salida, true, 1, 7L, false, inicio);
        assertThat(indicadores.fechaVencimientoCorreccion()).isNull();
        assertThat(indicadores.requiereRevisionManual()).isTrue();
        assertThat(indicadores.permiteReenvio()).isFalse();
        assertThat(reglas.ocupaCupos(r, salida, inicio.plusDays(2))).isTrue();
        assertThat(reglas.procesarLimites(r, salida, inicio)).hasSize(1);
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.OBSERVADA);
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(reglas.procesarLimites(r, salida, inicio)).isEmpty();
    }

    @Test
    void pendienteAlLlegarSalidaSeRetieneSinVencer() {
        Reserva r = pendiente();
        assertThatThrownBy(() -> reglas.retener(r, salida, 3L, "Retener", inicio)).isInstanceOf(ReglaReservaException.class);
        assertThat(reglas.procesarLimites(r, salida, inicio)).hasSize(1);
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThat(r.isRequiereRevisionManual()).isTrue();
        assertThat(reglas.procesarLimites(r, salida, inicio.plusDays(1))).isEmpty();
    }

    @Test
    void observadaSinPlazoInconsistenteConservaCupos() {
        Reserva r = pendiente();
        r.setEstado(EstadoReserva.OBSERVADA);
        assertThat(reglas.ocupaCupos(r, salida, ahora)).isTrue();
        assertThat(reglas.procesarLimites(r, salida, ahora)).isEmpty();
        assertThat(reglas.calcularIndicadores(r, salida, true, 1, 7L, false, ahora).permiteReenvio()).isFalse();
    }

    @Test
    void retenidaNoVencePeroSuReenvioSiCaducaYSeLimpiaAlLlegarSalida() {
        Reserva r = observada(ahora, true);
        assertThat(reglas.procesarLimites(r, salida, ahora.plusHours(24))).isEmpty();
        assertThat(reglas.ocupaCupos(r, salida, ahora.plusHours(24))).isTrue();
        assertThatThrownBy(() -> reglas.reenviar(r, salida, 7L, ahora.plusHours(24))).isInstanceOf(ReglaReservaException.class);
        assertThat(reglas.procesarLimites(r, salida, inicio)).isEmpty();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
    }

    @Test
    void observarDespuesDeSalidaRetieneSinAbrirPlazo() {
        Reserva r = pendiente();
        assertThat(reglas.observar(r, salida, 3L, false, "Revisado tarde", inicio)).hasSize(1);
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(r.isRequiereRevisionManual()).isTrue();
    }

    @Test
    void retencionManualRegistraMotivoYNoSeDuplica() {
        Reserva r = pendiente();
        var decisiones = reglas.retener(r, salida, 3L, "  Posible abono  ", ahora);
        assertThat(decisiones.getFirst().getMotivo()).isEqualTo("Posible abono");
        assertThat(decisiones.getFirst().getActorId()).isEqualTo(3L);
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
        assertThatThrownBy(() -> reglas.retener(r, salida, 3L, "Otra", ahora)).isInstanceOf(ReglaReservaException.class);
    }

    @Test
    void confirmacionOrdinariaNoReabreNiPermiteRetenidas() {
        Reserva r = pendiente();
        var decisiones = reglas.confirmar(r, salida, 3L, false, null, ahora);
        assertThat(decisiones).extracting(d -> d.getAccion()).containsExactly(AccionReserva.CONFIRMACION);
        assertThat(reglas.ocupaCupos(r, salida, inicio.plusDays(1))).isTrue();
        assertThatThrownBy(() -> reglas.confirmar(r, salida, 3L, false, null, ahora)).isInstanceOf(ReglaReservaException.class);
        Reserva retenida = observada(ahora, true);
        assertThatThrownBy(() -> reglas.confirmar(retenida, salida, 3L, false, null, ahora)).isInstanceOf(ReglaReservaException.class);
    }

    @Test
    void resolverConConfirmacionLimpiaRetencionYPlazo() {
        Reserva r = observada(ahora, true);
        var decisiones = reglas.confirmar(r, salida, 3L, true, "Abono verificado por Pagos", ahora.plusHours(1));
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(r.isRequiereRevisionManual()).isFalse();
        assertThat(r.getFechaVencimientoCorreccion()).isNull();
        assertThat(decisiones).extracting(d -> d.getAccion()).containsExactly(AccionReserva.CONFIRMACION);
    }

    @Test
    void noConfirmaEnSalidaNiAceptaMotivoExcepcionalVacio() {
        Reserva r = pendiente();
        assertThatThrownBy(() -> reglas.confirmar(r, salida, 3L, false, null, inicio)).isInstanceOf(ReglaReservaException.class);
        reglas.retener(r, salida, 3L, "Posible abono", ahora);
        assertThatThrownBy(() -> reglas.confirmar(r, salida, 3L, true, " ", ahora)).isInstanceOf(ReglaReservaException.class);
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
    }

    @Test
    void cancelacionExcepcionalMaterializaRetencionEfectivaEnElHistorial() {
        Reserva r = pendiente();
        var decisiones = reglas.cancelarSinAbono(r, salida, 3L, "ADMIN verificó ausencia de abono", inicio);
        assertThat(decisiones).extracting(d -> d.getAccion())
            .containsExactly(AccionReserva.RETENCION, AccionReserva.CANCELACION);
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(r.isRequiereRevisionManual()).isFalse();
        assertThat(reglas.ocupaCupos(r, salida, inicio)).isFalse();
        assertThat(reglas.resultadoCierre(r)).isEqualTo(ResultadoCierre.SIN_ABONO);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = {"CONFIRMADA", "VENCIDA", "CANCELADA"})
    void estadosFinalesNoSeReabren(EstadoReserva estado) {
        Reserva r = pendiente();
        r.setEstado(estado);
        assertThat(reglas.procesarLimites(r, salida, inicio)).isEmpty();
        assertThatThrownBy(() -> reglas.observar(r, salida, 3L, true, "Motivo", ahora)).isInstanceOf(ReglaReservaException.class);
        assertThatThrownBy(() -> reglas.cancelarSinAbono(r, salida, 3L, "Motivo", ahora)).isInstanceOf(ReglaReservaException.class);
        assertThatThrownBy(() -> reglas.retener(r, salida, 3L, "Motivo", ahora)).isInstanceOf(ReglaReservaException.class);
        assertThat(r.getEstado()).isEqualTo(estado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void motivoInvalidoNoModificaReserva(String motivo) {
        Reserva r = pendiente();
        assertThatThrownBy(() -> reglas.observar(r, salida, 3L, true, motivo, ahora)).isInstanceOf(ReglaReservaException.class);
        assertThat(r.isRequiereRevisionManual()).isFalse();
        assertThat(r.getEstado()).isEqualTo(EstadoReserva.PENDIENTE);
    }
}
