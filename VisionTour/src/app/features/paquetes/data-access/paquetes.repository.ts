import { Observable } from 'rxjs';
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

// Contrato abstracto para desacoplar las vistas de Paquetes de la implementación HTTP.
export abstract class PaquetesRepository {
  abstract listarPublicos(filtros?: PaquetePublicoFiltroRequest): Observable<PaquetesPaginaResponse>;
  abstract detallePublico(id: number): Observable<PaqueteDetallePublicoResponse>;
  abstract listarAdmin(filtros?: PaqueteFiltroRequest): Observable<PaquetesPaginaResponse>;
  abstract detalleAdmin(id: number): Observable<PaqueteDetalleResponse>;
  abstract actualizar(id: number, datos: ActualizarPaqueteRequest, imagen: File | null): Observable<PaqueteDetalleResponse>;
  abstract crear(datos: CrearPaqueteRequest, imagen: File): Observable<PaqueteDetalleResponse>;
  abstract cambiarEstado(id: number, estado: EstadoPaquete): Observable<PaqueteDetalleResponse>;
  abstract agregarSalida(id: number, salida: SalidaProgramadaRequest): Observable<SalidaProgramadaResponse>;
  abstract listarProveedoresServicios(): Observable<ProveedorServicioDisponibleResponse[]>;
  abstract obtenerImagenBlob(id: number): Observable<Blob>;
}
