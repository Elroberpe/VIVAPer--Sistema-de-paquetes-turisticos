import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  CancelacionReservaResponse,
  CancelarReservaRequest,
  CompletarDevolucionRequest,
  CrearReservaRequest,
  DevolucionAdminResponse,
  EstadoDevolucion,
  EstadoReserva,
  ReservaDetalleResponse,
  ReservasPaginaResponse
} from '../models/reserva';
import { ReservasRepository } from './reservas.repository';

// Implementación HTTP real para los módulos de Reservas y Devoluciones.
@Injectable()
export class ReservasApiRepository extends ReservasRepository {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/reservas';

  override crearReserva(datos: CrearReservaRequest, comprobante: File) {
    // Envía el JSON de la reserva junto con el archivo del comprobante en multipart/form-data.
    const formData = new FormData();
    formData.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }));
    formData.append('comprobante', comprobante);
    return this.http.post<ReservaDetalleResponse>(this.url, formData);
  }

  override listarMisReservas(page = 0, size = 10) {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ReservasPaginaResponse>(`${this.url}/mis-reservas`, { params });
  }

  override listarReservasAdmin(estado?: EstadoReserva, page = 0, size = 10, estadoDevolucion?: EstadoDevolucion) {
    let params = new HttpParams().set('page', page).set('size', size);
    if (estado) params = params.set('estado', estado);
    if (estadoDevolucion) params = params.set('estadoDevolucion', estadoDevolucion);
    return this.http.get<ReservasPaginaResponse>(this.url, { params });
  }

  override obtenerDetalle(id: number) {
    return this.http.get<ReservaDetalleResponse>(`${this.url}/${id}`);
  }

  override retener(id: number, motivo: string) {
    return this.http.patch<ReservaDetalleResponse>(`${this.url}/${id}/retener`, { motivo });
  }

  override cancelar(id: number, datos: CancelarReservaRequest) {
    return this.http.patch<CancelacionReservaResponse>(`${this.url}/${id}/cancelar`, datos);
  }

  override completarDevolucion(id: number, datos: CompletarDevolucionRequest, comprobante: File) {
    // Envía los datos de la devolución en JSON y la constancia bancaria como multipart/form-data.
    const formData = new FormData();
    formData.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }));
    formData.append('comprobante', comprobante);
    return this.http.patch<DevolucionAdminResponse>(`${this.url}/${id}/devolucion/completar`, formData);
  }

  override obtenerComprobanteDevolucionBlob(id: number) {
    // Descarga la imagen privada con JWT para mostrarla mediante URL.createObjectURL.
    return this.http.get(`${this.url}/${id}/devolucion/comprobante`, { responseType: 'blob' });
  }
}
