import { Observable } from 'rxjs';
import {
  AprobarPagoRequest,
  MetodoPago,
  ObservarPagoRequest,
  PagoRevisionResponse,
  ResolverPagoRequest
} from '../models/reserva';

// Contrato abstracto para consulta, reenvío y revisión de comprobantes y pagos.
export abstract class PagosRepository {
  abstract obtenerComprobanteBlob(id: number, numeroVersion?: number): Observable<Blob>;
  abstract reenviarComprobante(id: number, metodoPago: MetodoPago, comprobante: File): Observable<PagoRevisionResponse>;
  abstract aprobar(id: number, body: AprobarPagoRequest): Observable<PagoRevisionResponse>;
  abstract observar(id: number, body: ObservarPagoRequest): Observable<PagoRevisionResponse>;
  abstract resolver(id: number, body: ResolverPagoRequest): Observable<PagoRevisionResponse>;
}
