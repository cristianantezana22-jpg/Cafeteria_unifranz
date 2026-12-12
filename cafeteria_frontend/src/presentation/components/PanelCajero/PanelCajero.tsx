import { useState } from 'react'
import { Button } from '../Boton/Boton'
import { getCardDetails } from '../TarjetaPedidoCajero/TarjetaPedidoCajero.logic'
import '../TarjetaPedidoCajero/cashier-order-card.css'
import { Icon } from '../Icono/Icono'
import { FILTERS, useCashierBoard } from './PanelCajero.logic'
import { CashierMenuView } from '../../views/CashierMenuView'
import { ThemeToggle } from '../AlternarTema/AlternarTema'
import './cashier-board.css'

export function CashierBoard() {
  const [activeSection, setActiveSection] = useState<'orders' | 'menu'>('orders')
  const {
    userName,
    profile,
    filter,
    setFilter,
    counts,
    visibleOrders,
    isLoading,
    updatingId,
    error,
    handleAdvance,
    handleCancel,
    handleLogout,
    refresh,
  } = useCashierBoard()

  if (activeSection === 'menu') {
    return (
      <CashierMenuView
        onBackToOrders={() => setActiveSection('orders')}
        onLogout={handleLogout}
      />
    )
  }

  return (
    <main className="cashier-page">
      <div className="cashier-dashboard-shell">
        <aside className="cashier-dashboard-sidebar" aria-label="Navegación de caja">
          <div className="cashier-dashboard-brand">
            <span aria-hidden="true">U</span>
            <strong>CAFETERÍA UNIFRANZ</strong>
          </div>
          <nav className="cashier-dashboard-nav">
            <button
              className="is-active"
              type="button"
              aria-current="page"
              onClick={() => setActiveSection('orders')}
            >
              <Icon name="list" size={17} />
              <span>Pedidos</span>
              <strong>{counts.TODOS}</strong>
            </button>
            <button type="button" onClick={() => setActiveSection('menu')}>
              <Icon name="store" size={17} />
              <span>Menú</span>
            </button>
          </nav>
          <div className="cashier-dashboard-account">
            <div>
              <strong>{userName || 'Cajero'}</strong>
              <span>{profile?.block.toLocaleUpperCase('es-BO') ?? 'CAJA'}</span>
            </div>
            <ThemeToggle />
            <Button variant="outlined" onClick={handleLogout}>
              Cerrar sesión
              <span aria-hidden="true">↗</span>
            </Button>
          </div>
        </aside>

        <section className="cashier-dashboard-main" aria-labelledby="orders-title">
          <header className="cashier-dashboard-heading">
            <div>
              <h1 id="orders-title">Pedidos</h1>
              {profile && !profile.canManageLunch && <p>Almuerzos: solo Bloque A.</p>}
            </div>
            <button className="cashier-refresh" type="button" onClick={refresh}>
              <Icon name="refresh" size={15} /> Actualizar
            </button>
          </header>

          <div className="cashier-metrics" aria-label="Resumen de pedidos">
            <article className="cashier-metric">
              <span>Pedidos totales</span>
              <strong>{counts.TODOS}</strong>
            </article>
            <article className="cashier-metric">
              <span>Pendientes</span>
              <strong>{counts.PENDIENTE}</strong>
            </article>
            <article className="cashier-metric">
              <span>En preparación</span>
              <strong>{counts.EN_PREPARACION}</strong>
            </article>
          </div>

          <section className="cashier-dashboard-panel" aria-label="Pedidos de clientes">
            <div className="section-heading">
              <div>
                <h2>Pedidos</h2>
              </div>
            </div>

            <div className="cashier-filters" role="tablist" aria-label="Filtrar por estado">
              {FILTERS.map((item) => (
                <button
                  key={item.value}
                  type="button"
                  role="tab"
                  aria-selected={filter === item.value}
                  className={`cashier-filter${filter === item.value ? ' is-active' : ''}`}
                  onClick={() => setFilter(item.value)}
                >
                  {item.label}
                  <span>{counts[item.value].toString().padStart(2, '0')}</span>
                </button>
              ))}
            </div>

            {error && (
              <p className="status-message error-message cashier-error" role="alert">
                {error}
              </p>
            )}
            {isLoading && <p className="status-message">Cargando pedidos…</p>}
            {!isLoading && visibleOrders.length === 0 && !error && (
              <p className="status-message cashier-empty">
                <Icon name="list" size={22} />
                No hay pedidos en este estado.
              </p>
            )}

            {visibleOrders.length > 0 && (
              <div className="cashier-orders-table-wrap">
                <table className="cashier-orders-table">
                  <thead>
                    <tr>
                      <th scope="col">Ticket</th>
                      <th scope="col">Cliente y productos</th>
                      <th scope="col">Estado</th>
                      <th scope="col">Total</th>
                      <th scope="col">Acciones</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visibleOrders.map((order) => {
                      const details = getCardDetails(order)
                      const isUpdating = updatingId === order.id

                      return (
                        <tr key={order.id} className={`cashier-order-row cashier-order-row--${order.status.toLowerCase()}`}>
                          <td data-label="Ticket">
                            <div className="cashier-table-ticket">
                              <strong>{order.ticket}</strong>
                              <span>{details.formattedTime}</span>
                            </div>
                          </td>
                          <td data-label="Cliente y productos">
                            <div className="cashier-table-customer">
                              <strong>{order.customerName}</strong>
                              <span>{details.paymentLabel}</span>
                              {order.isLunch && <span className="order-card__tag">ALMUERZO</span>}
                            </div>
                            <ul className="cashier-table-items">
                              {order.items.map((item, index) => (
                                <li key={`${order.id}-${index}`}>
                                  <span>{item.quantity} × {item.name}</span>
                                  <strong>Bs {item.subtotal.toFixed(2)}</strong>
                                </li>
                              ))}
                            </ul>
                          </td>
                          <td data-label="Estado">
                            <div className="cashier-table-status">
                              <span className={`order-card__status order-card__status--${order.status.toLowerCase()}`}>
                                <Icon name={details.statusIcon} size={15} />
                                {details.statusLabel}
                              </span>
                              {order.status !== 'CANCELADO' && (
                                <div className="cashier-table-steps" aria-label="Avance del pedido">
                                  {details.steps.map((step) => (
                                    <i
                                      key={step.status}
                                      className={[
                                        step.isDone ? 'is-done' : '',
                                        step.isCurrent ? 'is-current' : '',
                                        step.isSkipped ? 'is-skipped' : '',
                                      ].filter(Boolean).join(' ')}
                                      title={step.label}
                                    />
                                  ))}
                                </div>
                              )}
                            </div>
                          </td>
                          <td data-label="Total" className="cashier-table-total">{details.formattedTotal}</td>
                          <td data-label="Acciones">
                            {details.lockedByBlock && (
                              <p className="order-card__locked cashier-table-lock">
                                <Icon name="lock" size={14} /> Solo la caja del Bloque A gestiona almuerzos
                              </p>
                            )}
                            {(details.canAdvance || details.canCancel) && (
                              <div className="order-card__actions cashier-table-actions">
                                {details.canCancel && (
                                  <button
                                    className="order-card__cancel"
                                    type="button"
                                    disabled={isUpdating}
                                    onClick={() => handleCancel(order)}
                                  >
                                    <Icon name="x" size={14} /> Rechazar
                                  </button>
                                )}
                                {details.canAdvance && (
                                  <button
                                    className="order-card__advance"
                                    type="button"
                                    disabled={isUpdating}
                                    onClick={() => handleAdvance(order)}
                                  >
                                    {isUpdating ? 'Actualizando…' : details.actionLabel}
                                    <Icon name="arrow-right" size={16} className="icon--inverse" />
                                  </button>
                                )}
                              </div>
                            )}
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
          <footer className="cashier-dashboard-footer">CAFETERÍA UNIFRANZ</footer>
        </section>
      </div>
    </main>
  )
}
