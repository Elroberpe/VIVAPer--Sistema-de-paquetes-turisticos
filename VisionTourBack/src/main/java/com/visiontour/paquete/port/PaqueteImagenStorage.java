package com.visiontour.paquete.port;

import com.visiontour.paquete.dto.PaqueteImagenResponse;
import org.springframework.web.multipart.MultipartFile;

public interface PaqueteImagenStorage {

    String guardar(MultipartFile archivo);

    PaqueteImagenResponse cargar(String referencia);

    void programarEliminacionTrasCommit(String referencia);
}
