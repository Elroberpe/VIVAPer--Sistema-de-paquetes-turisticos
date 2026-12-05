import { describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { Inicio } from './inicio';

describe('Carrusel del inicio', () => {
  it('permite recorrer los extremos y elegir una diapositiva manteniendo imagen y contenido sincronizados', async () => {
    TestBed.configureTestingModule({
      imports: [Inicio],
      providers: [
        provideRouter([]),
        { provide: DestinosRepository, useValue: { listarPublicos: () => of([]) } },
        { provide: PaquetesRepository, useValue: { listarPublicos: () => of({ content: [] }) } }
      ]
    });
    const fixture = TestBed.createComponent(Inicio);
    await fixture.whenStable();
    fixture.detectChanges();
    const pagina: HTMLElement = fixture.nativeElement;
    const anterior = pagina.querySelector<HTMLButtonElement>('.carousel-previous')!;
    const siguiente = pagina.querySelector<HTMLButtonElement>('.carousel-next')!;

    expect(pagina.querySelector('.hero-image')?.getAttribute('src')).toBe('/images/cusco.jpg');
    anterior.click(); fixture.detectChanges();
    expect(pagina.querySelector('h1')?.textContent).toContain('Vive nuevas historias');
    expect(pagina.querySelector('.hero-image')?.getAttribute('src')).toBe('/images/arequipa.jpg');
    siguiente.click(); fixture.detectChanges();
    expect(pagina.querySelector('#hero-slide')?.getAttribute('aria-label')).toBe('1 de 3');

    pagina.querySelector<HTMLButtonElement>('[aria-label="Mostrar Huacachina"]')!.click();
    fixture.detectChanges();
    expect(pagina.querySelector('.hero-location')?.textContent).toContain('Huacachina');
    expect(pagina.querySelector('.hero-image')?.getAttribute('src')).toBe('/images/ica.jpg');
    expect(pagina.querySelector('.carousel-indicators [aria-pressed="true"]')?.getAttribute('aria-label')).toBe('Mostrar Huacachina');
    fixture.destroy();
  });
});
