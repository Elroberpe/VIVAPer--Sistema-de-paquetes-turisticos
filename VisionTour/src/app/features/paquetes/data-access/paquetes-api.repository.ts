import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  ActualizarPaqueteRequest,
  CrearPaqueteRequest,
  EstadoPaquete,
  PaqueteDetallePublicoResponse,
  PaqueteDetalleResponse,
  PaqueteFiltroRequest,
  PaquetePublicoFiltroRequest,
  PaquetesPaginaResponse,
  ProveedorServicioDisponibleResponse,
  SalidaProgramadaRequest,
  SalidaProgramadaResponse
} from '../models/paquete-api';
import { PaquetesRepository } from './paquetes.repository';

// Implementación HTTP real de Paquetes para el Sprint 2.
@Injectable()
export class PaquetesApiRepository extends PaquetesRepository {
  private readonly http = inject(HttpClient);
  private readonly urlPublica = '/api/public/paquetes';
  private readonly urlAdmin = '/api/paquetes';

  override listarPublicos(filtros: PaquetePublicoFiltroRequest = {}) {
    let params = new HttpParams();
    if (filtros.buscar?.trim()) params = params.set('buscar', filtros.buscar.trim());
    if (filtros.destinoId !== undefined) params = params.set('destinoId', filtros.destinoId);
    if (filtros.precioMin !== undefined) params = params.set('precioMin', filtros.precioMin);
    if (filtros.precioMax !== undefined) params = params.set('precioMax', filtros.precioMax);
    if (filtros.page !== undefined) params = params.set('page', filtros.page);
    if (filtros.size !== undefined) params = params.set('size', filtros.size);
    return this.http.get<PaquetesPaginaResponse>(this.urlPublica, { params });
  }

  override detallePublico(id: number) {
    return this.http.get<PaqueteDetallePublicoResponse>(`${this.urlPublica}/${id}`);
  }

  override listarAdmin(filtros: PaqueteFiltroRequest = {}) {
    let params = new HttpParams();
    if (filtros.buscar?.trim()) params = params.set('buscar', filtros.buscar.trim());
    if (filtros.destinoId !== undefined) params = params.set('destinoId', filtros.destinoId);
    if (filtros.estado) params = params.set('estado', filtros.estado);
    if (filtros.page !== undefined) params = params.set('page', filtros.page);
    if (filtros.size !== undefined) params = params.set('size', filtros.size);
    return this.http.get<PaquetesPaginaResponse>(this.urlAdmin, { params });
  }

  override detalleAdmin(id: number) {
    return this.http.get<PaqueteDetalleResponse>(`${this.urlAdmin}/${id}`);
  }

  override actualizar(id: number, datos: ActualizarPaqueteRequest, imagen: File | null) {
    const formData = new FormData();
    formData.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }));
    if (imagen) formData.append('imagen', imagen);
    return this.http.put<PaqueteDetalleResponse>(`${this.urlAdmin}/${id}`, formData);
  }

  override crear(datos: CrearPaqueteRequest, imagen: File) {
    // El backend espera la parte 'datos' como JSON Blob y la parte 'imagen' como archivo.
    const formData = new FormData();
    formData.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }));
    formData.append('imagen', imagen);
    return this.http.post<PaqueteDetalleResponse>(this.urlAdmin, formData);
  }

  override cambiarEstado(id: number, estado: EstadoPaquete) {
    return this.http.patch<PaqueteDetalleResponse>(`${this.urlAdmin}/${id}/estado`, { estado });
  }

  override agregarSalida(id: number, salida: SalidaProgramadaRequest) {
    return this.http.post<SalidaProgramadaResponse>(`${this.urlAdmin}/${id}/salidas`, salida);
  }

  override listarProveedoresServicios() {
    return this.http.get<ProveedorServicioDisponibleResponse[]>(`${this.urlAdmin}/proveedores-servicios`);
  }

  override obtenerImagenBlob(id: number) {
    return this.http.get(`${this.urlAdmin}/${id}/imagen`, { responseType: 'blob' });
  }
}
