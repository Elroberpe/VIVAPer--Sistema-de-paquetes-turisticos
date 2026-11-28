package com.visiontour.sprint2;

import com.visiontour.destino.entity.Destino;
import com.visiontour.destino.repository.DestinoRepository;
import com.visiontour.pago.repository.PagoComprobanteRepository;
import com.visiontour.pago.repository.PagoRepository;
import com.visiontour.paquete.repository.PaqueteRepository;
import com.visiontour.paquete.repository.SalidaProgramadaRepository;
import com.visiontour.proveedor.entity.Proveedor;
import com.visiontour.proveedor.entity.ProveedorServicio;
import com.visiontour.proveedor.repository.ProveedorRepository;
import com.visiontour.proveedor.repository.ProveedorServicioRepository;
import com.visiontour.reserva.repository.ReservaDecisionRepository;
import com.visiontour.reserva.repository.ReservaRepository;
import com.visiontour.reserva.service.DisponibilidadSalidaService;
import com.visiontour.reserva.service.ReservaService;
import com.visiontour.security.jwt.AccessTokenService;
import com.visiontour.servicio.entity.Servicio;
import com.visiontour.servicio.repository.ServicioRepository;
import com.visiontour.support.JwtTestInitializer;
import com.visiontour.usuario.entity.Usuario;
import com.visiontour.usuario.enums.EstadoUsuario;
import com.visiontour.usuario.enums.RolNombre;
import com.visiontour.usuario.repository.RolRepository;
import com.visiontour.usuario.repository.UsuarioRepository;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base común para las pruebas E2E conjuntas del Sprint 2 sin transacción envolvente,
 * permitiendo validar commits reales, bloqueos, compensación de archivos y reloj controlado en Lima.
 */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = JwtTestInitializer.class)
abstract class Sprint2E2EBase {

    protected static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");
    protected static final LocalDateTime AHORA_INICIAL = LocalDateTime.of(2026, 12, 20, 10, 0, 0);

    @Autowired protected WebApplicationContext context;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PlatformTransactionManager transactionManager;
    @Autowired protected JsonMapper jsonMapper;
    @Autowired protected AccessTokenService accessTokenService;
    @Autowired protected UsuarioRepository usuarioRepository;
    @Autowired protected RolRepository rolRepository;
    @Autowired protected DestinoRepository destinoRepository;
    @Autowired protected ProveedorRepository proveedorRepository;
    @Autowired protected ServicioRepository servicioRepository;
    @Autowired protected ProveedorServicioRepository proveedorServicioRepository;
    @Autowired protected PaqueteRepository paqueteRepository;
    @Autowired protected SalidaProgramadaRepository salidaProgramadaRepository;
    @Autowired protected ReservaRepository reservaRepository;
    @Autowired protected ReservaDecisionRepository reservaDecisionRepository;
    @Autowired protected PagoRepository pagoRepository;
    @Autowired protected PagoComprobanteRepository pagoComprobanteRepository;
    @Autowired protected DisponibilidadSalidaService disponibilidadSalidaService;
    @Autowired protected ReservaService reservaService;

    @MockitoBean
    protected Clock clock;

    @Value("${app.paquetes.storage-dir}")
    protected String paquetesStorageDir;

    @Value("${app.pagos.storage-dir}")
    protected String pagosStorageDir;

    protected MockMvc mockMvc;
    protected Path dirPaquetes;
    protected Path dirPagos;

    protected Long adminId;
    protected Long cliente1Id;
    protected Long cliente2Id;
    protected String tokenAdmin;
    protected String tokenCliente1;
    protected String tokenCliente2;

    protected Long destinoId;
    protected Long servicioTransporteId;
    protected Long servicioGuiaId;
    protected Long proveedorAId;
    protected Long proveedorBId;
    protected Long psTransporteAId;
    protected Long psTransporteBId;
    protected Long psGuiaAId;

    protected final List<Long> paqueteIdsCreados = new ArrayList<>();
    protected final List<Long> usuarioIdsCreados = new ArrayList<>();

    @BeforeEach
    void prepararEntornoE2E() throws IOException {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        dirPaquetes = Paths.get(paquetesStorageDir).toAbsolutePath().normalize();
        dirPagos = Paths.get(pagosStorageDir).toAbsolutePath().normalize();
        Files.createDirectories(dirPaquetes);
        Files.createDirectories(dirPagos);

        // Limpiamos archivos previos en almacenamiento de pruebas para contar huérfanos con precisión.
        limpiarDirectorio(dirPaquetes);
        limpiarDirectorio(dirPagos);
        fijarAhora(AHORA_INICIAL);

        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        adminId = crearUsuario("Admin", "QA", "adm_" + sufijo, RolNombre.ADMIN);
        cliente1Id = crearUsuario("Lucia", "Rios", "cli1_" + sufijo, RolNombre.CLIENTE);
        cliente2Id = crearUsuario("Mateo", "Vega", "cli2_" + sufijo, RolNombre.CLIENTE);
        tokenAdmin = accessTokenService.generar(adminId);
        tokenCliente1 = accessTokenService.generar(cliente1Id);
        tokenCliente2 = accessTokenService.generar(cliente2Id);

        Destino destino = destinoRepository.saveAndFlush(Destino.builder()
                .nombre("Cusco QA " + sufijo)
                .ubicacion("Cusco, Perú")
                .subtitulo("Valle Sagrado")
                .descripcion("Destino para pruebas integradas del Sprint 2")
                .estado(true)
                .build());
        destinoId = destino.getIdDestino();

        Servicio transporte = servicioRepository.saveAndFlush(Servicio.builder()
                .nombre("Transporte Turístico " + sufijo)
                .descripcion("Traslado privado")
                .estado(true)
                .build());
        servicioTransporteId = transporte.getIdServicio();

        Servicio guia = servicioRepository.saveAndFlush(Servicio.builder()
                .nombre("Guía Oficial " + sufijo)
                .descripcion("Guía bilingüe")
                .estado(true)
                .build());
        servicioGuiaId = guia.getIdServicio();

        // Dos proveedores que ofrecen el mismo servicio de transporte para probar deduplicación pública.
        Proveedor provA = crearProveedor("Turismo A " + sufijo, List.of(transporte, guia));
        Proveedor provB = crearProveedor("Turismo B " + sufijo, List.of(transporte));
        proveedorAId = provA.getIdProveedor();
        proveedorBId = provB.getIdProveedor();

        List<ProveedorServicio> activas = proveedorServicioRepository.findActivasConProveedorYServicio();
        psTransporteAId = buscarPsId(activas, proveedorAId, servicioTransporteId);
        psTransporteBId = buscarPsId(activas, proveedorBId, servicioTransporteId);
        psGuiaAId = buscarPsId(activas, proveedorAId, servicioGuiaId);
    }

    @AfterEach
    void limpiarDatosE2E() throws IOException {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            // Eliminamos en orden inverso a las claves foráneas para dejar la BD limpia entre pruebas.
            jdbc.update("DELETE FROM pago_comprobantes");
            jdbc.update("DELETE FROM pagos");
            jdbc.update("DELETE FROM reserva_decisiones");
            jdbc.update("DELETE FROM reservas");
            jdbc.update("DELETE FROM salidas_programadas");
            jdbc.update("DELETE FROM paquete_itinerarios");
            jdbc.update("DELETE FROM paquete_servicios");
            jdbc.update("DELETE FROM paquetes");
            jdbc.update("DELETE FROM proveedor_servicio WHERE id_proveedor IN (?, ?)", proveedorAId, proveedorBId);
            jdbc.update("DELETE FROM proveedores WHERE id_proveedor IN (?, ?)", proveedorAId, proveedorBId);
            jdbc.update("DELETE FROM servicios WHERE id_servicio IN (?, ?)", servicioTransporteId, servicioGuiaId);
            jdbc.update("DELETE FROM destinos WHERE id_destino = ?", destinoId);
            for (Long uid : usuarioIdsCreados) {
                jdbc.update("DELETE FROM usuarios WHERE id = ?", uid);
            }
        });
        limpiarDirectorio(dirPaquetes);
        limpiarDirectorio(dirPagos);
    }

    // Fija el reloj controlado en America/Lima y renueva los JWT de prueba para el nuevo instante simulado.
    protected void fijarAhora(LocalDateTime fechaHoraLima) {
        when(clock.getZone()).thenReturn(ZONA_LIMA);
        when(clock.instant()).thenReturn(fechaHoraLima.atZone(ZONA_LIMA).toInstant());
        if (adminId != null) {
            tokenAdmin = accessTokenService.generar(adminId);
            tokenCliente1 = accessTokenService.generar(cliente1Id);
            tokenCliente2 = accessTokenService.generar(cliente2Id);
        }
    }

    protected long contarArchivos(Path directorio) throws IOException {
        if (!Files.exists(directorio)) {
            return 0L;
        }
        try (Stream<Path> archivos = Files.list(directorio)) {
            return archivos.filter(Files::isRegularFile).count();
        }
    }

    protected JsonNode crearPaquetePublicado(
            String nombre,
            BigDecimal precio,
            LocalDate fechaSalida,
            int cuposTotales,
            List<Long> proveedorServicioIds,
            String nombreArchivo,
            String mime,
            byte[] imagenBytes) throws Exception {

        String serviciosJson = proveedorServicioIds.stream()
                .map(id -> "{\"proveedorServicioId\":" + id + "}")
                .collect(Collectors.joining(","));

        String datosJson = """
                {
                  "nombre": "%s",
                  "subtitulo": "Experiencia completa",
                  "descripcion": "Paquete turístico de prueba E2E",
                  "destinoId": %d,
                  "precio": %s,
                  "duracionDias": 2,
                  "servicios": [%s],
                  "itinerario": [
                    {"numeroDia": 1, "descripcion": "Recepción y traslado"},
                    {"numeroDia": 2, "descripcion": "Visita guiada"}
                  ],
                  "salidas": [{"fechaSalida": "%s", "cuposTotales": %d}]
                }
                """.formatted(nombre, destinoId, precio.toPlainString(), serviciosJson, fechaSalida, cuposTotales);

        var partDatos = new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
                datosJson.getBytes(StandardCharsets.UTF_8));
        var partImagen = new MockMultipartFile("imagen", nombreArchivo, mime, imagenBytes);

        String cuerpo = mockMvc.perform(multipart("/api/paquetes")
                        .file(partDatos)
                        .file(partImagen)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode nodo = jsonMapper.readTree(cuerpo);
        paqueteIdsCreados.add(nodo.get("id").asLong());
        return nodo;
    }

    protected ResultActions crearReservaHttp(
            String token,
            long salidaId,
            int personas,
            BigDecimal precioConsultado,
            String metodoPago,
            String nombreArchivo,
            String mime,
            byte[] comprobanteBytes) throws Exception {

        String datosJson = """
                {
                  "salidaId": %d,
                  "cantidadPersonas": %d,
                  "precioUnitarioConsultado": %s,
                  "metodoPago": "%s"
                }
                """.formatted(salidaId, personas, precioConsultado.toPlainString(), metodoPago);

        var partDatos = new MockMultipartFile("datos", "", MediaType.APPLICATION_JSON_VALUE,
                datosJson.getBytes(StandardCharsets.UTF_8));
        var partComprobante = new MockMultipartFile("comprobante", nombreArchivo, mime, comprobanteBytes);

        var req = multipart("/api/reservas").file(partDatos).file(partComprobante);
        if (token != null) {
            req.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mockMvc.perform(req);
    }

    protected ResultActions aprobarPagoHttp(long reservaId, int numeroVersion, String cuenta,
                                            String referencia, BigDecimal importe) throws Exception {
        String body = """
                {
                  "numeroVersion": %d,
                  "movimiento": {
                    "cuentaReceptora": "%s",
                    "referenciaOperacion": "%s",
                    "importeVerificado": %s
                  }
                }
                """.formatted(numeroVersion, cuenta, referencia, importe.toPlainString());
        return mockMvc.perform(patch("/api/reservas/" + reservaId + "/aprobar")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    protected ResultActions observarPagoHttp(long reservaId, int numeroVersion, String motivo,
                                             boolean requiereRevisionManual) throws Exception {
        String body = """
                {
                  "motivo": "%s",
                  "requiereRevisionManual": %s,
                  "numeroVersion": %d
                }
                """.formatted(motivo, requiereRevisionManual, numeroVersion);
        return mockMvc.perform(patch("/api/reservas/" + reservaId + "/observar")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    protected ResultActions reenviarComprobanteHttp(String token, long reservaId, String metodoPago,
                                                    String nombreArchivo, String mime, byte[] contenido) throws Exception {
        var partComprobante = new MockMultipartFile("comprobante", nombreArchivo, mime, contenido);
        return mockMvc.perform(multipart(HttpMethod.PUT, "/api/reservas/" + reservaId + "/comprobante")
                .file(partComprobante)
                .param("metodoPago", metodoPago)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    protected ResultActions resolverPagoHttp(long reservaId, String decision, int numeroVersion, String motivo,
                                             String cuenta, String referencia, BigDecimal importe) throws Exception {
        String movimientoJson = cuenta == null ? "null" : """
                {
                  "cuentaReceptora": "%s",
                  "referenciaOperacion": "%s",
                  "importeVerificado": %s
                }
                """.formatted(cuenta, referencia, importe.toPlainString());

        String body = """
                {
                  "decision": "%s",
                  "numeroVersion": %d,
                  "motivo": "%s",
                  "movimiento": %s
                }
                """.formatted(decision, numeroVersion, motivo, movimientoJson);
        return mockMvc.perform(patch("/api/reservas/" + reservaId + "/resolver")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    protected ResultActions retenerReservaHttp(long reservaId, String motivo) throws Exception {
        return mockMvc.perform(patch("/api/reservas/" + reservaId + "/retener")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"" + motivo + "\"}"));
    }

    protected ResultActions cambiarEstadoPaqueteHttp(long paqueteId, String estado) throws Exception {
        return mockMvc.perform(patch("/api/paquetes/" + paqueteId + "/estado")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"" + estado + "\"}"));
    }

    protected byte[] crearImagenReal(String formato) throws IOException {
        if ("webp".equalsIgnoreCase(formato)) {
            return Base64.getDecoder().decode(
                    "UklGRjoAAABXRUJQVlA4IC4AAACQAQCdASoEAAQAAUAmJaACdLoAA5gA/vtV4/+lwf/S4P/pcH/pcH8bss4bpAAA");
        }
        BufferedImage imagen = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagen.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 8, 8);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(imagen, formato, baos);
        return baos.toByteArray();
    }

    private Long crearUsuario(String nombre, String apellido, String username, RolNombre rol) {
        Usuario u = usuarioRepository.saveAndFlush(new Usuario(
                nombre, apellido, username, "999888777",
                username + "@vivaair.test", "ClaveSegura2026!",
                EstadoUsuario.ACTIVO, rolRepository.findByNombre(rol).orElseThrow()
        ));
        usuarioIdsCreados.add(u.getId());
        return u.getId();
    }

    private Proveedor crearProveedor(String nombre, List<Servicio> servicios) {
        Proveedor p = new Proveedor();
        p.setRuc("20" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1_000_000_000)));
        p.setNombre(nombre);
        p.setEncargado("Responsable QA");
        p.setTelefono("999000111");
        p.setEstado(true);
        p.getServicios().addAll(servicios);
        return proveedorRepository.saveAndFlush(p);
    }

    private Long buscarPsId(List<ProveedorServicio> lista, Long provId, Long servId) {
        return lista.stream()
                .filter(ps -> ps.getProveedor().getIdProveedor().equals(provId)
                        && ps.getServicio().getIdServicio().equals(servId))
                .findFirst()
                .orElseThrow()
                .getId();
    }

    private void limpiarDirectorio(Path directorio) throws IOException {
        if (!Files.exists(directorio)) {
            return;
        }
        try (Stream<Path> rutas = Files.list(directorio)) {
            for (Path p : rutas.toList()) {
                if (Files.isRegularFile(p)) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }
}
