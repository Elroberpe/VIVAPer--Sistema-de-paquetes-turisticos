import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  AprobarPagoRequest,
  MetodoPago,
  ObservarPagoRequest,
  PagoRevisionResponse,
  ResolverPagoRequest
} from '../models/reserva';
import { PagosRepository } from './pagos.repository';

// Implementación HTTP real para el módulo de Pagos del Sprint 2.
@Injectable()
export class PagosApiRepository extends PagosRepository {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/reservas';

  override obtenerComprobanteBlob(id: number, numeroVersion?: number) {
    // Solicita el binario como Blob para mostrarlo con URL.createObjectURL enviando el JWT en cabecera.
    let params = new HttpParams();
    if (numeroVersion !== undefined) params = params.set('numeroVersion', numeroVersion);
    return this.http.get(`${this.url}/${id}/comprobante`, { params, responseType: 'blob' });
  }

  override reenviarComprobante(id: number, metodoPago: MetodoPago, comprobante: File) {
    const formData = new FormData();
    formData.append('metodoPago', metodoPago);
    formData.append('comprobante', comprobante);
    return this.http.put<PagoRevisionResponse>(`${this.url}/${id}/comprobante`, formData);
  }

  override aprobar(id: number, body: AprobarPagoRequest) {
    return this.http.patch<PagoRevisionResponse>(`${this.url}/${id}/aprobar`, body);
  }

  override observar(id: number, body: ObservarPagoRequest) {
    return this.http.patch<PagoRevisionResponse>(`${this.url}/${id}/observar`, body);
  }

  override resolver(id: number, body: ResolverPagoRequest) {
    return this.http.patch<PagoRevisionResponse>(`${this.url}/${id}/resolver`, body);
  }
}
