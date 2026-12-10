package com.visiontour.devolucion.controller;

import com.visiontour.devolucion.service.DevolucionConsultaService;
import com.visiontour.workflow.ReservaPagoWorkflowService;
import com.visiontour.support.JwtTestInitializer;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import com.visiontour.devolucion.dto.CompletarDevolucionRequest;
import com.visiontour.devolucion.dto.DevolucionAdminResponse;
import com.visiontour.devolucion.enums.EstadoDevolucion;
import com.visiontour.pago.enums.CuentaReceptora;
import com.visiontour.pago.enums.MetodoPago;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.visiontour.common.exception.AccesoDenegadoNegocioException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
class DevolucionControllerTests {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private ReservaPagoWorkflowService workflowService;

    @MockitoBean
    private DevolucionConsultaService consultaService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }
    private MockMultipartFile crearDatos() {

        return new MockMultipartFile(
                "datos",
                "",
                "application/json",
                """
                {
                    "metodoDevolucion": "YAPE",
                    "cuentaOrigen": "BCP_01",
                    "referenciaOperacion": "001234"
                }
                """.getBytes()
        );
    }

    private MockMultipartFile crearComprobante() {

        return new MockMultipartFile(
                "comprobante",
                "devolucion.png",
                "image/png",
                new byte[]{1, 2, 3}
        );
    }
    @Test
    void administradorPuedeCompletarDevolucion() throws Exception {

        LocalDateTime ahora = LocalDateTime.of(2026, 12, 10, 15, 0);

        DevolucionAdminResponse respuesta =
                new DevolucionAdminResponse(
                        1L,
                        51L,
                        80L,
                        EstadoDevolucion.COMPLETADA,
                        new BigDecimal("500.00"),
                        ahora,
                        MetodoPago.YAPE,
                        CuentaReceptora.BCP_01,
                        "001234",
                        null,
                        99L,
                        ahora,
                        true
                );

        when(workflowService.completarDevolucion(
                eq(51L),
                eq(99L),
                any(CompletarDevolucionRequest.class),
                any(MultipartFile.class)
        )).thenReturn(respuesta);

        mockMvc.perform(
                        multipart(HttpMethod.PATCH,
                                "/api/reservas/51/devolucion/completar")
                                .file(crearDatos())
                                .file(crearComprobante())
                                .with(user("99").roles("ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("COMPLETADA"))
                .andExpect(jsonPath("$.montoDevuelto").value(500.00));
    }
    @Test
    void clienteNoPuedeCompletarDevolucion() throws Exception {

        mockMvc.perform(
                        multipart(HttpMethod.PATCH,
                                "/api/reservas/51/devolucion/completar")
                                .file(crearDatos())
                                .file(crearComprobante())
                                .with(user("10").roles("CLIENTE"))
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(workflowService);
    }

    @Test
    void usuarioNoAutenticadoNoPuedeCompletarDevolucion()
            throws Exception {

        mockMvc.perform(
                        multipart(HttpMethod.PATCH,
                                "/api/reservas/51/devolucion/completar")
                                .file(crearDatos())
                                .file(crearComprobante())
                )
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(workflowService);
    }
    @Test
    void administradorPuedeConsultarComprobante() throws Exception {

        byte[] bytes = new byte[]{1, 2, 3};

        when(consultaService.obtenerComprobante(51L, 99L, true))
                .thenReturn(new ComprobanteArchivoResponse(
                        new ByteArrayResource(bytes),
                        "image/png"
                ));

        mockMvc.perform(
                        get("/api/reservas/51/devolucion/comprobante")
                                .with(user("99").roles("ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "inline"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(bytes));
    }
    @Test
    void clientePropietarioPuedeConsultarComprobante()
            throws Exception {

        byte[] bytes = new byte[]{1, 2, 3};

        when(consultaService.obtenerComprobante(51L, 10L, false))
                .thenReturn(new ComprobanteArchivoResponse(
                        new ByteArrayResource(bytes),
                        "image/png"
                ));

        mockMvc.perform(
                        get("/api/reservas/51/devolucion/comprobante")
                                .with(user("10").roles("CLIENTE"))
                )
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(bytes));
    }
    @Test
    void devoluciónPendienteDevuelve404() throws Exception {

        when(consultaService.obtenerComprobante(51L, 10L, false))
                .thenThrow(new RecursoNoEncontradoException(
                        "No existe un comprobante disponible."
                ));

        mockMvc.perform(
                        get("/api/reservas/51/devolucion/comprobante")
                                .with(user("10").roles("CLIENTE"))
                )
                .andExpect(status().isNotFound());
    }
    @Test
    void clienteNoPuedeConsultarComprobanteAjeno() throws Exception {

        when(consultaService.obtenerComprobante(51L, 20L, false))
                .thenThrow(new AccesoDenegadoNegocioException(
                        "No tiene acceso a esta reserva."
                ));

        mockMvc.perform(
                        get("/api/reservas/51/devolucion/comprobante")
                                .with(user("20").roles("CLIENTE"))
                )
                .andExpect(status().isForbidden());
    }
    @Test
    void clienteNoPuedeFiltrarDevolucionesPendientes()
            throws Exception {

        mockMvc.perform(
                        get("/api/reservas")
                                .param("estadoDevolucion", "PENDIENTE")
                                .with(user("10").roles("CLIENTE"))
                )
                .andExpect(status().isForbidden());
    }
    @Test
    @Transactional
    void administradorPuedeFiltrarDevolucionesPendientes()
            throws Exception {

        jdbc.update("""
        INSERT INTO usuarios
        (id, nombre, apellido, usuario, celular, email,
         password_hash, estado, rol_id)
        VALUES
        (900001, 'Cliente', 'Prueba', 'cliente_dv_test',
         '987654321', 'devolucion@example.test', 'hash',
         'ACTIVO', (SELECT id FROM roles WHERE nombre = 'CLIENTE'))
        """);

        jdbc.update("""
        INSERT INTO destinos
        (id_destino, nombre, ubicacion, subtitulo, descripcion, estado)
        VALUES
        (900001, 'Cusco DV Test', 'Cusco', 'Prueba', 'Prueba', TRUE)
        """);

        jdbc.update("""
        INSERT INTO paquetes
        (id, destino_id, nombre, descripcion, precio, duracion_dias,
         imagen_principal, estado, fecha_creacion)
        VALUES
        (900001, 900001, 'Paquete DV Test', 'Prueba', 500, 2,
         'prueba.png', 'PUBLICADO', CURRENT_TIMESTAMP)
        """);

        jdbc.update("""
        INSERT INTO salidas_programadas
        (id, paquete_id, fecha_salida, cupos_totales, estado)
        VALUES
        (900001, 900001, '2026-12-30', 20, 'DISPONIBLE')
        """);

        for (long id = 900001; id <= 900003; id++) {

            jdbc.update("""
            INSERT INTO reservas
            (id, cliente_id, salida_id, cantidad_personas,
             precio_unitario, precio_total, estado, fecha_reserva)
            VALUES (?, 900001, 900001, 1, 500, 500,
                    'CANCELADA', CURRENT_TIMESTAMP)
            """, id);

            jdbc.update("""
            INSERT INTO pagos (id, reserva_id, estado)
            VALUES (?, ?, 'APROBADO')
            """, id, id);

            jdbc.update("""
            INSERT INTO pago_comprobantes
            (pago_id, numero_version, metodo_pago,
             ruta_archivo, estado, fecha_envio)
            VALUES (?, 1, 'YAPE', 'prueba.png',
                    'APROBADO', CURRENT_TIMESTAMP)
            """, id);
        }

        jdbc.update("""
        INSERT INTO pago_devoluciones
        (pago_id, estado, monto_devuelto, fecha_solicitud)
        VALUES (900001, 'PENDIENTE', 500, CURRENT_TIMESTAMP)
        """);

        jdbc.update("""
        INSERT INTO pago_devoluciones
        (pago_id, estado, monto_devuelto, fecha_solicitud,
         fecha_devolucion, metodo_devolucion, cuenta_origen,
         referencia_operacion, ruta_comprobante)
        VALUES
        (900002, 'COMPLETADA', 500, CURRENT_TIMESTAMP,
         CURRENT_TIMESTAMP, 'YAPE', 'BCP_01',
         'DV-TEST-001', 'prueba.png')
        """);

        mockMvc.perform(
                        get("/api/reservas")
                                .param("estadoDevolucion", "PENDIENTE")
                                .with(user("99").roles("ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(900001))
                .andExpect(jsonPath("$.content[0].estadoReserva")
                        .value("CANCELADA"))
                .andExpect(jsonPath("$.content[0].estadoDevolucion")
                        .value("PENDIENTE"));
    }
}