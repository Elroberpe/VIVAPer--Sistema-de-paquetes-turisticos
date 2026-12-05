import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, catchError, map, of, startWith, switchMap } from 'rxjs';
import { PaquetesRepository } from '../../paquetes/data-access/paquetes.repository';
import { PaqueteResumenResponse } from '../../paquetes/models/paquete-api';
import { Buscador } from '../../paquetes/components/buscador';
import { PaqueteCard } from '../../paquetes/components/paquete-card';
import { DestinosRepository } from '../../destinos/data-access/destinos.repository';
import { mensajeDestinosPublicos } from '../../destinos/data-access/destinos-errors';
import { Destino } from '../../destinos/models/destino';
import { DestinoCard } from '../../destinos/components/destino-card';
import { mensajeErrorApi } from '../../../core/http/api-error';

const estadoDestinosInicial = { cargando: true, error: '', destinos: [] as Destino[] };
const estadoPaquetesInicial = { cargando: true, error: '', paquetes: [] as PaqueteResumenResponse[] };

@Component({ selector: 'vp-inicio', imports: [RouterLink, Buscador, PaqueteCard, DestinoCard], templateUrl: './inicio.html', styleUrl: './inicio.css' })
export class Inicio {
  private readonly repository = inject(PaquetesRepository);
  private readonly destinosRepo = inject(DestinosRepository);
  private readonly recargaDestinos = new BehaviorSubject<void>(undefined);
  private readonly recargaPaquetes = new BehaviorSubject<void>(undefined);

  readonly diapositivas = [
    {
      imagen: '/images/cusco.jpg',
      descripcionImagen: 'Machu Picchu rodeado por las montañas de los Andes',
      titulo: 'Descubre destinos increíbles',
      descripcion: 'Explora el Perú con nuestros paquetes turísticos y encuentra tu próxima aventura.',
      lugar: 'Machu Picchu', ubicacion: 'Cusco, Perú'
    },
    {
      imagen: '/images/ica.jpg',
      descripcionImagen: 'El oasis de Huacachina entre las dunas de Ica',
      titulo: 'Encuentra tu próxima escapada',
      descripcion: 'Dunas, paisajes y nuevos caminos. Inspírate y elige cómo quieres descubrir el Perú.',
      lugar: 'Huacachina', ubicacion: 'Ica, Perú'
    },
    {
      imagen: '/images/arequipa.jpg',
      descripcionImagen: 'La ciudad de Arequipa con el volcán Misti al fondo',
      titulo: 'Vive nuevas historias en el Perú',
      descripcion: 'Descubre ciudades, cultura y paisajes que se convierten en recuerdos para compartir.',
      lugar: 'Arequipa', ubicacion: 'Arequipa, Perú'
    }
  ];
  readonly indiceDiapositiva = signal(0);
  readonly diapositiva = computed(() => this.diapositivas[this.indiceDiapositiva()]);

  readonly estadoDestinos = toSignal(this.recargaDestinos.pipe(switchMap(() => this.destinosRepo.listarPublicos().pipe(
    map(destinos => ({ cargando: false, error: '', destinos })),
    catchError(error => of({ cargando: false, error: mensajeDestinosPublicos(error), destinos: [] as Destino[] })),
    startWith(estadoDestinosInicial)
  ))), { initialValue: estadoDestinosInicial });

  // Consulta los paquetes publicados reales desde GET /api/public/paquetes.
  readonly estadoPaquetes = toSignal(this.recargaPaquetes.pipe(switchMap(() => this.repository.listarPublicos({ page: 0, size: 3 }).pipe(
    map(pagina => ({ cargando: false, error: '', paquetes: pagina.content })),
    catchError(error => of({ cargando: false, error: mensajeErrorApi(error, 'No pudimos cargar las experiencias.'), paquetes: [] as PaqueteResumenResponse[] })),
    startWith(estadoPaquetesInicial)
  ))), { initialValue: estadoPaquetesInicial });

  reintentarDestinos() { this.recargaDestinos.next(); }
  reintentarPaquetes() { this.recargaPaquetes.next(); }

  cambiarDiapositiva(direccion: number) {
    this.indiceDiapositiva.update(indice => (indice + direccion + this.diapositivas.length) % this.diapositivas.length);
  }
}
