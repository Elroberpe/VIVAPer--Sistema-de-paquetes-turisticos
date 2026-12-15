package com.visiontour.paquete.service;

import com.visiontour.common.exception.ArchivoDemasiadoGrandeException;
import com.visiontour.common.exception.FormatoArchivoNoSoportadoException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.paquete.dto.PaqueteImagenResponse;
import com.visiontour.paquete.port.PaqueteImagenStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Servicio para validar, almacenar, recuperar y compensar imágenes principales de paquetes turísticos.
 */
@Service
public class PaqueteImagenStorageService implements PaqueteImagenStorage {

    private static final Logger log = LoggerFactory.getLogger(PaqueteImagenStorageService.class);

    // Límite máximo de 5 MiB por imagen permitido por especificación.
    public static final long MAX_TAMANO_BYTES = 5L * 1024 * 1024;

    private static final Map<String, String> EXTENSION_CANONICA = Map.of(
            "jpg", "jpg",
            "jpeg", "jpg",
            "png", "png",
            "webp", "webp"
    );

    private static final Map<String, String> MIME_POR_EXTENSION = Map.of(
            "jpg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private final Path directorioRaiz;

    public PaqueteImagenStorageService(@Value("${app.paquetes.storage-dir}") String storageDir) {
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalArgumentException("El directorio de almacenamiento de paquetes no puede estar vacío.");
        }
        this.directorioRaiz = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    /**
     * Valida la imagen recibida, la guarda con un UUID único y registra su limpieza si la transacción hace rollback.
     */
    @Override
    public String guardar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new SolicitudInvalidaException("La imagen principal del paquete es obligatoria.");
        }
        if (archivo.getSize() > MAX_TAMANO_BYTES) {
            throw new ArchivoDemasiadoGrandeException("La imagen supera el tamaño máximo permitido de 5 MiB.");
        }

        String extensionCanonica = extraerExtensionPermitida(archivo.getOriginalFilename());
        validarMimeDeclarado(archivo.getContentType(), extensionCanonica);

        byte[] contenido = leerContenidoAcotado(archivo);
        validarContenidoRealImagen(contenido, extensionCanonica);

        String nombreArchivo = UUID.randomUUID() + "." + extensionCanonica;
        Path destino = resolverRutaSegura(nombreArchivo);

        try {
            Files.createDirectories(directorioRaiz);
            Files.write(destino, contenido, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            eliminarSilencioso(destino);
            throw new IllegalStateException("No se pudo almacenar la imagen del paquete.", ex);
        }

        // Si la transacción SQL falla o hace rollback, borramos el archivo recién guardado para no dejar huérfanos.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        eliminarSilencioso(destino);
                    }
                }
            });
        }

        return nombreArchivo;
    }

    /**
     * Recupera el recurso binario de una imagen almacenada y su MIME fijo según la extensión canónica.
     */
    @Override
    public PaqueteImagenResponse cargar(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            throw new RecursoNoEncontradoException("La imagen del paquete no está disponible.");
        }

        Path ruta = resolverRutaSegura(referencia);
        String extensionCanonica = extraerExtensionPermitida(referencia);
        String tipoMime = MIME_POR_EXTENSION.get(extensionCanonica);

        if (!Files.exists(ruta) || !Files.isRegularFile(ruta) || !Files.isReadable(ruta)) {
            throw new RecursoNoEncontradoException("La imagen del paquete no está disponible.");
        }

        return new PaqueteImagenResponse(new FileSystemResource(ruta), tipoMime);
    }

    @Override
    public void programarEliminacionTrasCommit(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            return;
        }
        Path anterior = resolverRutaSegura(referencia);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                eliminarSilencioso(anterior);
            }
        });
    }

    private String extraerExtensionPermitida(String nombreArchivo) {
        if (nombreArchivo == null || nombreArchivo.isBlank()) {
            throw new FormatoArchivoNoSoportadoException("La imagen debe tener extensión JPG, JPEG, PNG o WEBP.");
        }
        String soloNombre = Paths.get(nombreArchivo).getFileName().toString();
        int punto = soloNombre.lastIndexOf('.');
        if (punto < 0 || punto == soloNombre.length() - 1) {
            throw new FormatoArchivoNoSoportadoException("La imagen debe tener extensión JPG, JPEG, PNG o WEBP.");
        }
        String extension = soloNombre.substring(punto + 1).toLowerCase(Locale.ROOT);
        String canonica = EXTENSION_CANONICA.get(extension);
        if (canonica == null) {
            throw new FormatoArchivoNoSoportadoException("Formato de imagen no permitido. Usa JPG, JPEG, PNG o WEBP.");
        }
        return canonica;
    }

    private void validarMimeDeclarado(String contentType, String extensionCanonica) {
        if (contentType == null || contentType.isBlank()) {
            throw new FormatoArchivoNoSoportadoException("Debe indicarse un tipo MIME de imagen válido.");
        }
        String mimeNormalizado = contentType.split(";")[0].strip().toLowerCase(Locale.ROOT);
        String mimeEsperado = MIME_POR_EXTENSION.get(extensionCanonica);
        if (!mimeEsperado.equals(mimeNormalizado)) {
            throw new FormatoArchivoNoSoportadoException("El tipo MIME de la imagen no coincide con el formato permitido.");
        }
    }

    private byte[] leerContenidoAcotado(MultipartFile archivo) {
        try (InputStream input = archivo.getInputStream()) {
            byte[] contenido = input.readNBytes((int) MAX_TAMANO_BYTES + 1);
            if (contenido.length == 0) {
                throw new SolicitudInvalidaException("El archivo de imagen está vacío.");
            }
            if (contenido.length > MAX_TAMANO_BYTES) {
                throw new ArchivoDemasiadoGrandeException("La imagen supera el tamaño máximo permitido de 5 MiB.");
            }
            return contenido;
        } catch (IOException ex) {
            throw new SolicitudInvalidaException("No se pudo leer el contenido de la imagen enviada.");
        }
    }

    // Verifica mediante ImageIO (incluyendo imageio-webp) que los bytes correspondan a una imagen real y decodificable.
    private void validarContenidoRealImagen(byte[] contenido, String extensionCanonica) {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
            if (iis == null) {
                throw new FormatoArchivoNoSoportadoException("El archivo no contiene una imagen válida.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new FormatoArchivoNoSoportadoException("El archivo no es una imagen JPG, PNG o WEBP válida.");
            }
            ImageReader reader = readers.next();
            try {
                String formatoReal = normalizarFormatoImageIo(reader.getFormatName());
                if (!extensionCanonica.equals(formatoReal)) {
                    throw new FormatoArchivoNoSoportadoException("El contenido real de la imagen no corresponde al formato declarado.");
                }
                reader.setInput(iis, true, true);
                BufferedImage imagen = reader.read(0);
                if (imagen == null || imagen.getWidth() <= 0 || imagen.getHeight() <= 0) {
                    throw new SolicitudInvalidaException("La imagen está corrupta o no se puede decodificar.");
                }
            } catch (IOException ex) {
                throw new SolicitudInvalidaException("La imagen está corrupta o no se puede decodificar.");
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new SolicitudInvalidaException("No se pudo procesar el contenido de la imagen.");
        }
    }

    private String normalizarFormatoImageIo(String formatName) {
        if (formatName == null) {
            return "";
        }
        return switch (formatName.strip().toLowerCase(Locale.ROOT)) {
            case "jpeg", "jpg" -> "jpg";
            case "png" -> "png";
            case "webp" -> "webp";
            default -> formatName.strip().toLowerCase(Locale.ROOT);
        };
    }

    // Garantiza que ninguna referencia o nombre pueda escapar del directorio raíz configurado.
    private Path resolverRutaSegura(String nombreArchivo) {
        if (nombreArchivo.contains("/") || nombreArchivo.contains("\\") || nombreArchivo.contains("..")) {
            throw new SolicitudInvalidaException("Referencia de imagen inválida.");
        }
        Path resuelta = directorioRaiz.resolve(nombreArchivo).normalize();
        if (!resuelta.startsWith(directorioRaiz) || !directorioRaiz.equals(resuelta.getParent())) {
            throw new SolicitudInvalidaException("Ruta de imagen fuera del directorio permitido.");
        }
        return resuelta;
    }

    private void eliminarSilencioso(Path ruta) {
        try {
            Files.deleteIfExists(ruta);
        } catch (IOException ex) {
            log.warn("No se pudo eliminar el archivo compensado de paquete en {}: {}", ruta, ex.getMessage());
        }
    }
}
