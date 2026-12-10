package com.visiontour.devolucion.service;

import com.visiontour.common.storage.AlmacenamientoImagenPrivada;
import com.visiontour.pago.dto.ComprobanteArchivoResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DevolucionStorageService {

    public static final long MAX_TAMANO_BYTES =
            AlmacenamientoImagenPrivada.MAX_TAMANO_BYTES;

    private final AlmacenamientoImagenPrivada almacenamiento;

    public DevolucionStorageService(
            @Value("${app.devoluciones.storage-dir}") String storageDir
    ) {
        this.almacenamiento =
                new AlmacenamientoImagenPrivada(storageDir);
    }

    public String guardar(MultipartFile archivo) {
        return almacenamiento.guardar(archivo);
    }

    public ComprobanteArchivoResponse cargar(String rutaArchivo) {
        return almacenamiento.cargar(rutaArchivo);
    }
}