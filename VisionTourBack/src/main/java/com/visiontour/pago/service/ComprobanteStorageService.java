package com.visiontour.pago.service;

import com.visiontour.pago.exception.ComprobanteInvalidoException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;


@Service
public class ComprobanteStorageService {
    private static final long TAMANO_MAXIMO = 5L * 1024 * 1024;
    private static final System.Logger LOGGER =
            System.getLogger(ComprobanteStorageService.class.getName());

    private final Path directorio;

    public ComprobanteStorageService(
            @Value("${app.pagos.storage-dir}") String rutaDirectorio) {

        this.directorio = Path.of(rutaDirectorio)
                .toAbsolutePath()
                .normalize();
    }
    private void validarArchivo(MultipartFile archivo) {

        if (archivo == null || archivo.isEmpty()) {
            throw new ComprobanteInvalidoException(
                    "Debes adjuntar un comprobante.");
        }

        if (archivo.getSize() > TAMANO_MAXIMO) {
            throw new ComprobanteInvalidoException(
                    "El comprobante no puede superar los 5 MiB.");
        }
    }
    private String obtenerExtension(MultipartFile archivo) {

        String nombre = archivo.getOriginalFilename();

        if (nombre == null || nombre.isBlank()) {
            throw new ComprobanteInvalidoException(
                    "El archivo debe tener una extensión válida.");
        }

        int punto = nombre.lastIndexOf('.');

        if (punto < 0) {
            throw new ComprobanteInvalidoException(
                    "El archivo no tiene extensión.");
        }

        return nombre.substring(punto).toLowerCase(Locale.ROOT);
    }
    private void validarExtension(String extension) {

        if (!extension.equals(".jpg")
                && !extension.equals(".jpeg")
                && !extension.equals(".png")
                && !extension.equals(".webp")) {

            throw new ComprobanteInvalidoException(
                    "Formato no permitido. Usa JPG, PNG o WEBP.");
        }
    }
    private void validarMime(String extension, MultipartFile archivo) {

        String tipoMime = archivo.getContentType();

        String mimeEsperado = switch (extension) {
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".png" -> "image/png";
            case ".webp" -> "image/webp";
            default -> throw new ComprobanteInvalidoException(
                    "Formato no permitido.");
        };

        if (tipoMime == null
                || !mimeEsperado.equalsIgnoreCase(tipoMime.strip())) {

            throw new ComprobanteInvalidoException(
                    "El tipo MIME del comprobante no es válido.");
        }
    }
    private void validarContenido(MultipartFile archivo, String extension) {

        try {
            byte[] contenido = archivo.getBytes();

            try (ImageInputStream entrada = ImageIO.createImageInputStream(
                    new ByteArrayInputStream(contenido))) {

                if (entrada == null) {
                    throw new ComprobanteInvalidoException(
                            "El archivo no contiene una imagen válida.");
                }

                Iterator<ImageReader> lectores = ImageIO.getImageReaders(entrada);

                if (!lectores.hasNext()) {
                    throw new ComprobanteInvalidoException(
                            "No se reconoce el formato de la imagen.");
                }

                ImageReader lector = lectores.next();

                try {
                    lector.setInput(entrada);

                    String formato = lector.getFormatName()
                            .toLowerCase(Locale.ROOT);

                    String formatoEsperado = switch (extension) {
                        case ".jpg", ".jpeg" -> "jpeg";
                        case ".png" -> "png";
                        case ".webp" -> "webp";
                        default -> "";
                    };

                    if (!formato.equals(formatoEsperado)
                            && !(formato.equals("jpg")
                            && formatoEsperado.equals("jpeg"))) {

                        throw new ComprobanteInvalidoException(
                                "La extensión no coincide con el contenido de la imagen.");
                    }

                    BufferedImage imagen = lector.read(0);

                    if (imagen == null
                            || imagen.getWidth() <= 0
                            || imagen.getHeight() <= 0) {

                        throw new ComprobanteInvalidoException(
                                "La imagen está dañada o no es válida.");
                    }

                } finally {
                    lector.dispose();
                }
            }

        } catch (IOException e) {
            throw new ComprobanteInvalidoException(
                    "No se pudo leer la imagen. Comprueba que no esté dañada.");
        }
    }

    public String guardar(MultipartFile archivo) {

        validarArchivo(archivo);

        String extension = obtenerExtension(archivo);

        validarExtension(extension);
        validarMime(extension, archivo);
        validarContenido(archivo, extension);

        String extensionFinal = extension.equals(".jpeg")
                ? ".jpg"
                : extension;

        String nombreArchivo = UUID.randomUUID() + extensionFinal;

        Path destino = directorio.resolve(nombreArchivo).normalize();

        if (!destino.startsWith(directorio)) {
            throw new ComprobanteInvalidoException(
                    "La ruta del archivo no es válida.");
        }

        boolean archivoCreado = false;

        try (
                var entrada = archivo.getInputStream();
                var salida = Files.newOutputStream(
                        destino,
                        StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE
                )
        ) {
            archivoCreado = true;
            entrada.transferTo(salida);

        } catch (IOException e) {

            if (archivoCreado) {
                try {
                    Files.deleteIfExists(destino);
                } catch (IOException errorLimpieza) {
                    LOGGER.log(
                            System.Logger.Level.WARNING,
                            "No se pudo limpiar un comprobante incompleto.",
                            errorLimpieza
                    );
                }
            }

            throw new ComprobanteInvalidoException(
                    "No se pudo guardar el comprobante.");
        }

        registrarLimpiezaAlRevertir(destino);

        return nombreArchivo;
    }

    public Resource obtener(String nombreArchivo) throws IOException {

        if (nombreArchivo == null || nombreArchivo.isBlank()) {
            throw new IOException("Nombre de archivo no válido.");
        }

        String patron = "^[0-9a-fA-F-]{36}\\.(jpg|png|webp)$";

        if (!nombreArchivo.matches(patron)) {
            throw new IOException("Nombre de archivo no válido.");
        }

        Path archivo = directorio.resolve(nombreArchivo).normalize();

        if (!archivo.startsWith(directorio)
                || !Files.isRegularFile(archivo)
                || !Files.isReadable(archivo)) {

            throw new IOException("El comprobante no existe o no está disponible.");
        }

        Resource recurso = new UrlResource(archivo.toUri());

        if (!recurso.exists() || !recurso.isReadable()) {
            throw new IOException("No se puede leer el comprobante.");
        }

        return recurso;
    }
    public String obtenerMime(String nombreArchivo) {

        if (nombreArchivo == null || nombreArchivo.isBlank()) {
            throw new ComprobanteInvalidoException(
                    "Nombre de archivo no válido.");
        }

        String extension = nombreArchivo.substring(
                nombreArchivo.lastIndexOf('.') + 1
        ).toLowerCase(Locale.ROOT);

        return switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            default -> throw new ComprobanteInvalidoException(
                    "Formato de comprobante no permitido.");
        };
    }
    private void registrarLimpiezaAlRevertir(Path destino) {

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCompletion(int status) {

                        if (status != STATUS_COMMITTED) {

                            try {
                                Files.deleteIfExists(destino);

                            } catch (IOException e) {

                                LOGGER.log(
                                        System.Logger.Level.WARNING,
                                        "No se pudo limpiar un comprobante tras un rollback.",
                                        e
                                );
                            }
                        }
                    }
                }
        );
    }

}
