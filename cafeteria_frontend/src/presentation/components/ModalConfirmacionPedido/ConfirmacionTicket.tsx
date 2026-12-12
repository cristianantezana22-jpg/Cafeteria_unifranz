import type { OrderStatus } from '../../../domain/models'
import { STATUS_LABELS } from '../TarjetaPedidoCajero/TarjetaPedidoCajero.logic'
import './estilos-confirmacion-ticket.css'

type ConfirmacionTicketProps = {
  orderNumber: string | number
  orderStatus: OrderStatus
  createdAt: string
  items: {
    name: string
    quantity: number
    subtotal: number
  }[]
  total: number
  onDone: () => void
}

export function ConfirmacionTicket({
  orderNumber,
  orderStatus,
  createdAt,
  items,
  total,
  onDone,
}: ConfirmacionTicketProps) {
  return (
    <div className="ticket-modal-backdrop">
      <section
        className="ticket-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="ticket-modal-title"
      >
        <h2 id="ticket-modal-title">Pedido registrado</h2>
        <p className="ticket-order-number">
          {`Ticket ${orderNumber}`}
        </p>
        <p className="ticket-current-status" role="status">
          Estado: {STATUS_LABELS[orderStatus]}
        </p>
        <div className="ticket-receipt">
          <strong>Recibo QR</strong>
          <time dateTime={createdAt}>
            {new Date(createdAt).toLocaleString('es-BO')}
          </time>
          <ul>
            {items.map((item, index) => (
              <li key={`${item.name}-${index}`}>
                <span>{item.quantity} × {item.name}</span>
                <strong>Bs {item.subtotal.toFixed(2)}</strong>
              </li>
            ))}
          </ul>
          <div className="ticket-receipt-total">
            <span>Total</span>
            <strong>Bs {total.toFixed(2)}</strong>
          </div>
        </div>
        <div className="ticket-actions">
          <button className="ticket-done" type="button" onClick={onDone}>
            Nuevo pedido
          </button>
        </div>
      </section>
    </div>
  )
}
