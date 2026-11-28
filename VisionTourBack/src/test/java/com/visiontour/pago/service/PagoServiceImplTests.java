package com.visiontour.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import com.visiontour.pago.dto.MovimientoVerificadoRequest;
import com.visiontour.pago.dto.PagoHistorialResponse;
import com.visiontour.pago.dto.PagoResumenResponse;
import com.visiontour.pago.dto.ResolverPagoRequest;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.entity.PagoComprobante;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.DecisionResolucion;
import com.visiontour.pago.enums.EstadoComprobante;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.pago.repository.PagoComprobanteRepository;
import com.visiontour.pago.repository.PagoRepository;
import com.visiontour.pago.service.impl.PagoServiceImpl;
import com.visiontour.reserva.entity.Reserva;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class PagoServiceImplTests {

    private static final Clock CLOCK_FIJO =
            Clock.fixed(Instant.parse("2026-12-25T14:00:00Z"), ZoneId.of("America/Lima"));

    @Mock
    private PagoRepository pagoRepository;

    @Mock
    private PagoComprobanteRepository comprobanteRepository;

    @Mock
    private ComprobanteStorageService storageService;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private PagoServiceImpl pagoService;

    private LocalDateTime ahora;
    private MultipartFile archivoMock;

    @BeforeEach
    void setUp() {
        ahora = LocalDateTime.now(CLOCK_FIJO);
        archivoMock = new MockMultipartFile("comprobante", "voucher.png", "image/png", new byte[] {1, 2, 3});
        lenient().when(pagoRepository.save(any(Pago.class))).thenAnswer(inv -> {
            Pago p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(80L);
            }
            return p;
        });
    }

    @Test
    void registrarPagoInicialCreaPagoYComprobanteV1EnRevision() {
        Reserva refReserva = new Reserva();
        refReserva.setId(51L);
        when(pagoRepository.findByReservaId(51L)).thenReturn(Optional.empty());
        when(storageService.guardar(archivoMock)).thenReturn("uuid-v1.png");
        when(entityManager.getReference(Reserva.class, 51L)).thenReturn(refReserva);

        pagoService.registrarPagoInicial(51L, MetodoPago.YAPE, archivoMock, ahora);

        ArgumentCaptor<Pago> pagoCaptor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(pagoCaptor.capture());
        assertThat(pagoCaptor.getValue().getEstado()).isEqualTo(EstadoPago.EN_REVISION);
        assertThat(pagoCaptor.getValue().getReserva()).isSameAs(refReserva);

        ArgumentCaptor<PagoComprobante> compCaptor = ArgumentCaptor.forClass(PagoComprobante.class);
        verify(comprobanteRepository).save(compCaptor.capture());
        PagoComprobante v1 = compCaptor.getValue();
        assertThat(v1.getNumeroVersion()).isEqualTo(1);
        assertThat(v1.getMetodoPago()).isEqualTo(MetodoPago.YAPE);
        assertThat(v1.getRutaArchivo()).isEqualTo("uuid-v1.png");
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.EN_REVISION);
        assertThat(v1.getFechaEnvio()).isEqualTo(ahora);
    }

    @Test
    void bloquearPagoAdquiereBloqueosDePagoYComprobante() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.EN_REVISION);
        when(pagoRepository.findByReservaIdForUpdate(51L)).thenReturn(Optional.of(pago));
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));

        Pago bloqueado = pagoService.bloquearPago(51L);

        assertThat(bloqueado).isSameAs(pago);
        verify(pagoRepository).findByReservaIdForUpdate(51L);
        verify(comprobanteRepository).findByPagoIdOrderByNumeroVersionDescForUpdate(80L);
    }

    @Test
    void aprobarPagoNormalizaReferenciaConservaCerosYRegistraPrimeraRevision() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.EN_REVISION);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));
        when(pagoRepository.existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
                CuentaReceptora.BCP_01, "009 821", 80L)).thenReturn(false);

        MovimientoVerificadoRequest mov = new MovimientoVerificadoRequest(
                CuentaReceptora.BCP_01, "  009   821  ", new BigDecimal("800.0"));

        pagoService.aprobarPago(pago, 1, new BigDecimal("800.00"), mov, 99L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.APROBADO);
        assertThat(pago.getCuentaReceptora()).isEqualTo(CuentaReceptora.BCP_01);
        assertThat(pago.getReferenciaOperacion()).isEqualTo("009 821");
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.APROBADO);
        assertThat(v1.getRevisadoPor()).isEqualTo(99L);
        assertThat(v1.getFechaRevision()).isEqualTo(ahora);
        assertThat(v1.getMotivoRechazo()).isNull();
    }

    @Test
    void aprobarPagoRechazaVersionIncompatibleImporteDistintoYAbonoReutilizado() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v2 = crearComprobante(pago, 2, MetodoPago.PLIN, EstadoComprobante.EN_REVISION);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v2));

        MovimientoVerificadoRequest movOk = new MovimientoVerificadoRequest(
                CuentaReceptora.BCP_01, "009821", new BigDecimal("800.00"));

        assertThatThrownBy(() -> pagoService.aprobarPago(pago, 1, new BigDecimal("800.00"), movOk, 99L, ahora))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo")
                .isEqualTo("VERSION_COMPROBANTE_INCOMPATIBLE");

        MovimientoVerificadoRequest movParcial = new MovimientoVerificadoRequest(
                CuentaReceptora.BCP_01, "009821", new BigDecimal("600.00"));
        assertThatThrownBy(() -> pagoService.aprobarPago(pago, 2, new BigDecimal("800.00"), movParcial, 99L, ahora))
                .isInstanceOf(ConflictoNegocioException.class);

        when(pagoRepository.existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
                CuentaReceptora.BCP_01, "009821", 80L)).thenReturn(true);
        assertThatThrownBy(() -> pagoService.aprobarPago(pago, 2, new BigDecimal("800.00"), movOk, 99L, ahora))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo")
                .isEqualTo("ABONO_REUTILIZADO");
    }

    @Test
    void observarPagoRechazaPagoYComprobanteConMotivoPublico() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.EN_REVISION);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));

        pagoService.observarPago(pago, 1, "  Imagen borrosa  ", 7L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.RECHAZADO);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(v1.getRevisadoPor()).isEqualTo(7L);
        assertThat(v1.getFechaRevision()).isEqualTo(ahora);
        assertThat(v1.getMotivoRechazo()).isEqualTo("Imagen borrosa");
    }

    @Test
    void reemplazarComprobanteCreaV2SinModificarV1YRechazaTercerIntento() {
        Pago pago = crearPago(80L, 51L, EstadoPago.RECHAZADO);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.RECHAZADO);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));
        when(storageService.guardar(archivoMock)).thenReturn("uuid-v2.png");

        pagoService.reemplazarComprobante(pago, MetodoPago.PLIN, archivoMock, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.EN_REVISION);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(v1.getMetodoPago()).isEqualTo(MetodoPago.YAPE);

        ArgumentCaptor<PagoComprobante> captor = ArgumentCaptor.forClass(PagoComprobante.class);
        verify(comprobanteRepository).save(captor.capture());
        PagoComprobante v2 = captor.getValue();
        assertThat(v2.getNumeroVersion()).isEqualTo(2);
        assertThat(v2.getMetodoPago()).isEqualTo(MetodoPago.PLIN);
        assertThat(v2.getEstado()).isEqualTo(EstadoComprobante.EN_REVISION);

        pago.setEstado(EstadoPago.RECHAZADO);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v2));
        assertThatThrownBy(() -> pagoService.reemplazarComprobante(pago, MetodoPago.TRANSFERENCIA, archivoMock, ahora))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void resolverConfirmarConservaPrimeraRevisionCuandoComprobanteYaEstabaRechazado() {
        Pago pago = crearPago(80L, 51L, EstadoPago.RECHAZADO);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.RECHAZADO);
        LocalDateTime fechaInicial = ahora.minusHours(5);
        v1.setRevisadoPor(15L);
        v1.setFechaRevision(fechaInicial);
        v1.setMotivoRechazo("Monto observado inicialmente");

        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));
        when(pagoRepository.existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
                CuentaReceptora.INTERBANK_01, "000123", 80L)).thenReturn(false);

        ResolverPagoRequest req = new ResolverPagoRequest(
                DecisionResolucion.CONFIRMAR,
                1,
                "Se verificó abono completo en banco",
                new MovimientoVerificadoRequest(CuentaReceptora.INTERBANK_01, "000123", new BigDecimal("800.00")));

        pagoService.resolverPago(pago, req, new BigDecimal("800.00"), 99L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.APROBADO);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.APROBADO);
        // Verificamos que la primera revisión no se sobrescribe.
        assertThat(v1.getRevisadoPor()).isEqualTo(15L);
        assertThat(v1.getFechaRevision()).isEqualTo(fechaInicial);
        assertThat(v1.getMotivoRechazo()).isEqualTo("Monto observado inicialmente");
    }

    @Test
    void resolverCancelarSinAbonoEnPendienteRegistraMotivoPublicoFijoYRechazaMovimientoSiViene() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.EN_REVISION);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));

        ResolverPagoRequest invalidoConMovimiento = new ResolverPagoRequest(
                DecisionResolucion.CANCELAR_SIN_ABONO,
                1,
                "Motivo interno",
                new MovimientoVerificadoRequest(CuentaReceptora.BCP_01, "123", new BigDecimal("800.00")));
        assertThatThrownBy(() -> pagoService.resolverPago(pago, invalidoConMovimiento, new BigDecimal("800.00"), 99L, ahora))
                .isInstanceOf(SolicitudInvalidaException.class);

        ResolverPagoRequest valido = new ResolverPagoRequest(
                DecisionResolucion.CANCELAR_SIN_ABONO, 1, "Motivo interno admin", null);
        pagoService.resolverPago(pago, valido, new BigDecimal("800.00"), 99L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.RECHAZADO);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.RECHAZADO);
        assertThat(v1.getRevisadoPor()).isEqualTo(99L);
        assertThat(v1.getFechaRevision()).isEqualTo(ahora);
        assertThat(v1.getMotivoRechazo()).isEqualTo("No se verificó ningún abono correspondiente a la reserva");
    }

    @Test
    void obtenerResumenesBatchYHistorialFuncionanCorrectamente() {
        Pago pago1 = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante p1v2 = crearComprobante(pago1, 2, MetodoPago.PLIN, EstadoComprobante.EN_REVISION);
        p1v2.setMotivoRechazo("No debería verse porque está EN_REVISION");
        PagoComprobante p1v1 = crearComprobante(pago1, 1, MetodoPago.YAPE, EstadoComprobante.RECHAZADO);
        p1v1.setMotivoRechazo("Ilegible");

        Pago pago2 = crearPago(81L, 52L, EstadoPago.RECHAZADO);
        PagoComprobante p2v1 = crearComprobante(pago2, 1, MetodoPago.TRANSFERENCIA, EstadoComprobante.RECHAZADO);
        p2v1.setMotivoRechazo("Monto insuficiente");

        when(comprobanteRepository.findPorReservaIdsOrdenadoPorVersionDesc(any()))
                .thenReturn(List.of(p1v2, p1v1, p2v1));

        Map<Long, PagoResumenResponse> mapa = pagoService.obtenerResumenes(List.of(51L, 52L));
        assertThat(mapa).containsKeys(51L, 52L);
        assertThat(mapa.get(51L).numeroVersion()).isEqualTo(2);
        assertThat(mapa.get(51L).motivoObservacion()).isNull();
        assertThat(mapa.get(52L).motivoObservacion()).isEqualTo("Monto insuficiente");

        pago1.setEstado(EstadoPago.APROBADO);
        pago1.setCuentaReceptora(CuentaReceptora.BCP_01);
        pago1.setReferenciaOperacion("009821");
        when(pagoRepository.findByReservaId(51L)).thenReturn(Optional.of(pago1));
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionAsc(80L)).thenReturn(List.of(p1v1, p1v2));

        PagoHistorialResponse historial = pagoService.obtenerHistorial(51L);
        assertThat(historial.versiones()).hasSize(2);
        assertThat(historial.versiones().get(0).numeroVersion()).isEqualTo(1);
        assertThat(historial.versiones().get(1).numeroVersion()).isEqualTo(2);
        assertThat(historial.movimiento()).isNotNull();
        assertThat(historial.movimiento().referenciaOperacion()).isEqualTo("009821");
    }

    @Test
    void obtenerComprobanteAplicaReglasDeVersionYPermisos() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.RECHAZADO);
        v1.setRutaArchivo("v1.png");
        PagoComprobante v2 = crearComprobante(pago, 2, MetodoPago.PLIN, EstadoComprobante.EN_REVISION);
        v2.setRutaArchivo("v2.png");

        when(pagoRepository.findByReservaId(51L)).thenReturn(Optional.of(pago));
        when(comprobanteRepository.findTopByPagoIdOrderByNumeroVersionDesc(80L)).thenReturn(Optional.of(v2));
        when(comprobanteRepository.findByPagoIdAndNumeroVersion(80L, 1)).thenReturn(Optional.of(v1));
        when(storageService.cargar("v2.png"))
                .thenReturn(new ComprobanteArchivoResponse(new ByteArrayResource(new byte[] {2}), "image/png"));
        when(storageService.cargar("v1.png"))
                .thenReturn(new ComprobanteArchivoResponse(new ByteArrayResource(new byte[] {1}), "image/png"));

        assertThatThrownBy(() -> pagoService.obtenerComprobante(51L, 3, true))
                .isInstanceOf(SolicitudInvalidaException.class);

        assertThatThrownBy(() -> pagoService.obtenerComprobante(51L, 1, false))
                .isInstanceOf(AccesoDenegadoNegocioException.class);
        verify(storageService, never()).cargar("v1.png");

        assertThat(pagoService.obtenerComprobante(51L, null, false).tipoMime()).isEqualTo("image/png");
        assertThat(pagoService.obtenerComprobante(51L, 1, true).tipoMime()).isEqualTo("image/png");

        when(comprobanteRepository.findTopByPagoIdOrderByNumeroVersionDesc(80L)).thenReturn(Optional.of(v1));
        when(comprobanteRepository.findByPagoIdAndNumeroVersion(80L, 2)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pagoService.obtenerComprobante(51L, 2, true))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void registrarPagoInicialYBloqueoRechazanDuplicadoOInexistente() {
        when(pagoRepository.findByReservaId(51L)).thenReturn(Optional.of(crearPago(80L, 51L, EstadoPago.EN_REVISION)));
        assertThatThrownBy(() -> pagoService.registrarPagoInicial(51L, MetodoPago.YAPE, archivoMock, ahora))
                .isInstanceOf(ConflictoNegocioException.class);

        when(pagoRepository.findByReservaIdForUpdate(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pagoService.bloquearPago(999L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void observarPagoValidaMotivoYEstadoDePago() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        assertThatThrownBy(() -> pagoService.observarPago(pago, 1, "   ", 7L, ahora))
                .isInstanceOf(SolicitudInvalidaException.class);

        String motivoLargo = "x".repeat(501);
        assertThatThrownBy(() -> pagoService.observarPago(pago, 1, motivoLargo, 7L, ahora))
                .isInstanceOf(SolicitudInvalidaException.class);

        pago.setEstado(EstadoPago.APROBADO);
        assertThatThrownBy(() -> pagoService.observarPago(pago, 1, "Motivo válido", 7L, ahora))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void resolverConfirmarEnPendienteRegistraPrimeraRevisionYRechazaEstadosFinales() {
        Pago pago = crearPago(80L, 51L, EstadoPago.EN_REVISION);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.EN_REVISION);
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v1));
        when(pagoRepository.existsByCuentaReceptoraAndReferenciaOperacionAndIdNot(
                CuentaReceptora.BCP_01, "000999", 80L)).thenReturn(false);

        ResolverPagoRequest reqConfirmar = new ResolverPagoRequest(
                DecisionResolucion.CONFIRMAR,
                1,
                "Confirmación excepcional antes de salida",
                new MovimientoVerificadoRequest(CuentaReceptora.BCP_01, " 000999 ", new BigDecimal("800.00")));

        pagoService.resolverPago(pago, reqConfirmar, new BigDecimal("800.00"), 88L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.APROBADO);
        assertThat(v1.getEstado()).isEqualTo(EstadoComprobante.APROBADO);
        assertThat(v1.getRevisadoPor()).isEqualTo(88L);
        assertThat(v1.getFechaRevision()).isEqualTo(ahora);
        assertThat(v1.getMotivoRechazo()).isNull();

        assertThatThrownBy(() -> pagoService.resolverPago(pago, reqConfirmar, new BigDecimal("800.00"), 88L, ahora))
                .isInstanceOf(ConflictoNegocioException.class);

        pago.setEstado(EstadoPago.DEVUELTO);
        assertThatThrownBy(() -> pagoService.resolverPago(pago, reqConfirmar, new BigDecimal("800.00"), 88L, ahora))
                .isInstanceOf(ConflictoNegocioException.class);
    }

    @Test
    void resolverCancelarSinAbonoEnRechazadoConservaPrimeraRevision() {
        Pago pago = crearPago(80L, 51L, EstadoPago.RECHAZADO);
        PagoComprobante v2 = crearComprobante(pago, 2, MetodoPago.PLIN, EstadoComprobante.RECHAZADO);
        LocalDateTime fechaInicial = ahora.minusHours(2);
        v2.setRevisadoPor(12L);
        v2.setFechaRevision(fechaInicial);
        v2.setMotivoRechazo("Comprobante ilegible");
        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionDescForUpdate(80L)).thenReturn(List.of(v2));

        ResolverPagoRequest reqCancelar = new ResolverPagoRequest(
                DecisionResolucion.CANCELAR_SIN_ABONO, 2, "Sin abono verificado", null);

        pagoService.resolverPago(pago, reqCancelar, new BigDecimal("800.00"), 99L, ahora);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.RECHAZADO);
        assertThat(v2.getRevisadoPor()).isEqualTo(12L);
        assertThat(v2.getFechaRevision()).isEqualTo(fechaInicial);
        assertThat(v2.getMotivoRechazo()).isEqualTo("Comprobante ilegible");
    }

    @Test
    void obtenerResumenYResumenesVaciosOFaltantes() {
        assertThat(pagoService.obtenerResumenes(List.of())).isEmpty();

        when(comprobanteRepository.findPorReservaIdsOrdenadoPorVersionDesc(any())).thenReturn(List.of());
        assertThatThrownBy(() -> pagoService.obtenerResumenes(List.of(51L)))
                .isInstanceOf(IllegalStateException.class);

        Pago pago = crearPago(80L, 51L, EstadoPago.RECHAZADO);
        PagoComprobante v1 = crearComprobante(pago, 1, MetodoPago.YAPE, EstadoComprobante.RECHAZADO);
        v1.setMotivoRechazo("Monto menor");
        when(pagoRepository.findByReservaId(51L)).thenReturn(Optional.of(pago));
        when(comprobanteRepository.findTopByPagoIdOrderByNumeroVersionDesc(80L)).thenReturn(Optional.of(v1));

        PagoResumenResponse resumen = pagoService.obtenerResumen(51L);
        assertThat(resumen.motivoObservacion()).isEqualTo("Monto menor");
        assertThat(resumen.estadoPago()).isEqualTo(EstadoPago.RECHAZADO);

        when(comprobanteRepository.findByPagoIdOrderByNumeroVersionAsc(80L)).thenReturn(List.of(v1));
        assertThat(pagoService.obtenerHistorial(51L).movimiento()).isNull();
    }

    private Pago crearPago(Long pagoId, Long reservaId, EstadoPago estado) {
        Reserva reserva = new Reserva();
        reserva.setId(reservaId);
        Pago pago = new Pago();
        pago.setId(pagoId);
        pago.setReserva(reserva);
        pago.setEstado(estado);
        return pago;
    }

    private PagoComprobante crearComprobante(Pago pago, int version, MetodoPago metodo, EstadoComprobante estado) {
        PagoComprobante c = new PagoComprobante();
        c.setId(100L + version);
        c.setPago(pago);
        c.setNumeroVersion(version);
        c.setMetodoPago(metodo);
        c.setEstado(estado);
        c.setFechaEnvio(ahora.minusHours(3));
        c.setRutaArchivo("archivo-v" + version + ".png");
        return c;
    }
}
