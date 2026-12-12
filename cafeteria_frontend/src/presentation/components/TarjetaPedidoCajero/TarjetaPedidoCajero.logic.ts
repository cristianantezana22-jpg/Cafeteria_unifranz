import type { CashierOrder, OrderStatus } from '../../../domain/models'
import type { IconName } from '../Icono/Icono.logic'

export type CashierOrderCardProps = {
  order: CashierOrder
  isUpdating: boolean
  onAdvance: (order: CashierOrder) => void
  onCancel: (order: CashierOrder) => void
}

export const STATUS_FLOW: OrderStatus[] = [
  'PENDIENTE',
  'EN_PREPARACION',
  'LISTO',
  'ENTREGADO',
]

export const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDIENTE: 'Pedido recibido',
  EN_PREPARACION: 'En preparación',
  LISTO: 'Listo para recoger',
  ENTREGADO: 'Completado',
  CANCELADO: 'Pedido cancelado',
}

export const STATUS_ICONS: Record<OrderStatus, IconName> = {
  PENDIENTE: 'wallet',
  EN_PREPARACION: 'flame',
  LISTO: 'bell',
  ENTREGADO: 'check',
  CANCELADO: 'x',
}

const ACTION_LABELS: Partial<Record<OrderStatus, string>> = {
  EN_PREPARACION: 'Iniciar preparación',
  LISTO: 'Marcar listo',
  ENTREGADO: 'Entregar pedido',
}

export function getStatusSteps(orderStatus: OrderStatus) {
  const currentStep = STATUS_FLOW.indexOf(orderStatus)
  return STATUS_FLOW.map((status, index) => ({
    status,
    label: STATUS_LABELS[status],
    isDone: currentStep >= 0 && index <= currentStep,
    isCurrent: index === currentStep,
  }))
}

export function getCardDetails(order: CashierOrder) {
  const currentStep = STATUS_FLOW.indexOf(order.status)
  const canAct = order.isEditable && order.nextStatus !== null
  const lockedByBlock =
    !order.isEditable && (order.nextStatus !== null || order.isCancellable)
  const actionLabel =
    order.nextStatus ? (ACTION_LABELS[order.nextStatus] ?? '') : ''
  const steps = STATUS_FLOW.map((status, index) => {
    return {
      status,
      label: STATUS_LABELS[status],
      isDone: currentStep >= 0 && index <= currentStep,
      isCurrent: index === currentStep,
      isSkipped: false,
    }
  })

  return {
    statusLabel: STATUS_LABELS[order.status],
    statusIcon: STATUS_ICONS[order.status],
    steps,
    actionLabel,
    canAdvance: canAct,
    canCancel: order.isEditable && order.isCancellable,
    lockedByBlock,
    formattedTotal: `Bs ${order.total.toFixed(2)}`,
    formattedTime: new Intl.DateTimeFormat('es-BO', {
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(order.createdAt)),
    paymentLabel: order.paymentMethod ?? 'SIN PAGO',
  }
}
