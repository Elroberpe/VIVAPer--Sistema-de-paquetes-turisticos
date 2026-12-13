package com.visiontour.paquete.service;

import com.visiontour.common.exception.ArchivoDemasiadoGrandeException;
import com.visiontour.common.exception.FormatoArchivoNoSoportadoException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaqueteImagenStorageServiceTests {

    @TempDir
    Path tempDir;

    private PaqueteImagenStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new PaqueteImagenStorageService(tempDir.toString());
    }

    @Test
    void reemplazoConservaLaImagenAnteriorHastaConfirmarLaTransaccion() throws IOException {
        var foto = new MockMultipartFile("imagen", "foto.png", "image/png", crearImagen("png"));
        String anterior = storageService.guardar(foto);
        for (boolean confirmar : new boolean[]{false, true}) {
            TransactionSynchronizationManager.initSynchronization();
            try {
                String nueva = storageService.guardar(foto);
                storageService.programarEliminacionTrasCommit(anterior);
                assertThat(tempDir.resolve(anterior)).exists();
                var callbacks = TransactionSynchronizationManager.getSynchronizations();
                if (confirmar) callbacks.forEach(TransactionSynchronization::afterCommit);
                callbacks.forEach(callback -> callback.afterCompletion(confirmar
                        ? TransactionSynchronization.STATUS_COMMITTED : TransactionSynchronization.STATUS_ROLLED_BACK));
                assertThat(Files.exists(tempDir.resolve(anterior))).isEqualTo(!confirmar);
                assertThat(Files.exists(tempDir.resolve(nueva))).isEqualTo(confirmar);
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        }
    }

    @Test
    void guardaYCargaImagenJpgRealConMimeFijo() throws IOException {
        byte[] jpg = crearImagen("jpg");
        var archivo = new MockMultipartFile("imagen", "foto.jpeg", "image/jpeg", jpg);

        String referencia = storageService.guardar(archivo);

        assertThat(referencia).endsWith(".jpg");
        assertThat(Files.exists(tempDir.resolve(referencia))).isTrue();

        PaqueteImagenResponse recurso = storageService.cargar(referencia);
        assertThat(recurso.tipoMime()).isEqualTo("image/jpeg");
        assertThat(recurso.archivo().exists()).isTrue();
    }

    @Test
    void guardaYCargaImagenPngRealConMimeFijo() throws IOException {
        byte[] png = crearImagen("png");
        var archivo = new MockMultipartFile("imagen", "portada.png", "image/png", png);

        String referencia = storageService.guardar(archivo);

        assertThat(referencia).endsWith(".png");
        PaqueteImagenResponse recurso = storageService.cargar(referencia);
        assertThat(recurso.tipoMime()).isEqualTo("image/png");
    }

    @Test
    void guardaYCargaImagenWebpRealGraciasAImageioWebp() throws IOException {
        byte[] webp = crearImagen("webp");
        var archivo = new MockMultipartFile("imagen", "cusco.webp", "image/webp", webp);

        String referencia = storageService.guardar(archivo);

        assertThat(referencia).endsWith(".webp");
        PaqueteImagenResponse recurso = storageService.cargar(referencia);
        assertThat(recurso.tipoMime()).isEqualTo("image/webp");
    }

    @Test
    void rechazaArchivoFaltanteOVacioCon400() {
        var vacio = new MockMultipartFile("imagen", "vacio.jpg", "image/jpeg", new byte[0]);

        assertThatThrownBy(() -> storageService.guardar(null))
                .isInstanceOf(SolicitudInvalidaException.class);
        assertThatThrownBy(() -> storageService.guardar(vacio))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void rechazaArchivoMayorA5MibCon413() {
        byte[] excedido = new byte[(int) PaqueteImagenStorageService.MAX_TAMANO_BYTES + 1];
        var archivo = new MockMultipartFile("imagen", "grande.jpg", "image/jpeg", excedido);

        assertThatThrownBy(() -> storageService.guardar(archivo))
                .isInstanceOf(ArchivoDemasiadoGrandeException.class);
    }

    @Test
    void rechazaExtensionOMimeNoPermitidoCon415() throws IOException {
        byte[] png = crearImagen("png");
        var extensionMala = new MockMultipartFile("imagen", "portada.gif", "image/gif", png);
        var mimeFalso = new MockMultipartFile("imagen", "portada.png", "text/plain", png);
        var extensionFalsa = new MockMultipartFile("imagen", "portada.jpg", "image/jpeg", png);

        assertThatThrownBy(() -> storageService.guardar(extensionMala))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);
        assertThatThrownBy(() -> storageService.guardar(mimeFalso))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);
        assertThatThrownBy(() -> storageService.guardar(extensionFalsa))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);
    }

    @Test
    void rechazaContenidoCorruptoCon400YTextoDisfrazadoCon415() throws IOException {
        byte[] texto = "no soy una imagen".getBytes();
        var disfrazado = new MockMultipartFile("imagen", "falsa.jpg", "image/jpeg", texto);

        assertThatThrownBy(() -> storageService.guardar(disfrazado))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);

        byte[] png = crearImagen("png");
        byte[] corrupto = new byte[12];
        System.arraycopy(png, 0, corrupto, 0, 12);
        var archivoCorrupto = new MockMultipartFile("imagen", "roto.png", "image/png", corrupto);

        assertThatThrownBy(() -> storageService.guardar(archivoCorrupto))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void previenePathTraversalAlCargar() {
        assertThatThrownBy(() -> storageService.cargar("../secreto.jpg"))
                .isInstanceOf(SolicitudInvalidaException.class);
        assertThatThrownBy(() -> storageService.cargar("inexistente.jpg"))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void eliminaArchivoGuardadoSiTransaccionHaceRollbackOQuedaDesconocida() throws IOException {
        byte[] png = crearImagen("png");
        var archivoRollback = new MockMultipartFile("imagen", "rollback.png", "image/png", png);
        var archivoDesconocido = new MockMultipartFile("imagen", "unknown.png", "image/png", png);
        var archivoConfirmado = new MockMultipartFile("imagen", "commit.png", "image/png", png);

        TransactionSynchronizationManager.initSynchronization();
        try {
            String refRollback = storageService.guardar(archivoRollback);
            Path rutaRollback = tempDir.resolve(refRollback);
            assertThat(Files.exists(rutaRollback)).isTrue();
            TransactionSynchronizationManager.getSynchronizations().get(0)
                    .afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertThat(Files.exists(rutaRollback)).isFalse();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        TransactionSynchronizationManager.initSynchronization();
        try {
            String refUnknown = storageService.guardar(archivoDesconocido);
            Path rutaUnknown = tempDir.resolve(refUnknown);
            TransactionSynchronizationManager.getSynchronizations().get(0)
                    .afterCompletion(TransactionSynchronization.STATUS_UNKNOWN);
            assertThat(Files.exists(rutaUnknown)).isFalse();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        TransactionSynchronizationManager.initSynchronization();
        try {
            String refCommit = storageService.guardar(archivoConfirmado);
            Path rutaCommit = tempDir.resolve(refCommit);
            TransactionSynchronizationManager.getSynchronizations().get(0)
                    .afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            assertThat(Files.exists(rutaCommit)).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private byte[] crearImagen(String formato) throws IOException {
        if ("webp".equals(formato)) {
            return Base64.getDecoder().decode(
                    "UklGRjoAAABXRUJQVlA4IC4AAACQAQCdASoEAAQAAUAmJaACdLoAA5gA/vtV4/+lwf/S4P/pcH/pcH8bss4bpAAA");
        }
        BufferedImage imagen = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = imagen.createGraphics();
        graphics.setColor(Color.BLUE);
        graphics.fillRect(0, 0, 8, 8);
        graphics.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        boolean escrito = ImageIO.write(imagen, formato, baos);
        assertThat(escrito).as("ImageIO debe soportar formato " + formato).isTrue();
        return baos.toByteArray();
    }
}
