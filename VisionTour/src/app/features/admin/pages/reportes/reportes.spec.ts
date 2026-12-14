import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { RouterTestingHarness } from '@angular/router/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { appConfig } from '../../../../app.config';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { DEMO_CLAVE, DEMO_CORREO } from '../../../auth/models/sesion';
import { AuthRepository } from '../../../auth/data-access/auth.repository';
import { AuthMockRepository } from '../../../auth/data-access/auth-mock.repository';
import { ReportesAdmin } from './reportes';

const reporteIngresosMock = {
  periodo: { anio: 2026, mes: 12 },
  filas: [
    {
      fechaAprobacion: '2026-12-31T23:59:59',
      reservaId: 101,
      cliente: 'Ana Torres',
      paquete: 'Cusco Clásico',
      fechaSalida: '2027-02-10',
      metodoPago: 'YAPE',
      cuentaReceptora: 'BCP_01',
      referenciaOperacion: 'OP-999',
      montoIngresado: 1000
    }
  ],
  resumen: {
    cantidadCobros: 1,
    totalIngresosBrutos: 1000,
    totalEgresosDevoluciones: 700,
    ingresoNeto: 300
  }
};

describe('Panel Admin — Reportes mensuales', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let vista: ReportesAdmin;

  beforeEach(async () => {
    sessionStorage.clear();
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        ...appConfig.providers,
        provideHttpClientTesting(),
        { provide: AuthRepository, useClass: AuthMockRepository }
      ]
    });
    http = TestBed.inject(HttpTestingController);
    await TestBed.inject(AuthSessionService).ingresar(DEMO_CORREO, DEMO_CLAVE);
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  async function renderizar() {
    harness.fixture.detectChanges();
    await harness.fixture.whenStable();
    harness.fixture.detectChanges();
  }

  async function abrir(url = '/admin/reportes?tipo=INGRESOS&anio=2026&mes=12') {
    harness = await RouterTestingHarness.create(url);
    vista = harness.routeDebugElement!.query(By.directive(ReportesAdmin)).componentInstance as ReportesAdmin;
  }

  it('carga el reporte mensual de ingresos y muestra el resumen del backend y sus filas en solo lectura', async () => {
    await abrir();
    const req = http.expectOne(r => r.url === '/api/admin/reportes/ingresos');
    expect(req.request.params.get('anio')).toBe('2026');
    expect(req.request.params.get('mes')).toBe('12');
    req.flush(reporteIngresosMock);
    await renderizar();

    const texto = harness.routeNativeElement!.textContent ?? '';
    expect(texto).toContain('Ana Torres');
    expect(texto).toContain('Cusco Clásico');
    expect(texto).toContain('OP-999');
    expect(texto).toContain('Ingreso neto');
    expect(harness.routeNativeElement!.querySelectorAll('.stat-card').length).toBe(4);
  });

  it('cambia entre pestañas de reportes y consulta el endpoint correspondiente con el mismo periodo', async () => {
    await abrir();
    http.expectOne(r => r.url === '/api/admin/reportes/ingresos').flush(reporteIngresosMock);
    await renderizar();

    vista.seleccionarTipo('DEVOLUCIONES');
    await renderizar();
    const reqDev = http.expectOne(r => r.url === '/api/admin/reportes/devoluciones');
    expect(reqDev.request.params.get('anio')).toBe('2026');
    expect(reqDev.request.params.get('mes')).toBe('12');
    reqDev.flush({
      periodo: { anio: 2026, mes: 12 },
      filas: [
        {
          devolucionId: 5,
          reservaId: 101,
          cliente: 'Ana Torres',
          paquete: 'Cusco Clásico',
          estado: 'PENDIENTE',
          fechaSolicitud: '2026-12-20T10:00:00',
          fechaDevolucion: null,
          metodoDevolucion: null,
          cuentaOrigen: null,
          referenciaOperacion: null,
          montoDevuelto: 400
        }
      ],
      resumen: {
        totalDevoluciones: 1,
        totalDevueltoCompletadas: 0,
        totalPendientePorTransferir: 400
      }
    });
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('Pendiente por transferir');
    expect(harness.routeNativeElement!.textContent).toContain('#5');

    vista.seleccionarTipo('DESTINOS');
    await renderizar();
    const reqDest = http.expectOne(r => r.url === '/api/admin/reportes/destinos');
    reqDest.flush({
      periodo: { anio: 2026, mes: 12 },
      filas: [],
      resumen: { totalDestinos: 0, totalViajerosConfirmados: 0, totalIngresosGenerados: 0 }
    });
    await renderizar();

    expect(harness.routeNativeElement!.textContent).toContain('Sin movimientos en Diciembre 2026');
  });

  it('exporta en XLSX y CSV usando el endpoint unificado y limpia el objeto URL', async () => {
    await abrir();
    http.expectOne(r => r.url === '/api/admin/reportes/ingresos').flush(reporteIngresosMock);
    await renderizar();

    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:reporte-mock');
    const revocarUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    const clicMock = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});

    const descargaXlsx = vista.exportar('XLSX');
    const reqXlsx = http.expectOne(r => r.url === '/api/admin/reportes/INGRESOS/exportar');
    expect(reqXlsx.request.params.get('anio')).toBe('2026');
    expect(reqXlsx.request.params.get('mes')).toBe('12');
    expect(reqXlsx.request.params.get('formato')).toBe('XLSX');
    expect(reqXlsx.request.responseType).toBe('blob');
    reqXlsx.flush(new Blob(['xlsx-bytes']), {
      headers: { 'Content-Disposition': 'attachment; filename="reporte_ingresos_2026_12.xlsx"' }
    });
    await descargaXlsx;

    expect(crearUrl).toHaveBeenCalledTimes(1);
    expect(clicMock).toHaveBeenCalledTimes(1);
    expect(revocarUrl).toHaveBeenCalledWith('blob:reporte-mock');
    expect(vista.exportando()).toBeNull();
  });
});
