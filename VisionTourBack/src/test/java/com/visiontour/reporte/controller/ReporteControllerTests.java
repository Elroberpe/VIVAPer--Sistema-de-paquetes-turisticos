package com.visiontour.reporte.controller;

import com.visiontour.config.SecurityConfig;
import com.visiontour.reporte.dto.ArchivoReporteResponse;
import com.visiontour.reporte.dto.PeriodoReporteResponse;
import com.visiontour.reporte.dto.ReporteDestinosResponse;
import com.visiontour.reporte.dto.ReporteDevolucionesResponse;
import com.visiontour.reporte.dto.ReporteIngresosResponse;
import com.visiontour.reporte.dto.ReportePagosResponse;
import com.visiontour.reporte.dto.ReportePaquetesResponse;
import com.visiontour.reporte.dto.ReporteReservasResponse;
import com.visiontour.reporte.dto.ResumenDestinosReporte;
import com.visiontour.reporte.dto.ResumenDevolucionesReporte;
import com.visiontour.reporte.dto.ResumenIngresosReporte;
import com.visiontour.reporte.dto.ResumenPagosReporte;
import com.visiontour.reporte.dto.ResumenPaquetesReporte;
import com.visiontour.reporte.dto.ResumenReservasReporte;
import com.visiontour.reporte.enums.FormatoReporte;
import com.visiontour.reporte.enums.TipoReporte;
import com.visiontour.reporte.service.ReporteService;
import com.visiontour.security.SecurityErrorHandler;
import com.visiontour.security.jwt.DatabaseJwtAuthenticationConverter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = ReporteController.class,
        properties = "app.security.cors.allowed-origins=http://localhost:4200"
)
@Import({
        SecurityConfig.class,
        ReporteControllerTests.MethodSecurityConfig.class,
        ReporteControllerTests.TestBeansConfig.class
})
class ReporteControllerTests {

    @EnableMethodSecurity
    static class MethodSecurityConfig {
    }

    @TestConfiguration
    static class TestBeansConfig {
        @Bean
        @Primary
        CookieCsrfTokenRepository cookieCsrfTokenRepository() {
            return new CookieCsrfTokenRepository();
        }

        @Bean
        SecurityErrorHandler securityErrorHandler(JsonMapper jsonMapper) {
            return new SecurityErrorHandler(jsonMapper);
        }
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private ReporteService reporteService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private DatabaseJwtAuthenticationConverter databaseJwtAuthenticationConverter;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor adminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor clienteJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENTE"));
    }

    @Test
    void consultasAdmin_responden200EnLosSeisReportes() throws Exception {
        PeriodoReporteResponse periodo = new PeriodoReporteResponse(2026, 12);
        when(reporteService.obtenerReporteIngresos(2026, 12))
                .thenReturn(new ReporteIngresosResponse(periodo, List.of(),
                        new ResumenIngresosReporte(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)));
        when(reporteService.obtenerReporteDevoluciones(2026, 12))
                .thenReturn(new ReporteDevolucionesResponse(periodo, List.of(),
                        new ResumenDevolucionesReporte(0, BigDecimal.ZERO, BigDecimal.ZERO)));
        when(reporteService.obtenerReporteReservas(2026, 12))
                .thenReturn(new ReporteReservasResponse(periodo, List.of(),
                        new ResumenReservasReporte(0, 0, BigDecimal.ZERO)));
        when(reporteService.obtenerReportePagos(2026, 12))
                .thenReturn(new ReportePagosResponse(periodo, List.of(),
                        new ResumenPagosReporte(0, 0, 0, 0)));
        when(reporteService.obtenerReportePaquetes(2026, 12))
                .thenReturn(new ReportePaquetesResponse(periodo, List.of(),
                        new ResumenPaquetesReporte(0, 0, BigDecimal.ZERO)));
        when(reporteService.obtenerReporteDestinos(2026, 12))
                .thenReturn(new ReporteDestinosResponse(periodo, List.of(),
                        new ResumenDestinosReporte(0, 0, BigDecimal.ZERO)));

        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reportes/devoluciones?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reportes/reservas?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reportes/pagos?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reportes/paquetes?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reportes/destinos?anio=2026&mes=12").with(adminJwt())).andExpect(status().isOk());
    }

    @Test
    void exportar_devuelveCabecerasYArchivo() throws Exception {
        when(reporteService.exportar(TipoReporte.INGRESOS, 2026, 12, FormatoReporte.XLSX))
                .thenReturn(new ArchivoReporteResponse(
                        new byte[]{1, 2, 3},
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "reporte_ingresos_2026_12.xlsx"
                ));

        mockMvc.perform(get("/api/admin/reportes/INGRESOS/exportar?anio=2026&mes=12").with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"reporte_ingresos_2026_12.xlsx\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void parametrosInvalidos_responden400() throws Exception {
        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=2026&mes=0").with(adminJwt())).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=2026&mes=13").with(adminJwt())).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=1999&mes=12").with(adminJwt())).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/reportes/INVALIDO/exportar?anio=2026&mes=12").with(adminJwt())).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/reportes/INGRESOS/exportar?anio=2026&mes=12&formato=PDF").with(adminJwt())).andExpect(status().isBadRequest());
    }

    @Test
    void rolNoAdmin_responde403() throws Exception {
        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=2026&mes=12").with(clienteJwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    void sinAutenticacion_responde401() throws Exception {
        mockMvc.perform(get("/api/admin/reportes/ingresos?anio=2026&mes=12"))
                .andExpect(status().isUnauthorized());
    }
}