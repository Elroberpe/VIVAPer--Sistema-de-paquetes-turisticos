package com.visiontour.pago.service;
import com.visiontour.common.exception.ArchivoDemasiadoGrandeException;
import com.visiontour.common.exception.FormatoArchivoNoSoportadoException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import java.util.Iterator;
import javax.imageio.ImageReader;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ComprobanteStorageServiceTest {

    @TempDir
    Path directorioTemporal;

    @Test
    void debeGuardarImagenPngValida() throws Exception {

        BufferedImage imagen = new BufferedImage(
                100, 100, BufferedImage.TYPE_INT_RGB
        );

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "comprobante.png",
                "image/png",
                salida.toByteArray()
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        String nombreGenerado = servicio.guardar(archivo);

        assertNotNull(nombreGenerado);
        assertTrue(nombreGenerado.endsWith(".png"));
        assertTrue(Files.exists(
                directorioTemporal.resolve(nombreGenerado)
        ));
    }
    @Test
    void debeRechazarArchivoVacio() {

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "vacio.png",
                "image/png",
                new byte[0]
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                SolicitudInvalidaException.class,
                () -> servicio.guardar(archivo)
        );
    }
    @Test
    void debeRechazarArchivoMayorA5MiB() {

        byte[] contenido = new byte[5 * 1024 * 1024 + 1];

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "grande.png",
                "image/png",
                contenido
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                ArchivoDemasiadoGrandeException.class,
                () -> servicio.guardar(archivo)
        );
    }
    @Test
    void debeRechazarExtensionNoPermitida() {

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "documento.pdf",
                "application/pdf",
                "contenido de prueba".getBytes()
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                FormatoArchivoNoSoportadoException.class,
                () -> servicio.guardar(archivo)
        );
    }
    @Test
    void debeRechazarImagenCorrupta() {

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "imagen.png",
                "image/png",
                "esto no es una imagen".getBytes()
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                SolicitudInvalidaException.class,
                () -> servicio.guardar(archivo)
        );
    }
    @Test
    void debeRecuperarImagenGuardada() throws Exception {

        BufferedImage imagen = new BufferedImage(
                100, 100, BufferedImage.TYPE_INT_RGB
        );

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", salida);

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "comprobante.png",
                "image/png",
                salida.toByteArray()
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        String nombreArchivo = servicio.guardar(archivo);

        var recurso = servicio.cargar(nombreArchivo).archivo();

        assertTrue(recurso.exists());
        assertTrue(recurso.isReadable());
        try (var entrada = recurso.getInputStream()) {
            assertArrayEquals(
                    salida.toByteArray(),
                    entrada.readAllBytes()
            );
        }
    }
    @Test
    void debeObtenerMimeCorrecto() throws Exception {
        ComprobanteStorageService servicio = new ComprobanteStorageService(directorioTemporal.toString());
        for (String formato : new String[] {"jpg", "png"}) {
            BufferedImage imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(imagen, formato, salida));
            String mime = formato.equals("jpg") ? "image/jpeg" : "image/png";
            String nombre = servicio.guardar(new MockMultipartFile(
                    "comprobante", "comprobante." + formato, mime, salida.toByteArray()));
            assertEquals(mime, servicio.cargar(nombre).tipoMime());
        }
        try (var entrada = getClass().getClassLoader().getResourceAsStream("prueba.webp")) {
            assertNotNull(entrada, "No se encontro prueba.webp");
            String nombre = servicio.guardar(new MockMultipartFile(
                    "comprobante", "comprobante.webp", "image/webp", entrada.readAllBytes()));
            assertEquals("image/webp", servicio.cargar(nombre).tipoMime());
        }
    }
    @Test
    void debeRechazarNombreDeArchivoInvalido() {

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                SolicitudInvalidaException.class,
                () -> servicio.cargar("../../archivo.png")
        );
    }
    @Test
    void debeRechazarArchivoInexistente() {

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.cargar(
                        "12345678-1234-1234-1234-123456789012.png"
                )
        );
    }
    @Test
    void debeReconocerLectorWebp() {

        Iterator<ImageReader> lectores =
                ImageIO.getImageReadersByFormatName("webp");

        assertTrue(
                lectores.hasNext(),
                "Debe existir un lector ImageIO para WEBP"
        );
    }

    @Test
    void debeGuardarImagenWebpReal() throws Exception {

        byte[] contenido;

        try (var entrada = getClass()
                .getClassLoader()
                .getResourceAsStream("prueba.webp")) {

            assertNotNull(entrada, "No se encontró prueba.webp");
            contenido = entrada.readAllBytes();
        }

        MockMultipartFile archivo = new MockMultipartFile(
                "comprobante",
                "prueba.webp",
                "image/webp",
                contenido
        );

        ComprobanteStorageService servicio =
                new ComprobanteStorageService(
                        directorioTemporal.toString()
                );

        String nombreArchivo = servicio.guardar(archivo);

        assertTrue(nombreArchivo.endsWith(".webp"));

        assertTrue(
                Files.exists(directorioTemporal.resolve(nombreArchivo))
        );
    }

}
