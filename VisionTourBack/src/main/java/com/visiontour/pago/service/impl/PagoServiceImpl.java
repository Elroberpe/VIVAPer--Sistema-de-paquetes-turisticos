package com.visiontour.pago.service.impl;

import com.visiontour.pago.repository.PagoRepository;
import com.visiontour.pago.repository.PagoComprobanteRepository;
import com.visiontour.pago.service.ComprobanteStorageService;
import com.visiontour.pago.service.PagoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PagoServiceImpl implements PagoService {

    private final PagoRepository pagoRepository;
    private final PagoComprobanteRepository pagoComprobanteRepository;
    private final ComprobanteStorageService comprobanteStorageService;

}