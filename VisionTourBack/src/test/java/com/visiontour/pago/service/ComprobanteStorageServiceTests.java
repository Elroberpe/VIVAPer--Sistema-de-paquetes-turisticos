package com.visiontour.pago.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.visiontour.common.exception.ArchivoDemasiadoGrandeException;
import com.visiontour.common.exception.FormatoArchivoNoSoportadoException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ComprobanteStorageServiceTests {

    @TempDir
    Path tempDir;

    private ComprobanteStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new ComprobanteStorageService(tempDir.toString());
    }

    @AfterEach
    void limpiarSincronizacion() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void guardaYCargaImagenJpgValidaConMimeFijo() throws IOException {
        byte[] jpg = crearImagenBytes("jpg");
        MockMultipartFile archivo = new MockMultipartFile("comprobante", "voucher.jpeg", "image/jpeg", jpg);

        String rutaRelativa = storageService.guardar(archivo);

        assertThat(rutaRelativa).endsWith(".jpg").doesNotContain("voucher");
        assertThat(Files.exists(tempDir.resolve(rutaRelativa))).isTrue();

        ComprobanteArchivoResponse respuesta = storageService.cargar(rutaRelativa);
        assertThat(respuesta.tipoMime()).isEqualTo("image/jpeg");
        assertThat(respuesta.archivo().exists()).isTrue();
    }

    @Test
    void guardaYCargaImagenPngValida() throws IOException {
        byte[] png = crearImagenBytes("png");
        MockMultipartFile archivo = new MockMultipartFile("comprobante", "captura.png", "image/png", png);

        String rutaRelativa = storageService.guardar(archivo);

        assertThat(rutaRelativa).endsWith(".png");
        ComprobanteArchivoResponse respuesta = storageService.cargar(rutaRelativa);
        assertThat(respuesta.tipoMime()).isEqualTo("image/png");
    }

    @Test
    void guardaYCargaImagenWebpValidaConImageioWebp() throws IOException {
        byte[] webp = crearWebp1x1Valido();
        MockMultipartFile archivo = new MockMultipartFile("comprobante", "comprobante.webp", "image/webp", webp);

        String rutaRelativa = storageService.guardar(archivo);

        assertThat(rutaRelativa).endsWith(".webp");
        ComprobanteArchivoResponse respuesta = storageService.cargar(rutaRelativa);
        assertThat(respuesta.tipoMime()).isEqualTo("image/webp");
        assertThat(respuesta.archivo().exists()).isTrue();
    }

    @Test
    void rechazaArchivoNuloOVacioCon400() {
        assertThatThrownBy(() -> storageService.guardar(null))
                .isInstanceOf(SolicitudInvalidaException.class);

        MockMultipartFile vacio = new MockMultipartFile("comprobante", "vacio.png", "image/png", new byte[0]);
        assertThatThrownBy(() -> storageService.guardar(vacio))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void rechazaArchivoMayorA5MiBCon413() {
        byte[] excedido = new byte[(int) ComprobanteStorageService.MAX_TAMANO_BYTES + 1];
        MockMultipartFile archivo = new MockMultipartFile("comprobante", "grande.png", "image/png", excedido);

        assertThatThrownBy(() -> storageService.guardar(archivo))
                .isInstanceOf(ArchivoDemasiadoGrandeException.class);
    }

    @Test
    void rechazaExtensionNoPermitidaOMimeFalsoCon415() throws IOException {
        byte[] png = crearImagenBytes("png");

        MockMultipartFile extensionPdf = new MockMultipartFile("comprobante", "doc.pdf", "application/pdf", png);
        assertThatThrownBy(() -> storageService.guardar(extensionPdf))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);

        MockMultipartFile mimeFalso = new MockMultipartFile("comprobante", "foto.png", "text/plain", png);
        assertThatThrownBy(() -> storageService.guardar(mimeFalso))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);

        MockMultipartFile contenidoPngConExtensionJpg =
                new MockMultipartFile("comprobante", "falso.jpg", "image/jpeg", png);
        assertThatThrownBy(() -> storageService.guardar(contenidoPngConExtensionJpg))
                .isInstanceOf(FormatoArchivoNoSoportadoException.class);
    }

    @Test
    void rechazaImagenCorruptaCon400() {
        byte[] basura = "contenido no decodificable".getBytes();
        MockMultipartFile corrupto = new MockMultipartFile("comprobante", "roto.jpg", "image/jpeg", basura);

        assertThatThrownBy(() -> storageService.guardar(corrupto))
                .isInstanceOf(SolicitudInvalidaException.class);
    }

    @Test
    void previenePathTraversalYArchivoInexistenteAlCargar() {
        assertThatThrownBy(() -> storageService.cargar("../secreto.jpg"))
                .isInstanceOf(SolicitudInvalidaException.class);

        assertThatThrownBy(() -> storageService.cargar("inexistente.png"))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void eliminaArchivoNuevoSiLaTransaccionHaceRollbackYLoConservaEnCommit() throws IOException {
        TransactionSynchronizationManager.initSynchronization();
        byte[] png = crearImagenBytes("png");
        MockMultipartFile archivo = new MockMultipartFile("comprobante", "tx.png", "image/png", png);

        String rutaRollback = storageService.guardar(archivo);
        Path pathRollback = tempDir.resolve(rutaRollback);
        assertThat(Files.exists(pathRollback)).isTrue();

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        assertThat(Files.exists(pathRollback)).isFalse();

        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();

        String rutaCommit = storageService.guardar(archivo);
        Path pathCommit = tempDir.resolve(rutaCommit);
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }
        assertThat(Files.exists(pathCommit)).isTrue();
    }

    private byte[] crearImagenBytes(String formato) throws IOException {
        BufferedImage img = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 2, 2);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, formato, out);
        return out.toByteArray();
    }

    // Imagen WEBP VP8 mínima de 1x1 píxel válida para probar el plugin imageio-webp sin encoder externo.
    private byte[] crearWebp1x1Valido() {
        return new byte[] {
            0x52, 0x49, 0x46, 0x46, 0x1A, 0x00, 0x00, 0x00,
            0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38, 0x4C,
            0x0E, 0x00, 0x00, 0x00, 0x2F, 0x00, 0x00, 0x00,
            0x10, 0x07, 0x10, 0x11, 0x11, (byte) 0x88, (byte) 0x88, (byte) 0xFE,
            0x07, 0x00
        };
    }
}
