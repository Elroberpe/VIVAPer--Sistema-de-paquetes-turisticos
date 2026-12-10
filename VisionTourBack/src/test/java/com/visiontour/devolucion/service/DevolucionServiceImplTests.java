package com.visiontour.devolucion.service;

import com.visiontour.devolucion.entity.PagoDevolucion;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.devolucion.repository.PagoDevolucionRepository;
import com.visiontour.devolucion.service.impl.DevolucionServiceImpl;
import com.visiontour.common.exception.ConflictoNegocioException;
import com.visiontour.pago.entity.Pago;
import com.visiontour.pago.enums.EstadoPago;
import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import com.visiontour.reserva.entity.Reserva;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DevolucionServiceImplTests {

    private static final Clock CLOCK_FIJO =
            Clock.fixed(
                    Instant.parse("2026-12-25T14:00:00Z"),
                    ZoneId.of("America/Lima")
            );

    private final LocalDateTime ahora =
            LocalDateTime.now(CLOCK_FIJO);

    @Mock
    private PagoDevolucionRepository repository;

    @Mock
    private DevolucionStorageService storageService;

    @InjectMocks
    private DevolucionServiceImpl service;

    @Test
    void debeCrearDevolucionPendiente() {

        Pago pago = new Pago();
        pago.setId(80L);
        pago.setEstado(EstadoPago.APROBADO);

        BigDecimal monto = new BigDecimal("500.00");

        when(repository.existsByPagoId(80L))
                .thenReturn(false);

        when(repository.save(any(PagoDevolucion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        PagoDevolucion resultado =
                service.crearPendiente(pago, monto, ahora);

        assertThat(resultado.getEstado())
                .isEqualTo(EstadoDevolucion.PENDIENTE);

        assertThat(resultado.getMontoDevuelto())
                .isEqualByComparingTo(monto);

        assertThat(resultado.getFechaSolicitud())
                .isEqualTo(ahora);

        assertThat(resultado.getPago())
                .isSameAs(pago);

        assertThat(pago.getEstado())
                .isEqualTo(EstadoPago.APROBADO);
    }

    @Test
    void debeRechazarDevolucionDuplicada() {

        when(repository.existsByPagoId(80L))
                .thenReturn(true);

        assertThatThrownBy(
                () -> service.validarSinDevolucionPrevia(80L)
        )
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo")
                .isEqualTo("DEVOLUCION_YA_EXISTE");
    }
    private PagoDevolucion crearDevolucionPendiente() {

        Reserva reserva = new Reserva();
        reserva.setId(51L);

        Pago pago = new Pago();
        pago.setId(80L);
        pago.setReserva(reserva);
        pago.setEstado(EstadoPago.APROBADO);

        PagoDevolucion devolucion = new PagoDevolucion();
        devolucion.setId(1L);
        devolucion.setPago(pago);
        devolucion.setEstado(EstadoDevolucion.PENDIENTE);
        devolucion.setMontoDevuelto(new BigDecimal("500.00"));
        devolucion.setFechaSolicitud(ahora);

        return devolucion;
    }
    @Test
    void debeCompletarDevolucionSinOpcionales() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        CompletarDevolucionRequest datos =
                new CompletarDevolucionRequest(
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        null
                );

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "devolucion.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        when(repository.findByPagoIdForUpdate(80L))
                .thenReturn(Optional.of(devolucion));

        when(storageService.guardar(archivo))
                .thenReturn("uuid.png");

        when(repository.save(devolucion))
                .thenReturn(devolucion);

        var resultado = service.completar(
                devolucion.getPago(),
                datos,
                archivo,
                99L,
                ahora
        );

        assertThat(resultado.estado())
                .isEqualTo(EstadoDevolucion.COMPLETADA);

        assertThat(resultado.destinoDevolucion()).isNull();

        assertThat(resultado.procesadoPor()).isEqualTo(99L);

        assertThat(resultado.fechaDevolucion()).isEqualTo(ahora);

        assertThat(resultado.tieneComprobante()).isTrue();

        assertThat(devolucion.getPago().getEstado())
                .isEqualTo(EstadoPago.APROBADO);
    }

    @Test
    void debeRechazarDevolucionYaCompletada() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        devolucion.setEstado(EstadoDevolucion.COMPLETADA);

        CompletarDevolucionRequest datos =
                new CompletarDevolucionRequest(
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        null
                );

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "devolucion.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        when(repository.findByPagoIdForUpdate(80L))
                .thenReturn(Optional.of(devolucion));

        assertThatThrownBy(() -> service.completar(
                devolucion.getPago(),
                datos,
                archivo,
                99L,
                ahora
        ))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo")
                .isEqualTo("DEVOLUCION_YA_COMPLETADA");
    }
    @Test
    void debeCompletarDevolucionConOpcionales() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        CompletarDevolucionRequest datos =
                new CompletarDevolucionRequest(
                        MetodoPago.PLIN,
                        CuentaReceptora.INTERBANK_01,
                        "  001234  ",
                        "  Cuenta del cliente  ",
                        "  Devolución coordinada  "
                );

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "devolucion.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        when(repository.findByPagoIdForUpdate(80L))
                .thenReturn(Optional.of(devolucion));

        when(storageService.guardar(archivo))
                .thenReturn("uuid.png");

        when(repository.save(devolucion))
                .thenReturn(devolucion);

        var resultado = service.completar(
                devolucion.getPago(),
                datos,
                archivo,
                99L,
                ahora
        );

        assertThat(resultado.estado())
                .isEqualTo(EstadoDevolucion.COMPLETADA);

        assertThat(resultado.referenciaOperacion())
                .isEqualTo("001234");

        assertThat(resultado.destinoDevolucion())
                .isEqualTo("Cuenta del cliente");

        assertThat(resultado.metodoDevolucion())
                .isEqualTo(MetodoPago.PLIN);

        assertThat(resultado.cuentaOrigen())
                .isEqualTo(CuentaReceptora.INTERBANK_01);
    }

    @Test
    void debeRechazarReferenciaBancariaDuplicada() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        CompletarDevolucionRequest datos =
                new CompletarDevolucionRequest(
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        null
                );

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "devolucion.png",
                "image/png",
                new byte[]{1, 2, 3}
        );

        when(repository.findByPagoIdForUpdate(80L))
                .thenReturn(Optional.of(devolucion));

        when(repository.existsByCuentaOrigenAndReferenciaOperacion(
                CuentaReceptora.BCP_01, "001234"
        )).thenReturn(true);

        assertThatThrownBy(() -> service.completar(
                devolucion.getPago(),
                datos,
                archivo,
                99L,
                ahora
        ))
                .isInstanceOf(ConflictoNegocioException.class)
                .extracting("codigo")
                .isEqualTo("CONSTANCIA_DEVOLUCION_REUTILIZADA");

        assertThat(devolucion.getEstado())
                .isEqualTo(EstadoDevolucion.PENDIENTE);
    }

    @Test
    void debeOcultarDevolucionPendienteAlCliente() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        when(repository.findByPagoReservaId(51L))
                .thenReturn(Optional.of(devolucion));

        assertThat(service.obtenerResumenParaCliente(51L))
                .isNull();

        var detalleAdmin = service.obtenerDetalleAdmin(51L);

        assertThat(detalleAdmin.estado())
                .isEqualTo(EstadoDevolucion.PENDIENTE);
    }

    @Test
    void debeMostrarDevolucionCompletadaAlCliente() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        devolucion.setEstado(EstadoDevolucion.COMPLETADA);
        devolucion.setMetodoDevolucion(MetodoPago.YAPE);
        devolucion.setCuentaOrigen(CuentaReceptora.BCP_01);
        devolucion.setReferenciaOperacion("001234");
        devolucion.setDestinoDevolucion("Cuenta del cliente");
        devolucion.setFechaDevolucion(ahora);
        devolucion.setProcesadoPor(99L);
        devolucion.setRutaComprobante("uuid.png");

        when(repository.findByPagoReservaId(51L))
                .thenReturn(Optional.of(devolucion));

        var resultado = service.obtenerResumenParaCliente(51L);

        assertThat(resultado).isNotNull();

        assertThat(resultado.estado())
                .isEqualTo(EstadoDevolucion.COMPLETADA);

        assertThat(resultado.montoDevuelto())
                .isEqualByComparingTo("500.00");

        assertThat(resultado.metodoDevolucion())
                .isEqualTo(MetodoPago.YAPE);

        assertThat(resultado.destinoDevolucion())
                .isEqualTo("Cuenta del cliente");

        assertThat(resultado.fechaDevolucion())
                .isEqualTo(ahora);

        assertThat(resultado.tieneComprobante()).isTrue();
    }

    @Test
    void debeRechazarComprobanteDeDevolucionPendiente() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        when(repository.findByPagoReservaId(51L))
                .thenReturn(Optional.of(devolucion));

        assertThatThrownBy(() -> service.obtenerComprobante(51L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void debeRechazarComprobanteInexistente() {

        when(repository.findByPagoReservaId(51L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.obtenerComprobante(51L))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }
    @Test
    void debeRecuperarComprobanteDeDevolucionCompletada() {

        PagoDevolucion devolucion = crearDevolucionPendiente();

        devolucion.setEstado(EstadoDevolucion.COMPLETADA);
        devolucion.setRutaComprobante("uuid.png");

        ComprobanteArchivoResponse comprobante =
                new ComprobanteArchivoResponse(
                        new ByteArrayResource(new byte[]{1, 2, 3}),
                        "image/png"
                );

        when(repository.findByPagoReservaId(51L))
                .thenReturn(Optional.of(devolucion));

        when(storageService.cargar("uuid.png"))
                .thenReturn(comprobante);

        var resultado = service.obtenerComprobante(51L);

        assertThat(resultado).isSameAs(comprobante);
        assertThat(resultado.tipoMime()).isEqualTo("image/png");
    }
}