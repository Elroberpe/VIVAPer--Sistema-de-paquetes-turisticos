package com.visiontour.pago.service;

import com.visiontour.common.exception.ArchivoDemasiadoGrandeException;
import com.visiontour.common.exception.FormatoArchivoNoSoportadoException;
import com.visiontour.common.exception.RecursoNoEncontradoException;
import com.visiontour.common.exception.SolicitudInvalidaException;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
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
 * Servicio encargado de validar, almacenar de forma privada y recuperar imágenes de comprobantes.
 */
@Service
public class ComprobanteStorageService {

    private static final Logger log = LoggerFactory.getLogger(ComprobanteStorageService.class);

    // Límite máximo estricto de 5 MiB por comprobante.
    public static final long MAX_TAMANO_BYTES = 5L * 1024 * 1024;

    private static final Map<String, String> EXTENSION_A_FORMATO_CANONICO = Map.of(
            "jpg", "jpg",
            "jpeg", "jpg",
            "png", "png",
            "webp", "webp"
    );

    private static final Map<String, String> FORMATO_A_MIME = Map.of(
            "jpg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private final Path storageDir;

    public ComprobanteStorageService(@Value("${app.pagos.storage-dir}") String storageDir) {
        this.storageDir = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    /**
     * Valida tamaño, extensión, MIME y decodificación real de la imagen; guarda con nombre UUID
     * y registra limpieza automática si la transacción no llega a confirmarse.
     */
    public String guardar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new SolicitudInvalidaException("El comprobante de pago es obligatorio y no puede estar vacío.");
        }
        if (archivo.getSize() > MAX_TAMANO_BYTES) {
            throw new ArchivoDemasiadoGrandeException("El comprobante supera el tamaño máximo permitido de 5 MiB.");
        }

        String extensionDeclarada = extraerExtension(archivo.getOriginalFilename());
        String formatoEsperado = EXTENSION_A_FORMATO_CANONICO.get(extensionDeclarada);
        if (formatoEsperado == null) {
            throw new FormatoArchivoNoSoportadoException(
                    "Formato de archivo no permitido. Solo se aceptan imágenes JPG, PNG o WEBP.");
        }

        String mimeDeclarado = normalizarMime(archivo.getContentType());
        String mimeEsperado = FORMATO_A_MIME.get(formatoEsperado);
        if (!mimeEsperado.equals(mimeDeclarado)) {
            throw new FormatoArchivoNoSoportadoException(
                    "El tipo MIME del archivo no coincide con un formato de imagen permitido.");
        }

        byte[] contenido = leerBytes(archivo);
        if (contenido.length == 0) {
            throw new SolicitudInvalidaException("El comprobante de pago no puede estar vacío.");
        }
        if (contenido.length > MAX_TAMANO_BYTES) {
            throw new ArchivoDemasiadoGrandeException("El comprobante supera el tamaño máximo permitido de 5 MiB.");
        }

        // Validamos la estructura binaria real con ImageIO para evitar extensiones o MIMEs falsos.
        String formatoReal = validarContenidoReal(contenido);
        if (!formatoEsperado.equals(formatoReal)) {
            throw new FormatoArchivoNoSoportadoException(
                    "El contenido real de la imagen no corresponde al formato declarado.");
        }

        String nombreArchivo = UUID.randomUUID() + "." + formatoReal;
        Path destino = resolverRutaSegura(nombreArchivo);

        try {
            Files.createDirectories(storageDir);
            // CREATE_NEW asegura que nunca se sobrescriba un comprobante previo.
            Files.write(destino, contenido, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            limpiarArchivoSilencioso(destino, nombreArchivo);
            throw new IllegalStateException("No se pudo almacenar el comprobante de pago.", ex);
        }

        // Si falla el commit SQL posterior, eliminamos el archivo recién creado para no dejar huérfanos.
        registrarCompensacionRollback(destino, nombreArchivo);
        return nombreArchivo;
    }

    /**
     * Recupera el recurso binario y el tipo MIME fijo derivado de la extensión canónica almacenada.
     */
    public ComprobanteArchivoResponse cargar(String rutaArchivo) {
        if (rutaArchivo == null || rutaArchivo.isBlank()) {
            throw new RecursoNoEncontradoException("El comprobante solicitado no tiene un archivo asociado.");
        }

        Path archivo = resolverRutaSegura(rutaArchivo);
        if (!Files.exists(archivo) || !Files.isRegularFile(archivo) || !Files.isReadable(archivo)) {
            throw new RecursoNoEncontradoException("No se encontró el archivo del comprobante solicitado.");
        }

        String extension = extraerExtension(archivo.getFileName().toString());
        String formato = EXTENSION_A_FORMATO_CANONICO.get(extension);
        String mime = formato == null ? null : FORMATO_A_MIME.get(formato);
        if (mime == null) {
            throw new FormatoArchivoNoSoportadoException("El archivo almacenado tiene un formato no soportado.");
        }

        return new ComprobanteArchivoResponse(new FileSystemResource(archivo), mime);
    }

    private byte[] leerBytes(MultipartFile archivo) {
        try {
            return archivo.getBytes();
        } catch (IOException ex) {
            throw new SolicitudInvalidaException("No se pudo leer el archivo del comprobante enviado.");
        }
    }

    private String validarContenidoReal(byte[] contenido) {
        try (ImageInputStream inputStream = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
            if (inputStream == null) {
                throw new SolicitudInvalidaException("El comprobante está corrupto o no es una imagen válida.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(inputStream);
            if (!readers.hasNext()) {
                throw new SolicitudInvalidaException("El comprobante está corrupto o no es una imagen decodificable.");
            }

            ImageReader reader = readers.next();
            try {
                String formatoDetectado = normalizarFormatoImageIo(reader.getFormatName());
                if (formatoDetectado == null) {
                    throw new FormatoArchivoNoSoportadoException(
                            "El formato real de la imagen no está permitido. Use JPG, PNG o WEBP.");
                }
                try {
                    reader.setInput(inputStream, true, true);
                    BufferedImage imagen = reader.read(0);
                    if (imagen == null || imagen.getWidth() <= 0 || imagen.getHeight() <= 0) {
                        throw new SolicitudInvalidaException(
                                "El comprobante está corrupto o no contiene una imagen válida.");
                    }
                    return formatoDetectado;
                } catch (IOException | RuntimeException ex) {
                    if (ex instanceof SolicitudInvalidaException invalida) {
                        throw invalida;
                    }
                    throw new SolicitudInvalidaException("El comprobante está corrupto o no pudo decodificarse.");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new SolicitudInvalidaException("No se pudo analizar la imagen del comprobante.");
        }
    }

    private String normalizarFormatoImageIo(String formatName) {
        if (formatName == null) {
            return null;
        }
        String normalizado = formatName.trim().toLowerCase(Locale.ROOT);
        return switch (normalizado) {
            case "jpeg", "jpg" -> "jpg";
            case "png" -> "png";
            case "webp" -> "webp";
            default -> null;
        };
    }

    private String extraerExtension(String nombreArchivo) {
        if (nombreArchivo == null || nombreArchivo.isBlank()) {
            return "";
        }
        String soloNombre = Paths.get(nombreArchivo).getFileName().toString();
        int indicePunto = soloNombre.lastIndexOf('.');
        if (indicePunto < 0 || indicePunto == soloNombre.length() - 1) {
            return "";
        }
        return soloNombre.substring(indicePunto + 1).trim().toLowerCase(Locale.ROOT);
    }

    private String normalizarMime(String contentType) {
        if (contentType == null) {
            return "";
        }
        int separador = contentType.indexOf(';');
        String limpio = separador >= 0 ? contentType.substring(0, separador) : contentType;
        return limpio.trim().toLowerCase(Locale.ROOT);
    }

    // Evita path traversal asegurando que la ruta final permanezca dentro de storageDir.
    private Path resolverRutaSegura(String nombreRelativo) {
        Path resuelto = storageDir.resolve(nombreRelativo).normalize();
        if (!resuelto.startsWith(storageDir) || resuelto.equals(storageDir)) {
            throw new SolicitudInvalidaException("La ruta del comprobante es inválida.");
        }
        return resuelto;
    }

    private void registrarCompensacionRollback(Path destino, String nombreArchivo) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    limpiarArchivoSilencioso(destino, nombreArchivo);
                }
            }
        });
    }

    private void limpiarArchivoSilencioso(Path archivo, String nombreArchivo) {
        try {
            Files.deleteIfExists(archivo);
        } catch (IOException ex) {
            log.warn("No se pudo limpiar el archivo huérfano del comprobante {} tras fallo o rollback.", nombreArchivo, ex);
        }
    }
}
