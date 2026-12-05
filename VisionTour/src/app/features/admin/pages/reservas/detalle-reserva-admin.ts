import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, firstValueFrom } from 'rxjs';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { mensajeErrorApi } from '../../../../core/http/api-error';
import { ReservasRepository } from '../../../reservas/data-access/reservas.repository';
import { PagosRepository } from '../../../reservas/data-access/pagos.repository';
import { CuentaReceptora, DecisionResolucion, ReservaDetalleResponse } from '../../../reservas/models/reserva';
import { ReservaDetalleContenido } from '../../../reservas/components/reserva-detalle-contenido';
import { UsuariosRepository } from '../../data-access/usuarios.repository';
import { UsuarioDetalle } from '../../models/usuario';
import {
  ETIQUETAS_ACCION_RESERVA,
  ETIQUETAS_ESTADO_COMPROBANTE,
  ETIQUETAS_METODO_PAGO,
  OPCIONES_CUENTA_RECEPTORA,
  claseEstadoPago
} from '../../../reservas/models/reserva-presentacion';

type PestanaAccion = 'aprobar' | 'observar' | 'retener' | 'resolver';

/**
 * Página administrativa de detalle de reserva y gestión de pagos (/admin/reservas/:id).
 * Reemplaza al antiguo modal para ofrecer navegación directa por URL y mayor espacio de lectura.
 */
@Component({
  selector: 'vp-detalle-reserva-admin',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, ReservaDetalleContenido],
  templateUrl: './detalle-reserva-admin.html',
  styleUrls: ['../gestion.css', './reservas.css']
})
export class DetalleReservaAdmin {
  private readonly route = inject(ActivatedRoute);
  private readonly reservasRepo = inject(ReservasRepository);
  private readonly pagosRepo = inject(PagosRepository);
  private readonly usuariosRepo = inject(UsuariosRepository);
  private readonly auth = inject(AuthSessionService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  private consulta?: Subscription;
  private consultaImagen?: Subscription;
  private consultaCliente?: Subscription;
  private clienteSolicitadoId?: number;
  private idActual?: number;

  readonly etiquetasComprobante = ETIQUETAS_ESTADO_COMPROBANTE;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasAccion = ETIQUETAS_ACCION_RESERVA;
  readonly cuentasReceptoras = OPCIONES_CUENTA_RECEPTORA;
  readonly clasePago = claseEstadoPago;

  readonly detalle = signal<ReservaDetalleResponse | null>(null);
  readonly cargando = signal(true);
  readonly error = signal('');
  readonly noEncontrada = signal(false);

  readonly cliente = signal<UsuarioDetalle | null>(null);
  readonly cargandoCliente = signal(false);
  readonly errorCliente = signal('');
  readonly historialAbierto = signal(false);

  readonly versionMostrada = signal<number>(1);
  readonly comprobanteUrl = signal<string | null>(null);
  readonly cargandoComprobante = signal(false);
  readonly errorComprobante = signal('');

  readonly accionActiva = signal<PestanaAccion | null>(null);
  readonly procesando = signal(false);
  readonly mensajeAccion = signal('');
  readonly errorAccion = signal('');

  readonly puedeAprobar = computed(() => {
    const d = this.detalle();
    return !!d && d.estadoReserva === 'PENDIENTE' && !d.requiereRevisionManual;
  });
  readonly puedeObservar = computed(() => {
    const d = this.detalle();
    return !!d && d.estadoReserva === 'PENDIENTE';
  });
  readonly puedeRetener = computed(() => {
    const d = this.detalle();
    return !!d && (d.estadoReserva === 'PENDIENTE' || d.estadoReserva === 'OBSERVADA') && !d.requiereRevisionManual;
  });
  readonly puedeResolver = computed(() => {
    const d = this.detalle();
    return !!d && (d.estadoReserva === 'PENDIENTE' || d.estadoReserva === 'OBSERVADA') && d.requiereRevisionManual;
  });

  readonly aprobarForm = this.fb.group({
    cuentaReceptora: ['BCP_01' as CuentaReceptora, Validators.required],
    referenciaOperacion: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(100)]],
    importeVerificado: [0, [Validators.required, Validators.min(0.01)]]
  });

  readonly observarForm = this.fb.group({
    motivo: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(500)]],
    requiereRevisionManual: [false]
  });

  readonly retenerForm = this.fb.group({
    motivo: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(500)]]
  });

  readonly resolverForm = this.fb.group({
    decision: ['CONFIRMAR' as DecisionResolucion, Validators.required],
    motivo: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(500)]],
    cuentaReceptora: ['BCP_01' as CuentaReceptora, Validators.required],
    referenciaOperacion: ['', [Validators.maxLength(100)]],
    importeVerificado: [0, [Validators.min(0.01)]],
    confirmarSinAbono: [false]
  });

  constructor() {
    // Libera el ObjectURL temporal del comprobante al salir de la página para evitar fugas de memoria.
    this.destroyRef.onDestroy(() => {
      this.consulta?.unsubscribe();
      this.consultaImagen?.unsubscribe();
      this.limpiarComprobante();
      this.limpiarCliente();
    });

    // Reacciona al parámetro :id de la ruta /admin/reservas/:id.
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      const rawId = params.get('id') ?? '';
      const id = Number(rawId);
      if (!/^\d+$/.test(rawId) || !Number.isSafeInteger(id) || id <= 0 || !this.auth.esAdministrador()) {
        this.idActual = undefined;
        this.limpiarEstadoParaCarga();
        this.cargando.set(false);
        this.noEncontrada.set(true);
        return;
      }
      this.idActual = id;
      this.limpiarEstadoParaCarga();
      this.cargar();
    });
  }

  cargar() {
    if (!this.idActual) return;
    this.consulta?.unsubscribe();
    this.consultaImagen?.unsubscribe();
    this.cargando.set(true);
    this.error.set('');
    this.noEncontrada.set(false);

    this.consulta = this.reservasRepo.obtenerDetalle(this.idActual).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: d => {
        this.detalle.set(d);
        this.cargando.set(false);
        this.inicializarFormularios(d);
        this.cargarCliente();
        this.cargarComprobante(d.id, d.numeroVersion);
      },
      error: err => {
        if (err instanceof HttpErrorResponse && err.status === 404) {
          this.noEncontrada.set(true);
        } else {
          this.error.set(mensajeErrorApi(err, 'No pudimos cargar el detalle de la reserva.'));
        }
        this.cargando.set(false);
      }
    });
  }

  cargarComprobante(id: number, numeroVersion: number) {
    this.consultaImagen?.unsubscribe();
    this.versionMostrada.set(numeroVersion);
    this.cargandoComprobante.set(true);
    this.errorComprobante.set('');
    this.consultaImagen = this.pagosRepo.obtenerComprobanteBlob(id, numeroVersion).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: blob => {
        this.limpiarComprobante();
        this.comprobanteUrl.set(URL.createObjectURL(blob));
        this.cargandoComprobante.set(false);
      },
      error: () => {
        this.limpiarComprobante();
        this.errorComprobante.set('No pudimos cargar la imagen del comprobante.');
        this.cargandoComprobante.set(false);
      }
    });
  }

  cargarCliente(forzar = false) {
    const id = this.detalle()?.detalleAdministrativo?.clienteId;
    if (!id || !Number.isSafeInteger(id) || id <= 0) {
      this.limpiarCliente();
      this.errorCliente.set('Los datos del cliente no están disponibles.');
      return;
    }
    if (!forzar && this.clienteSolicitadoId === id && (this.cliente() || this.cargandoCliente())) return;
    this.limpiarCliente();
    this.clienteSolicitadoId = id;
    this.cargandoCliente.set(true);
    this.consultaCliente = this.usuariosRepo.detalle(id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: cliente => { this.cliente.set(cliente); this.cargandoCliente.set(false); },
      error: error => {
        this.errorCliente.set(mensajeErrorApi(error, 'No pudimos cargar los datos del cliente.'));
        this.cargandoCliente.set(false);
      }
    });
  }

  seleccionarAccion(accion: PestanaAccion) {
    if (this.procesando()) return;
    this.errorAccion.set('');
    this.accionActiva.set(accion);
  }

  async ejecutarAprobar() {
    const d = this.detalle();
    if (!d || !this.puedeAprobar() || this.procesando()) return;
    this.errorAccion.set('');
    if (this.aprobarForm.invalid) { this.aprobarForm.markAllAsTouched(); return; }

    const { cuentaReceptora, referenciaOperacion, importeVerificado } = this.aprobarForm.getRawValue();
    if (Math.abs(Number(importeVerificado) - d.precioTotal) > 0.001) {
      this.errorAccion.set(`El importe verificado debe coincidir exactamente con el total de la reserva (S/ ${d.precioTotal.toFixed(2)}).`);
      return;
    }

    this.procesando.set(true);
    try {
      await firstValueFrom(this.pagosRepo.aprobar(d.id, {
        numeroVersion: d.numeroVersion,
        movimiento: {
          cuentaReceptora,
          referenciaOperacion: referenciaOperacion.trim(),
          importeVerificado: Number(Number(importeVerificado).toFixed(2))
        }
      }));
      this.mensajeAccion.set('Pago aprobado y reserva confirmada correctamente.');
      this.cargar();
    } catch (err) {
      this.errorAccion.set(mensajeErrorApi(err, 'No se pudo aprobar el pago.'));
    } finally {
      this.procesando.set(false);
    }
  }

  async ejecutarObservar() {
    const d = this.detalle();
    if (!d || !this.puedeObservar() || this.procesando()) return;
    this.errorAccion.set('');
    if (this.observarForm.invalid) { this.observarForm.markAllAsTouched(); return; }

    const { motivo, requiereRevisionManual } = this.observarForm.getRawValue();
    this.procesando.set(true);
    try {
      await firstValueFrom(this.pagosRepo.observar(d.id, {
        motivo: motivo.trim(),
        requiereRevisionManual,
        numeroVersion: d.numeroVersion
      }));
      this.mensajeAccion.set('Comprobante observado correctamente.');
      this.cargar();
    } catch (err) {
      this.errorAccion.set(mensajeErrorApi(err, 'No se pudo observar el comprobante.'));
    } finally {
      this.procesando.set(false);
    }
  }

  async ejecutarRetener() {
    const d = this.detalle();
    if (!d || !this.puedeRetener() || this.procesando()) return;
    this.errorAccion.set('');
    if (this.retenerForm.invalid) { this.retenerForm.markAllAsTouched(); return; }

    const { motivo } = this.retenerForm.getRawValue();
    this.procesando.set(true);
    try {
      const actualizado = await firstValueFrom(this.reservasRepo.retener(d.id, motivo.trim()));
      this.detalle.set(actualizado);
      this.inicializarFormularios(actualizado);
      this.mensajeAccion.set('Reserva retenida para revisión manual.');
    } catch (err) {
      this.errorAccion.set(mensajeErrorApi(err, 'No se pudo retener la reserva.'));
    } finally {
      this.procesando.set(false);
    }
  }

  async ejecutarResolver() {
    const d = this.detalle();
    if (!d || !this.puedeResolver() || this.procesando()) return;
    this.errorAccion.set('');
    const valores = this.resolverForm.getRawValue();
    this.resolverForm.controls.motivo.markAsTouched();
    if (this.resolverForm.controls.motivo.invalid) return;

    if (valores.decision === 'CONFIRMAR') {
      const ref = valores.referenciaOperacion.trim();
      const imp = Number(valores.importeVerificado);
      if (!ref) {
        this.errorAccion.set('Ingresa la referencia de operación verificada en el banco.');
        return;
      }
      if (!Number.isFinite(imp) || Math.abs(imp - d.precioTotal) > 0.001) {
        this.errorAccion.set(`El importe verificado debe ser exactamente S/ ${d.precioTotal.toFixed(2)}.`);
        return;
      }
    } else if (!valores.confirmarSinAbono) {
      this.errorAccion.set('Debes confirmar explícitamente que verificaste los movimientos y no hubo ningún abono.');
      return;
    }

    this.procesando.set(true);
    try {
      await firstValueFrom(this.pagosRepo.resolver(d.id, {
        decision: valores.decision,
        numeroVersion: d.numeroVersion,
        motivo: valores.motivo.trim(),
        movimiento: valores.decision === 'CONFIRMAR'
          ? {
              cuentaReceptora: valores.cuentaReceptora,
              referenciaOperacion: valores.referenciaOperacion.trim(),
              importeVerificado: Number(Number(valores.importeVerificado).toFixed(2))
            }
          : null
      }));
      this.mensajeAccion.set(
        valores.decision === 'CONFIRMAR'
          ? 'Caso resuelto: reserva confirmada y pago aprobado.'
          : 'Caso resuelto: reserva cancelada sin abono.'
      );
      this.cargar();
    } catch (err) {
      this.errorAccion.set(mensajeErrorApi(err, 'No pudimos resolver la reserva.'));
    } finally {
      this.procesando.set(false);
    }
  }

  private limpiarEstadoParaCarga() {
    this.limpiarCliente();
    this.limpiarComprobante();
    this.historialAbierto.set(false);
    this.detalle.set(null);
    this.error.set('');
    this.noEncontrada.set(false);
    this.mensajeAccion.set('');
    this.errorAccion.set('');
    this.accionActiva.set(null);
  }

  private inicializarFormularios(d: ReservaDetalleResponse) {
    this.aprobarForm.reset({ cuentaReceptora: 'BCP_01', referenciaOperacion: '', importeVerificado: d.precioTotal });
    this.observarForm.reset({ motivo: '', requiereRevisionManual: false });
    this.retenerForm.reset({ motivo: '' });
    this.resolverForm.reset({
      decision: 'CONFIRMAR',
      motivo: '',
      cuentaReceptora: 'BCP_01',
      referenciaOperacion: '',
      importeVerificado: d.precioTotal,
      confirmarSinAbono: false
    });

    if (d.estadoReserva === 'PENDIENTE' && !d.requiereRevisionManual) this.accionActiva.set('aprobar');
    else if ((d.estadoReserva === 'PENDIENTE' || d.estadoReserva === 'OBSERVADA') && d.requiereRevisionManual) this.accionActiva.set('resolver');
    else if (d.estadoReserva === 'PENDIENTE') this.accionActiva.set('observar');
    else this.accionActiva.set(null);
  }

  private limpiarComprobante() {
    const actual = this.comprobanteUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteUrl.set(null);
    }
  }

  private limpiarCliente() {
    this.consultaCliente?.unsubscribe();
    this.clienteSolicitadoId = undefined;
    this.cliente.set(null);
    this.cargandoCliente.set(false);
    this.errorCliente.set('');
  }
}
