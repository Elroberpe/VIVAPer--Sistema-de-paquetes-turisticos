import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PaquetesApiRepository } from './paquetes-api.repository';
import { CrearPaqueteRequest } from '../models/paquete-api';

describe('Contrato HTTP de PaquetesApiRepository', () => {
  let repo: PaquetesApiRepository;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), PaquetesApiRepository]
    });
    repo = TestBed.inject(PaquetesApiRepository);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('consulta paquetes públicos con filtros y paginación real omitiendo vacíos', () => {
    repo.listarPublicos({ buscar: '  cusco  ', destinoId: 2, precioMin: 100, precioMax: 900, page: 1, size: 9 }).subscribe();
    const req = http.expectOne(r => r.url === '/api/public/paquetes');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('buscar')).toBe('cusco');
    expect(req.request.params.get('destinoId')).toBe('2');
    expect(req.request.params.get('precioMin')).toBe('100');
    expect(req.request.params.get('precioMax')).toBe('900');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('9');
    req.flush({ content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 });
  });

  it('consulta detalle público, listado admin, detalle admin y proveedores-servicios', () => {
    repo.detallePublico(10).subscribe();
    expect(http.expectOne('/api/public/paquetes/10').request.method).toBe('GET');

    repo.listarAdmin({ buscar: 'inca', destinoId: 1, estado: 'PUBLICADO', page: 0, size: 10 }).subscribe();
    const reqAdmin = http.expectOne(r => r.url === '/api/paquetes');
    expect(reqAdmin.request.params.get('estado')).toBe('PUBLICADO');
    expect(reqAdmin.request.params.get('destinoId')).toBe('1');
    reqAdmin.flush({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });

    repo.detalleAdmin(10).subscribe();
    expect(http.expectOne('/api/paquetes/10').request.method).toBe('GET');

    repo.listarProveedoresServicios().subscribe();
    expect(http.expectOne('/api/paquetes/proveedores-servicios').request.method).toBe('GET');
  });

  it('envía multipart FormData con datos Blob application/json e imagen al crear paquete', async () => {
    const datos: CrearPaqueteRequest = {
      nombre: 'Machu Picchu Clásico',
      subtitulo: 'Experiencia andina',
      descripcion: 'Viaje completo',
      destinoId: 1,
      precio: 799,
      duracionDias: 2,
      servicios: [{ proveedorServicioId: 3 }],
      itinerario: [
        { numeroDia: 1, descripcion: 'Llegada' },
        { numeroDia: 2, descripcion: 'Visita' }
      ],
      salidas: [{ fechaSalida: '2026-12-10', cuposTotales: 15 }]
    };
    const imagen = new File(['img'], 'foto.jpg', { type: 'image/jpeg' });

    repo.crear(datos, imagen).subscribe();
    const req = http.expectOne('/api/paquetes');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toBeInstanceOf(FormData);

    const form = req.request.body as FormData;
    const datosBlob = form.get('datos') as Blob;
    expect(datosBlob).toBeInstanceOf(Blob);
    expect(datosBlob.type).toBe('application/json');
    const texto = await new Promise<string>(resolve => {
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result));
      reader.readAsText(datosBlob);
    });
    expect(JSON.parse(texto)).toEqual(datos);
    expect(form.get('imagen')).toBe(imagen);
    req.flush({ id: 10 });
  });

  it('cambia estado a INACTIVO, agrega salida y solicita imagen como Blob', () => {
    repo.cambiarEstado(10, 'INACTIVO').subscribe();
    const patch = http.expectOne('/api/paquetes/10/estado');
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({ estado: 'INACTIVO' });
    patch.flush({});

    repo.agregarSalida(10, { fechaSalida: '2026-12-20', cuposTotales: 20 }).subscribe();
    const salida = http.expectOne('/api/paquetes/10/salidas');
    expect(salida.request.method).toBe('POST');
    expect(salida.request.body).toEqual({ fechaSalida: '2026-12-20', cuposTotales: 20 });
    salida.flush({});

    repo.obtenerImagenBlob(10).subscribe();
    const img = http.expectOne('/api/paquetes/10/imagen');
    expect(img.request.responseType).toBe('blob');
    img.flush(new Blob(['ok'], { type: 'image/jpeg' }));
  });
});
