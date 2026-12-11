import { Component, DestroyRef, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription, firstValueFrom } from 'rxjs';
import { AuthSessionService } from '../../../../core/auth/auth-session.service';
import { AlertasService } from '../../../../core/services/alertas.service';
import { mensajeErrorApi } from '../../../../core/http/api-error';
import { validarArchivoImagen } from '../../../../shared/validators/imagen-archivo';
import { ReservasRepository } from '../../../reservas/data-access/reservas.repository';
import { PagosRepository } from '../../../reservas/data-access/pagos.repository';
import { CuentaReceptora, DecisionResolucion, MetodoPago, ReservaDetalleResponse } from '../../../reservas/models/reserva';
import { ReservaDetalleContenido } from '../../../reservas/components/reserva-detalle-contenido';
import { UsuariosRepository } from '../../data-access/usuarios.repository';
import { UsuarioDetalle } from '../../models/usuario';
import {
  ETIQUETAS_ACCION_RESERVA,
  ETIQUETAS_CUENTA_RECEPTORA,
  ETIQUETAS_ESTADO_COMPROBANTE,
  ETIQUETAS_ESTADO_DEVOLUCION,
  ETIQUETAS_METODO_PAGO,
  OPCIONES_CUENTA_RECEPTORA,
  OPCIONES_METODO_PAGO,
  claseEstadoDevolucion,
  claseEstadoPago
} from '../../../reservas/models/reserva-presentacion';

type PestanaAccion = 'aprobar' | 'observar' | 'retener' | 'resolver' | 'cancelar';
type TipoCancelacionRetenida = 'CON_DEVOLUCION' | 'SIN_DEVOLUCION';

// Calcula los días calendario entre hoy en hora de Lima y una fecha ISO (YYYY-MM-DD).
function calcularDiasHastaSalidaLima(fechaSalida: string): number {
  const hoyIso = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Lima',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(new Date());
  const inicioHoy = Date.parse(`${hoyIso}T00:00:00Z`);
  const inicioSalida = Date.parse(`${fechaSalida}T00:00:00Z`);
  if (!Number.isFinite(inicioHoy) || !Number.isFinite(inicioSalida)) return 0;
  return Math.round((inicioSalida - inicioHoy) / 86_400_000);
}

/**
 * Página administrativa de detalle de reserva y gestión de pagos (/admin/reservas/:id).
 * Reemplaza al antiguo modal para ofrecer navegación directa por URL y mayor espacio de lectura.
 */
@Component({
  selector: 'vp-detalle-reserva-admin',
  imports: [CurrencyPipe, DatePipe, ReactiveFormsModule, RouterLink, ReservaDetalleContenido],
  templateUrl: './detalle-reserva-admin.html',
  styleUrls: ['../gestion.css', './reservas.css']
})
export class DetalleReservaAdmin {
  private readonly route = inject(ActivatedRoute);
  private readonly reservasRepo = inject(ReservasRepository);
  private readonly pagosRepo = inject(PagosRepository);
  private readonly usuariosRepo = inject(UsuariosRepository);
  private readonly auth = inject(AuthSessionService);
  private readonly alertas = inject(AlertasService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder).nonNullable;

  private readonly devolucionDialog = viewChild<ElementRef<HTMLDialogElement>>('devolucionDialog');

  private consulta?: Subscription;
  private consultaImagen?: Subscription;
  private consultaImagenDevolucion?: Subscription;
  private consultaCliente?: Subscription;
  private timerMensaje?: ReturnType<typeof setTimeout>;
  private clienteSolicitadoId?: number;
  private idActual?: number;

  readonly etiquetasComprobante = ETIQUETAS_ESTADO_COMPROBANTE;
  readonly etiquetasMetodo = ETIQUETAS_METODO_PAGO;
  readonly etiquetasAccion = ETIQUETAS_ACCION_RESERVA;
  readonly etiquetasDevolucion = ETIQUETAS_ESTADO_DEVOLUCION;
  readonly etiquetasCuenta = ETIQUETAS_CUENTA_RECEPTORA;
  readonly metodosPago = OPCIONES_METODO_PAGO;
  readonly cuentasReceptoras = OPCIONES_CUENTA_RECEPTORA;
  readonly clasePago = claseEstadoPago;
  readonly claseDevolucion = claseEstadoDevolucion;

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

  // Estado del módulo de devoluciones (#8): visualización de comprobante y modal de registro.
  readonly comprobanteDevolucionUrl = signal<string | null>(null);
  readonly cargandoComprobanteDevolucion = signal(false);
  readonly errorComprobanteDevolucion = signal('');
  readonly modalDevolucionAbierto = signal(false);
  readonly archivoDevolucion = signal<File | null>(null);
  readonly vistaPreviaDevolucionUrl = signal<string | null>(null);
  readonly errorArchivoDevolucion = signal('');
  readonly errorModalDevolucion = signal('');
  readonly guardandoDevolucion = signal(false);

  readonly devolucionAdmin = computed(() => this.detalle()?.detalleAdministrativo?.devolucionAdmin ?? null);
  readonly puedeRegistrarDevolucion = computed(() => this.devolucionAdmin()?.estado === 'PENDIENTE');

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
  readonly puedeCancelarConfirmada = computed(() => {
    const d = this.detalle();
    return !!d && d.estadoReserva === 'CONFIRMADA' && calcularDiasHastaSalidaLima(d.fechaSalida) > 0;
  });
  readonly puedeCancelarRetenida = computed(() => this.puedeResolver());
  readonly puedeCancelar = computed(() => this.puedeCancelarConfirmada() || this.puedeCancelarRetenida());

  // Vista informativa de la política para reservas confirmadas (el cálculo oficial lo aplica el backend).
  readonly politicaCancelacionConfirmada = computed(() => {
    const d = this.detalle();
    if (!d || d.estadoReserva !== 'CONFIRMADA') return null;
    const dias = calcularDiasHastaSalidaLima(d.fechaSalida);
    if (dias <= 0) return null;
    if (dias >= 7) {
      return {
        dias,
        porcentaje: 100,
        montoEstimado: d.precioTotal,
        requiereDevolucion: true,
        resumen: `Faltan ${dias} días · Devolución 100%: S/ ${d.precioTotal.toFixed(2)}`
      };
    }
    if (dias >= 3) {
      const monto = Math.round(d.precioTotal * 70) / 100;
      return {
        dias,
        porcentaje: 70,
        montoEstimado: monto,
        requiereDevolucion: true,
        resumen: `Faltan ${dias} días · Devolución 70%: S/ ${monto.toFixed(2)}`
      };
    }
    return {
      dias,
      porcentaje: 0,
      montoEstimado: 0,
      requiereDevolucion: false,
      resumen: `Falta${dias === 1 ? '' : 'n'} ${dias} día${dias === 1 ? '' : 's'} · Sin devolución`
    };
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

  readonly cancelarForm = this.fb.group({
    tipoCancelacion: ['CON_DEVOLUCION' as TipoCancelacionRetenida, Validators.required],
    motivo: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(500)]],
    montoDevolucion: [0, [Validators.min(0.01)]],
    confirmarSinAbono: [false]
  });

  // Formulario del modal para completar una devolución pendiente (#8).
  readonly devolucionForm = this.fb.group({
    metodoDevolucion: ['YAPE' as MetodoPago, Validators.required],
    cuentaOrigen: ['BCP_01' as CuentaReceptora, Validators.required],
    referenciaOperacion: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(100)]],
    destinoDevolucion: ['', [Validators.maxLength(120)]],
    observacion: ['', [Validators.maxLength(500)]]
  });

  constructor() {
    // Libera los ObjectURL temporales al salir de la página para evitar fugas de memoria.
    this.destroyRef.onDestroy(() => {
      this.consulta?.unsubscribe();
      this.consultaImagen?.unsubscribe();
      this.consultaImagenDevolucion?.unsubscribe();
      this.limpiarComprobante();
      this.limpiarComprobanteDevolucion();
      this.limpiarVistaPreviaDevolucion();
      this.limpiarCliente();
      this.limpiarTimerMensaje();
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
        const dev = d.detalleAdministrativo?.devolucionAdmin;
        if (dev?.estado === 'COMPLETADA' && dev.tieneComprobante) {
          this.cargarComprobanteDevolucion(d.id);
        } else {
          this.limpiarComprobanteDevolucion();
        }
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

  cargarComprobanteDevolucion(id: number) {
    this.consultaImagenDevolucion?.unsubscribe();
    this.cargandoComprobanteDevolucion.set(true);
    this.errorComprobanteDevolucion.set('');
    this.consultaImagenDevolucion = this.reservasRepo
      .obtenerComprobanteDevolucionBlob(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: blob => {
          this.limpiarComprobanteDevolucion();
          this.comprobanteDevolucionUrl.set(URL.createObjectURL(blob));
          this.cargandoComprobanteDevolucion.set(false);
        },
        error: () => {
          this.limpiarComprobanteDevolucion();
          this.errorComprobanteDevolucion.set('No pudimos cargar la imagen del comprobante de devolución.');
          this.cargandoComprobanteDevolucion.set(false);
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
      this.mostrarMensajeAccion('Pago aprobado y reserva confirmada correctamente.');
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
      this.mostrarMensajeAccion('Comprobante observado correctamente.');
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
      this.mostrarMensajeAccion('Reserva retenida para revisión manual.');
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
      this.errorAccion.set('Marca la confirmación de que no hubo abono.');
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
      this.mostrarMensajeAccion(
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

  async ejecutarCancelar() {
    const d = this.detalle();
    if (!d || !this.puedeCancelar() || this.procesando()) return;
    this.errorAccion.set('');

    const valores = this.cancelarForm.getRawValue();
    this.cancelarForm.controls.motivo.markAsTouched();
    if (this.cancelarForm.controls.motivo.invalid) {
      this.errorAccion.set('Ingresa el motivo de cancelación.');
      return;
    }

    const motivo = valores.motivo.trim();
    const esRetenida = this.puedeCancelarRetenida();

    // Validaciones previas específicas para reserva retenida según el selector de 2 opciones.
    if (esRetenida && valores.tipoCancelacion === 'CON_DEVOLUCION') {
      const monto = Number(valores.montoDevolucion);
      const montoRedondeado = Math.round(monto * 100) / 100;
      if (!Number.isFinite(monto) || monto <= 0 || Math.abs(monto - montoRedondeado) > 0.0001) {
        this.errorAccion.set('Ingresa un monto a devolver válido mayor a 0 (máximo 2 decimales).');
        return;
      }
    } else if (esRetenida && valores.tipoCancelacion === 'SIN_DEVOLUCION' && !valores.confirmarSinAbono) {
      this.errorAccion.set('Marca la confirmación de que no hubo abono.');
      return;
    }

    const textoConfirmacion = esRetenida
      ? valores.tipoCancelacion === 'CON_DEVOLUCION'
        ? `Devolución pendiente: S/ ${Number(valores.montoDevolucion).toFixed(2)}`
        : `Reserva #${d.id} · Cancelación sin abono.`
      : this.politicaCancelacionConfirmada()?.resumen ?? `Reserva #${d.id}`;

    const confirmado = await this.alertas.confirmar(
      `¿Cancelar la reserva #${d.id}?`,
      textoConfirmacion,
      'Sí, cancelar reserva'
    );
    if (!confirmado) return;

    this.procesando.set(true);
    try {
      if (esRetenida && valores.tipoCancelacion === 'SIN_DEVOLUCION') {
        await firstValueFrom(this.pagosRepo.resolver(d.id, {
          decision: 'CANCELAR_SIN_ABONO',
          numeroVersion: d.numeroVersion,
          motivo,
          movimiento: null
        }));
        this.mostrarMensajeAccion('Reserva cancelada sin devolución (sin abono verificado).');
      } else {
        const res = await firstValueFrom(this.reservasRepo.cancelar(d.id, {
          motivo,
          montoDevolucion: esRetenida ? Number(Number(valores.montoDevolucion).toFixed(2)) : null
        }));
        this.mostrarMensajeAccion(
          res.requiereDevolucion && res.montoDevuelto !== null
            ? `Reserva cancelada · Devolución pendiente: S/ ${res.montoDevuelto.toFixed(2)}`
            : 'Reserva cancelada · Sin devolución.'
        );
      }
      this.cargar();
    } catch (err) {
      this.errorAccion.set(mensajeErrorApi(err, 'No pudimos cancelar la reserva.'));
    } finally {
      this.procesando.set(false);
    }
  }

  abrirModalDevolucion() {
    const d = this.detalle();
    if (!d || !this.puedeRegistrarDevolucion() || this.guardandoDevolucion()) return;
    this.devolucionForm.reset({
      metodoDevolucion: d.metodoPago,
      cuentaOrigen: 'BCP_01',
      referenciaOperacion: '',
      destinoDevolucion: '',
      observacion: ''
    });
    this.archivoDevolucion.set(null);
    this.errorArchivoDevolucion.set('');
    this.errorModalDevolucion.set('');
    this.limpiarVistaPreviaDevolucion();
    this.modalDevolucionAbierto.set(true);
    this.mostrarDialogoDevolucion();
  }

  cerrarModalDevolucion() {
    if (this.guardandoDevolucion()) return;
    this.modalDevolucionAbierto.set(false);
    this.limpiarVistaPreviaDevolucion();
    this.ocultarDialogoDevolucion();
  }

  private mostrarDialogoDevolucion() {
    const dialog = this.devolucionDialog()?.nativeElement;
    if (!dialog) return;
    if (typeof dialog.showModal === 'function') {
      if (!dialog.open) dialog.showModal();
    } else {
      dialog.setAttribute('open', '');
    }
  }

  private ocultarDialogoDevolucion() {
    const dialog = this.devolucionDialog()?.nativeElement;
    if (!dialog) return;
    if (typeof dialog.close === 'function') {
      if (dialog.open) dialog.close();
    } else {
      dialog.removeAttribute('open');
    }
  }

  onDialogCancel(event: Event) {
    event.preventDefault();
    this.cerrarModalDevolucion();
  }

  archivoDevolucionCambiado(event: Event) {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0] ?? null;
    this.errorModalDevolucion.set('');
    this.limpiarVistaPreviaDevolucion();

    const error = validarArchivoImagen(archivo, 'el comprobante de devolución');
    if (error) {
      this.archivoDevolucion.set(null);
      this.errorArchivoDevolucion.set(error);
      return;
    }

    this.archivoDevolucion.set(archivo);
    this.errorArchivoDevolucion.set('');
    if (archivo) {
      this.vistaPreviaDevolucionUrl.set(URL.createObjectURL(archivo));
    }
  }

  async ejecutarRegistrarDevolucion() {
    const d = this.detalle();
    const dev = this.devolucionAdmin();
    if (!d || !dev || !this.puedeRegistrarDevolucion() || this.guardandoDevolucion()) return;

    this.errorModalDevolucion.set('');
    this.devolucionForm.markAllAsTouched();

    const archivo = this.archivoDevolucion();
    const errorArchivo = validarArchivoImagen(archivo, 'el comprobante de devolución');
    if (errorArchivo) {
      this.errorArchivoDevolucion.set(errorArchivo);
    }
    if (this.devolucionForm.invalid || !archivo || errorArchivo) {
      this.errorModalDevolucion.set('Completa los campos obligatorios y adjunta una imagen válida del comprobante.');
      return;
    }

    const valores = this.devolucionForm.getRawValue();
    const referencia = valores.referenciaOperacion.trim();
    const destino = valores.destinoDevolucion.trim();
    const observacion = valores.observacion.trim();

    // Cerramos temporalmente el <dialog> nativo para que SweetAlert2 no quede oculto detrás de la Top Layer.
    this.ocultarDialogoDevolucion();
    const confirmado = await this.alertas.confirmar(
      `¿Registrar devolución de la reserva #${d.id}?`,
      `S/ ${dev.montoDevuelto.toFixed(2)} · ${this.etiquetasMetodo[valores.metodoDevolucion]} · Ref. ${referencia}`,
      'Sí, registrar devolución'
    );
    this.mostrarDialogoDevolucion();
    if (!confirmado) return;

    this.guardandoDevolucion.set(true);
    try {
      await firstValueFrom(this.reservasRepo.completarDevolucion(d.id, {
        metodoDevolucion: valores.metodoDevolucion,
        cuentaOrigen: valores.cuentaOrigen,
        referenciaOperacion: referencia,
        destinoDevolucion: destino || null,
        observacion: observacion || null
      }, archivo));
      this.guardandoDevolucion.set(false);
      this.cerrarModalDevolucion();
      this.mostrarMensajeAccion(`Devolución por S/ ${dev.montoDevuelto.toFixed(2)} registrada correctamente.`);
      this.cargar();
    } catch (err) {
      this.errorModalDevolucion.set(mensajeErrorApi(err, 'No pudimos registrar la devolución.'));
      this.guardandoDevolucion.set(false);
    }
  }

  cerrarMensajeAccion() {
    this.limpiarTimerMensaje();
    this.mensajeAccion.set('');
  }

  private mostrarMensajeAccion(texto: string) {
    // Muestra el aviso y lo oculta automáticamente a los 4 s para no recargar la pantalla.
    this.limpiarTimerMensaje();
    this.mensajeAccion.set(texto);
    this.timerMensaje = setTimeout(() => {
      this.mensajeAccion.set('');
      this.timerMensaje = undefined;
    }, 4000);
  }

  private limpiarTimerMensaje() {
    if (this.timerMensaje) {
      clearTimeout(this.timerMensaje);
      this.timerMensaje = undefined;
    }
  }

  private limpiarEstadoParaCarga() {
    this.limpiarCliente();
    this.limpiarComprobante();
    this.limpiarComprobanteDevolucion();
    this.historialAbierto.set(false);
    this.detalle.set(null);
    this.error.set('');
    this.noEncontrada.set(false);
    this.cerrarMensajeAccion();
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
    this.cancelarForm.reset({
      tipoCancelacion: 'CON_DEVOLUCION',
      motivo: '',
      montoDevolucion: d.precioTotal,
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

  private limpiarComprobanteDevolucion() {
    const actual = this.comprobanteDevolucionUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.comprobanteDevolucionUrl.set(null);
    }
  }

  private limpiarVistaPreviaDevolucion() {
    const actual = this.vistaPreviaDevolucionUrl();
    if (actual) {
      URL.revokeObjectURL(actual);
      this.vistaPreviaDevolucionUrl.set(null);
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
