import { useNavigate } from '@tanstack/react-router'
import { useEffect, useState } from 'react'
import type { Category, CustomerBlock, CustomerOrder, OrderStatus, Product } from '../../domain/models'
import type { PaymentMethod } from '../../domain/models/Payment'
import type { CustomerOrderHistory } from '../../domain/models'
import type { ReceiptData } from '../../application/receipts/datosRecibo'
import { descargarReciboPdf } from '../../application/receipts/descargarReciboPdf'
import { Button } from '../components/Boton/Boton'
import { CartItem as CartItemRow } from '../components/ArticuloCarrito/ArticuloCarrito'
import { CategoryFilter } from '../components/FiltroCategoria/FiltroCategoria'
import { CustomerHeader } from '../components/CabeceraCliente/CabeceraCliente'
import { PaymentModal } from '../components/ModalPago/ModalPago'
import { ProductCard } from '../components/TarjetaProducto/TarjetaProducto'
import {
  getCategories,
  getCustomerOrderStatus,
  getCustomerOrderHistory,
  getCurrentSession,
  getFeaturedProducts,
  logoutCustomer,
  placeCustomerOrder,
} from '../../infrastructure/api/cafeteria'
import { STATUS_LABELS, getStatusSteps } from '../components/TarjetaPedidoCajero/TarjetaPedidoCajero.logic'
import '../components/TarjetaPedidoCajero/cashier-order-card.css'
import { useRealtimeEvents } from '../hooks/useRealtimeEvents'

type CartItem = {
  key: string
  product: Product
  quantity: number
  optionIds: number[]
}

function cartItemKey(productId: string, optionIds: number[]) {
  return `${productId}:${[...optionIds].sort((a, b) => a - b).join(',')}`
}

export function VistaCliente() {
  const navigate = useNavigate()
  const [session, setSession] = useState<ReturnType<typeof getCurrentSession>>(null)
  const [products, setProducts] = useState<Product[]>([])
  const [categories, setCategories] = useState<Category[]>([])
  const [selectedBlock, setSelectedBlock] = useState<CustomerBlock | null>(null)
  const [activeCategory, setActiveCategory] = useState('all')
  const [cartItems, setCartItems] = useState<CartItem[]>([])
  const [isLoading, setIsLoading] = useState(false)
  const [isSubmittingOrder, setIsSubmittingOrder] = useState(false)
  const [isPaymentModalOpen, setIsPaymentModalOpen] = useState(false)
  const [hasError, setHasError] = useState(false)
  const [checkoutError, setCheckoutError] = useState('')
  const [orderConfirmation, setOrderConfirmation] = useState<CustomerOrder | null>(null)
  const [orderStatus, setOrderStatus] = useState<OrderStatus | null>(null)
  const [orderHistory, setOrderHistory] = useState<CustomerOrderHistory[]>([])
  const [historyLoading, setHistoryLoading] = useState(false)
  const [historyError, setHistoryError] = useState('')
  const cartItemCount = cartItems.reduce((count, item) => count + item.quantity, 0)
  const cartTotal = cartItems.reduce(
    (total, item) => {
      const optionPrice = item.product.options
        .filter((option) => item.optionIds.includes(option.id))
        .reduce((sum, option) => sum + option.additionalPrice, 0)
      return total + (Number(item.product.price) + optionPrice) * item.quantity
    },
    0,
  )
  const filterCategories: Category[] = [
    { id: 'all', nombre: 'Todos' },
    ...categories.filter((category) =>
      selectedBlock !== 'BLOQUE_B' || !category.nombre.toLowerCase().startsWith('almuerzo'),
    ),
  ]
  const selectedCategory = categories.find(
    (category) => category.id === activeCategory,
  )
  const productsForBlock = selectedBlock === 'BLOQUE_B'
    ? products.filter((product) => !product.category.toLowerCase().startsWith('almuerzo'))
    : products
  const visibleProducts = activeCategory === 'all'
    ? productsForBlock
    : productsForBlock.filter((product) => product.category === selectedCategory?.nombre)

  useEffect(() => {
    setSession(getCurrentSession())
  }, [])

  useEffect(() => {
    if (!selectedBlock) {
      setProducts([])
      setCategories([])
      setIsLoading(false)
      return
    }
    let isMounted = true
    setIsLoading(true)
    setHasError(false)
    Promise.all([getFeaturedProducts(selectedBlock), getCategories(selectedBlock)])
      .then(([featured, loadedCategories]) => {
        if (isMounted) {
          setProducts(featured)
          setCategories(loadedCategories)
        }
      })
      .catch(() => {
        if (isMounted) setHasError(true)
      })
      .finally(() => {
        if (isMounted) setIsLoading(false)
      })

    return () => {
      isMounted = false
    }
  }, [selectedBlock])

  function refreshProducts() {
    if (!selectedBlock) return
    getFeaturedProducts(selectedBlock)
      .then((fresh) => {
        setProducts(fresh)
        const soldOut = cartItems.filter(
          ({ product }) => fresh.find((p) => p.id === product.id)?.available === false,
        )
        if (soldOut.length > 0) {
          setCartItems((items) =>
            items.filter((i) => !soldOut.some((s) => s.product.id === i.product.id)),
          )
          setCheckoutError(
            `Se agotó: ${soldOut.map((s) => s.product.name).join(', ')}. Lo quitamos de tu carrito.`,
          )
        }
      })
      .catch(() => {})
  }

  function refreshOrderStatus() {
    if (!session || !orderConfirmation) return
    getCustomerOrderStatus(orderConfirmation.id)
      .then((tracking) => setOrderStatus(tracking.status))
      .catch(() => {})
  }

  function refreshOrderHistory() {
    if (!session) return
    getCustomerOrderHistory()
      .then((history) => {
        setOrderHistory(history)
        setHistoryError('')
      })
      .catch(() => setHistoryError('No se pudo actualizar el historial.'))
  }

  useEffect(() => {
    if (!session) return
    let active = true
    setHistoryLoading(true)
    setHistoryError('')
    const refresh = () => {
      getCustomerOrderHistory()
        .then((history) => {
          if (active) {
            setOrderHistory(history)
            setHistoryError('')
          }
        })
        .catch(() => {
          if (active) setHistoryError('No se pudo actualizar el historial.')
        })
        .finally(() => {
          if (active) setHistoryLoading(false)
        })
    }
    refresh()
    const intervalId = window.setInterval(refresh, 5_000)
    return () => {
      active = false
      window.clearInterval(intervalId)
    }
  }, [session?.token])

  useEffect(() => {
    if (!session || !orderConfirmation) return
    let active = true
    const refresh = () => {
      getCustomerOrderStatus(orderConfirmation.id)
        .then((tracking) => {
          if (active) setOrderStatus(tracking.status)
        })
        .catch(() => {})
    }
    void refresh()
    const intervalId = window.setInterval(refresh, 5_000)
    return () => {
      active = false
      window.clearInterval(intervalId)
    }
  }, [session, orderConfirmation])

  useRealtimeEvents({
    'products-changed': refreshProducts,
    'orders-changed': () => {
      refreshOrderStatus()
      refreshOrderHistory()
    },
    reconnected: () => {
      refreshProducts()
      refreshOrderStatus()
      refreshOrderHistory()
    },
  })

  function handleLogout() {
    logoutCustomer()
    void navigate({ to: '/' })
  }

  function seleccionarBloque(bloque: CustomerBlock) {
    setSelectedBlock(bloque)
    setActiveCategory('all')
    setCartItems([])
    setOrderConfirmation(null)
    setOrderStatus(null)
    setCheckoutError('')
  }

  function descargarRecibo(order: CustomerOrderHistory) {
    const fecha = new Date(order.createdAt)
    const receipt: ReceiptData = {
      ticketCode: order.ticket,
      date: new Intl.DateTimeFormat('es-BO', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
      }).format(fecha),
      time: new Intl.DateTimeFormat('es-BO', {
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
      }).format(fecha),
      status: STATUS_LABELS[order.status],
      items: order.items.map((item) => ({
        name: item.options.length ? `${item.name} (${item.options.join(', ')})` : item.name,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        subtotal: item.subtotal,
      })),
      total: order.total,
    }
    descargarReciboPdf(receipt)
  }

  function handleAddToCart(product: Product, optionIds: number[]) {
    if (
      !selectedBlock ||
      !product.available ||
      (selectedBlock === 'BLOQUE_B' && product.category.toLowerCase().startsWith('almuerzo'))
    ) return
    const key = cartItemKey(product.id, optionIds)
    setOrderConfirmation(null)
    setCheckoutError('')
    setCartItems((items) => {
      const existingItem = items.find((item) => item.key === key)
      if (existingItem) {
        return items.map((item) =>
          item.key === key
            ? { ...item, quantity: item.quantity + 1 }
            : item,
        )
      }
      return [...items, { key, product, quantity: 1, optionIds }]
    })
  }

  function handleQuantityChange(key: string, change: number) {
    setCartItems((items) =>
      items.map((item) =>
        item.key === key
          ? { ...item, quantity: Math.max(1, item.quantity + change) }
          : item,
      ),
    )
  }

  function handleRemoveFromCart(key: string) {
    setCartItems((items) => items.filter((item) => item.key !== key))
  }

  function handleCheckout() {
    if (!selectedBlock || cartItems.length === 0 || isSubmittingOrder) return

    setCheckoutError('')
    setIsPaymentModalOpen(true)
  }

  async function confirmPayment(method: PaymentMethod = 'QR') {
    if (!selectedBlock || cartItems.length === 0 || isSubmittingOrder) return

    setIsSubmittingOrder(true)
    setCheckoutError('')
    try {
      const order = await placeCustomerOrder({
        items: cartItems.map(({ product, quantity, optionIds }) => ({
          productId: product.id,
          quantity,
          optionIds,
        })),
        serviceMode: 'COMER_AQUI',
        paymentMethod: method,
        bloque: selectedBlock,
        totalAmount: cartTotal,
      })
      setOrderConfirmation(order)
      setOrderStatus('PENDIENTE')
      setCartItems([])
      setIsPaymentModalOpen(false)
      refreshOrderHistory()
    } catch (error) {
      setCheckoutError(
        error instanceof Error
          ? `No pudimos confirmar tu pedido: ${error.message}`
          : 'No pudimos confirmar tu pedido. Inténtalo nuevamente.',
      )
    } finally {
      setIsSubmittingOrder(false)
    }
  }

  return (
    <main className="customer-page">
      <CustomerHeader
        customerName={session?.customer.name ?? 'Cliente'}
        cartItemCount={cartItemCount}
        onLogout={handleLogout}
      />

      <section className="welcome-band">
        <div>
          <h1>Menú de la cafetería</h1>
        </div>
      </section>

      <section className="customer-block-selector" aria-labelledby="block-selector-title">
        <h2 id="block-selector-title">Selecciona tu bloque</h2>
        <div>
          <button
            type="button"
            className={selectedBlock === 'BLOQUE_A' ? 'active' : ''}
            aria-pressed={selectedBlock === 'BLOQUE_A'}
            onClick={() => seleccionarBloque('BLOQUE_A')}
          >
            Bloque A
          </button>
          <button
            type="button"
            className={selectedBlock === 'BLOQUE_B' ? 'active' : ''}
            aria-pressed={selectedBlock === 'BLOQUE_B'}
            onClick={() => seleccionarBloque('BLOQUE_B')}
          >
            Bloque B
          </button>
        </div>
      </section>

      <section id="featured" className="featured-section" aria-labelledby="featured-title">
        <div className="section-heading">
          <div>
            <h2 id="featured-title">Productos</h2>
          </div>
        </div>

        {selectedBlock && !isLoading && !hasError && (
          <CategoryFilter
            categories={filterCategories}
            activeCategory={activeCategory}
            onSelect={setActiveCategory}
          />
        )}

        {isLoading && <p className="status-message">Preparando la vitrina…</p>}
        {hasError && (
          <p className="status-message error-message" role="alert">
            No pudimos cargar el menú. Comprueba que el servidor esté activo.
          </p>
        )}
        {!isLoading && !hasError && visibleProducts.length === 0 && (
          <p className="status-message">
            {selectedBlock ? 'No hay productos disponibles.' : 'Selecciona un bloque para ver el menú.'}
          </p>
        )}

        {!isLoading && !hasError && visibleProducts.length > 0 && (
          <div className="product-grid">
            {visibleProducts.map((product, index) => (
              <ProductCard
                key={product.id}
                product={product}
                index={index}
                onAddToCart={handleAddToCart}
              />
            ))}
          </div>
        )}
      </section>

      <section id="cart" className="cart-section" aria-labelledby="cart-title">
        <div className="section-heading">
          <div>
            <h2 id="cart-title">Carrito</h2>
          </div>
        </div>

        <div className={`customer-order-layout${orderConfirmation ? ' is-confirmed' : ''}`}>
          {orderConfirmation && (
            <aside className="customer-order-tracking" aria-label="Seguimiento de tu pedido">
              <span className="customer-ticket-label">Ticket</span>
              <strong className="customer-ticket-number">
                {orderConfirmation.orderNumber ?? orderConfirmation.id}
              </strong>
              <div className="customer-order-status">
                <span>Estado del pedido</span>
                <strong>{orderStatus ? STATUS_LABELS[orderStatus] : 'Consultando…'}</strong>
              </div>
              {orderStatus && orderStatus !== 'CANCELADO' && (
                <ol className="order-steps">
                  {getStatusSteps(orderStatus).map((step) => (
                    <li
                      key={step.status}
                      className={[
                        'order-steps__item',
                        step.isDone ? 'is-done' : '',
                        step.isCurrent ? 'is-current' : '',
                      ]
                        .filter(Boolean)
                        .join(' ')}
                      title={step.label}
                    >
                      <i />
                      <span className="order-card__ticket-label">{step.label}</span>
                    </li>
                  ))}
                </ol>
              )}
            </aside>
          )}
          <div className="customer-order-content">
            {orderConfirmation && (
              <div className="order-confirmation" role="status">
                <strong>Pedido registrado</strong>
              </div>
            )}
            {checkoutError && (
              <p className="form-error checkout-error" role="alert">{checkoutError}</p>
            )}
            {cartItems.length === 0 ? (
              !orderConfirmation && (
                <p className="cart-empty">
                  Carrito vacío.
                </p>
              )
            ) : (
              <>
                <div className="cart-list">
                  {cartItems.map(({ key, product, quantity, optionIds }) => (
                    <CartItemRow
                      key={key}
                      itemKey={key}
                      product={product}
                      quantity={quantity}
                      optionIds={optionIds}
                      onQuantityChange={handleQuantityChange}
                      onRemove={handleRemoveFromCart}
                    />
                  ))}
                </div>
                <div className="cart-checkout">
                  <div className="cart-total">
                    <span>Total del pedido</span>
                    <strong>Bs {cartTotal.toFixed(2)}</strong>
                  </div>
                  <Button
                    variant="checkout"
                    onClick={() => void handleCheckout()}
                    disabled={isSubmittingOrder}
                  >
                    {isSubmittingOrder ? 'Confirmando…' : 'Confirmar pedido'}
                    <span aria-hidden="true">→</span>
                  </Button>
                </div>
              </>
            )}
          </div>
        </div>
      </section>

      <section className="customer-order-history" aria-labelledby="order-history-title">
        <div className="section-heading">
          <div>
            <h2 id="order-history-title">Mis pedidos</h2>
          </div>
        </div>
        {historyLoading ? (
          <p className="status-message">Cargando pedidos…</p>
        ) : historyError ? (
          <p className="status-message error-message" role="alert">{historyError}</p>
        ) : orderHistory.length === 0 ? (
          <p className="status-message">Aún no tienes pedidos.</p>
        ) : (
          <div className="customer-history-list">
            {orderHistory.map((order) => (
              <article className="customer-history-card" key={order.id}>
                <div>
                  <strong className="customer-history-ticket">Ticket {order.ticket}</strong>
                  <span>{STATUS_LABELS[order.status]} · {order.block}</span>
                  <span>{new Intl.DateTimeFormat('es-BO', {
                    dateStyle: 'medium',
                    timeStyle: 'short',
                  }).format(new Date(order.createdAt))}</span>
                </div>
                <div className="customer-history-total">
                  <strong>Bs {order.total.toFixed(2)}</strong>
                  <button type="button" onClick={() => descargarRecibo(order)}>
                    Descargar recibo
                  </button>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>

      <footer className="customer-footer">
        <span>CAFETERÍA UNIFRANZ</span>
      </footer>
      {isPaymentModalOpen && (
        <PaymentModal
          variant="customer"
          onClose={() => {
            if (!isSubmittingOrder) setIsPaymentModalOpen(false)
          }}
          onConfirm={confirmPayment}
          error={checkoutError}
        />
      )}
    </main>
  )
}