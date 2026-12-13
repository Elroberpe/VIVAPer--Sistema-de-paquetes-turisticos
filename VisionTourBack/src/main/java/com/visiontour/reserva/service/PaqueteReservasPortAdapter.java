package com.visiontour.reserva.service;

import com.visiontour.paquete.port.PaqueteReservasPort;
import com.visiontour.reserva.repository.ReservaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaqueteReservasPortAdapter implements PaqueteReservasPort {

    private final ReservaRepository reservaRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean tieneReservas(Long paqueteId) {
        return reservaRepository.existsBySalidaPaqueteId(paqueteId);
    }
}
