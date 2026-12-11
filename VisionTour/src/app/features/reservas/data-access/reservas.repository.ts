import { Observable } from 'rxjs';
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

// Contrato abstracto para operaciones de Reservas y Devoluciones (cliente y administración).
export abstract class ReservasRepository {
  abstract crearReserva(datos: CrearReservaRequest, comprobante: File): Observable<ReservaDetalleResponse>;
  abstract listarMisReservas(page?: number, size?: number): Observable<ReservasPaginaResponse>;
  abstract listarReservasAdmin(
    estado?: EstadoReserva,
    page?: number,
    size?: number,
    estadoDevolucion?: EstadoDevolucion
  ): Observable<ReservasPaginaResponse>;
  abstract obtenerDetalle(id: number): Observable<ReservaDetalleResponse>;
  abstract retener(id: number, motivo: string): Observable<ReservaDetalleResponse>;
  abstract cancelar(id: number, datos: CancelarReservaRequest): Observable<CancelacionReservaResponse>;
  abstract completarDevolucion(
    id: number,
    datos: CompletarDevolucionRequest,
    comprobante: File
  ): Observable<DevolucionAdminResponse>;
  abstract obtenerComprobanteDevolucionBlob(id: number): Observable<Blob>;
}
