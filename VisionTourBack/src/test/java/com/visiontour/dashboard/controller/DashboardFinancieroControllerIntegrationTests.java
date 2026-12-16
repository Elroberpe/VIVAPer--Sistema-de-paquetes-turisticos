package com.visiontour.dashboard.controller;

import com.visiontour.dashboard.repository.DashboardFinancieroRepository;
import com.visiontour.support.JwtTestInitializer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard-financiero-http;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "app.devoluciones.storage-dir=./target/test-storage/dashboard-http"
})
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
class DashboardFinancieroControllerIntegrationTests {

    private static final String INGRESOS =
            "/api/admin/dashboard/ingresos-confirmados";

    private static final String EGRESOS =
            "/api/admin/dashboard/egresos-devoluciones";

    private static final String PERIODO =
            "?anio=2026&mes=12";

    private final LocalDateTime desde =
            LocalDateTime.of(2026, 12, 1, 0, 0);

    private final LocalDateTime hasta =
            LocalDateTime.of(2027, 1, 1, 0, 0);

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private DashboardFinancieroRepository repository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarIngresosConfirmados() throws Exception {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(new BigDecimal("3200.00"));

        mockMvc.perform(get(INGRESOS + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2026))
                .andExpect(jsonPath("$.mes").value(12))
                .andExpect(jsonPath("$.moneda").value("PEN"))
                .andExpect(jsonPath("$.total").value(3200.00))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarEgresosDevoluciones() throws Exception {

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(new BigDecimal("560.00"));

        mockMvc.perform(get(EGRESOS + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anio").value(2026))
                .andExpect(jsonPath("$.mes").value(12))
                .andExpect(jsonPath("$.moneda").value("PEN"))
                .andExpect(jsonPath("$.total").value(560.00))
                .andExpect(jsonPath("$.consultadoEn", endsWith("-05:00")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarCeroSinMovimientos() throws Exception {

        when(repository.sumarIngresosAprobados(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(BigDecimal.ZERO);

        mockMvc.perform(get(INGRESOS + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0.00));

        mockMvc.perform(get(EGRESOS + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0.00));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "?anio=2026",
            "?mes=12",
            "?anio=abc&mes=12",
            "?anio=2026&mes=x",
            "?anio=2019&mes=12",
            "?anio=2101&mes=12",
            "?anio=2026&mes=0",
            "?anio=2026&mes=13"
    })
    @WithMockUser(roles = "ADMIN")
    void debeRechazarParametrosInvalidos(String parametros)
            throws Exception {

        mockMvc.perform(get(INGRESOS + parametros))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(EGRESOS + parametros))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repository);
    }

    @Test
    void debeRequerirAutenticacion() throws Exception {

        mockMvc.perform(get(INGRESOS + PERIODO))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(EGRESOS + PERIODO))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "EMPLEADO"})
    void debeDenegarAccesoARolesNoAutorizados(String rol)
            throws Exception {

        mockMvc.perform(get(INGRESOS + PERIODO)
                        .with(user("usuario").roles(rol)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(EGRESOS + PERIODO)
                        .with(user("usuario").roles(rol)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(repository);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeMantenerEgresosIndependientesSiFallanIngresos()
            throws Exception {

        when(repository.contarPagosAprobadosConConfirmacionInconsistente())
                .thenReturn(1L);

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenReturn(new BigDecimal("300.00"));

        mockMvc.perform(get(INGRESOS + PERIODO))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.total").doesNotExist());

        mockMvc.perform(get(EGRESOS + PERIODO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(300.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void debeRetornarErrorCuandoFallaConsultaDeEgresos()
            throws Exception {

        when(repository.sumarDevolucionesRealizadas(desde, hasta))
                .thenThrow(new IllegalStateException("Error de consulta"));

        mockMvc.perform(get(EGRESOS + PERIODO))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.total").doesNotExist());
    }
}