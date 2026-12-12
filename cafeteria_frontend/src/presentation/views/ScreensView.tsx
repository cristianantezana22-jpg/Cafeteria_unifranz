import { useEffect, useState } from 'react'
import type { Category } from '../../domain/models/Category'
import type { CustomerBlock, OrderStatus, Product } from '../../domain/models'
import type { PaymentMethod } from '../../domain/models/Payment'
import { CategoryFilter } from '../components/FiltroCategoria/FiltroCategoria'
import { PaymentModal } from '../components/ModalPago/ModalPago'
import { ProductOptionsPicker } from '../components/SelectorOpcionesProducto/SelectorOpcionesProducto'
import { SoldOutBadge } from '../components/InsigniaAgotado/InsigniaAgotado'
import { ConfirmacionTicket } from '../components/ModalConfirmacionPedido/ConfirmacionTicket'
import { useRealtimeEvents } from '../hooks/useRealtimeEvents'
import {
  getCategories,
  getCustomerOrderStatus,
  getProducts,
  placeCustomerOrder,
} from '../../infrastructure/api/cafeteria'
import './estilos-pantallas.css'

type KioskCartItem = {
  key: string
  product: Product
  quantity: number
  optionIds: number[]
}

function cartItemKey(productId: string, optionIds: number[]) {
  return `${productId}:${[...optionIds].sort((a, b) => a - b).join(',')}`
}

type TicketState = {
  id: string
  number: string | number
  orderStatus: OrderStatus
  createdAt: string
  items: {
    name: string
    quantity: number
    subtotal: number
  }[]
  total: number
}

function formatPrice(price: number) {
  return `Bs ${Number(price).toFixed(2)}`
}

function priceWithOptions(product: Product, optionIds: number[]) {
  return Number(product.price) + product.options
    .filter((option) => optionIds.includes(option.id))
    .reduce((sum, option) => sum + option.additionalPrice, 0)
}

export function VistaPantallas() {
  const [products, setProducts] = useState<Product[]>([])
  const [categories, setCategories] = useState<Category[]>([])
  const [cartItems, setCartItems] = useState<KioskCartItem[]>([])
  const [activeCategory, setActiveCategory] = useState('all')
  const [selectedOptions, setSelectedOptions] = useState<Record<string, number[]>>({})
  const [isPaymentModalOpen, setIsPaymentModalOpen] = useState(false)
  const [ticket, setTicket] = useState<TicketState | null>(null)
  const [selectedBlock, setSelectedBlock] = useState<CustomerBlock | null>(null)
  const [isLoading, setIsLoading] = useState(false)
  const [isSubmittingOrder, setIsSubmittingOrder] = useState(false)
  const [checkoutError, setCheckoutError] = useState('')
  const [catalogError, setCatalogError] = useState('')

  const itemCount = cartItems.reduce((count, item) => count + item.quantity, 0)
  const cartTotal = cartItems.reduce(
    (total, item) => total + priceWithOptions(item.product, item.optionIds) * item.quantity,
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
  const visibleProducts =
    activeCategory === 'all'
      ? productsForBlock
      : productsForBlock.filter((product) => product.category === selectedCategory?.nombre)

  function refreshOrderStatus() {
    if (!ticket) return
    getCustomerOrderStatus(ticket.id)
      .then((tracking) => setTicket((current) =>
        current?.id === ticket.id ? { ...current, orderStatus: tracking.status } : current,
      ))
      .catch(() => {})
  }

  function refreshProducts() {
    if (!selectedBlock) return
    getProducts(selectedBlock)
      .then((fresh) => {
        setProducts(fresh)
        setCartItems((items) =>
          items.filter(({ product }) => fresh.find((p) => p.id === product.id)?.available !== false),
        )
      })
      .catch(() => {})
  }

  useRealtimeEvents({
    'products-changed': refreshProducts,
    'orders-changed': refreshOrderStatus,
    reconnected: () => {
      refreshProducts()
      refreshOrderStatus()
    },
  })

  function resetKiosk() {
    setTicket(null)
    setIsPaymentModalOpen(false)
    setCartItems([])
    setActiveCategory('all')
    setSelectedBlock(null)
    setCheckoutError('')
  }

  useEffect(() => {
    if (!selectedBlock) {
      setProducts([])
      setCategories([])
      setIsLoading(false)
      return
    }
    let isMounted = true
    setIsLoading(true)
    Promise.all([getProducts(selectedBlock), getCategories(selectedBlock)])
      .then(([loadedProducts, loadedCategories]) => {
        if (!isMounted) return
        setProducts(loadedProducts)
        setCategories(loadedCategories)
      })
      .catch((error: unknown) => {
        if (isMounted) {
          setCatalogError(
            error instanceof Error
              ? `No hay productos disponibles en el menú actual. ${error.message}`
              : 'No hay productos disponibles en el menú actual.',
          )
        }
      })
      .finally(() => {
        if (isMounted) setIsLoading(false)
      })

    return () => {
      isMounted = false
    }
  }, [selectedBlock])

  useEffect(() => {
    if (!ticket) return
    const intervalId = window.setInterval(refreshOrderStatus, 5_000)
    return () => window.clearInterval(intervalId)
  }, [ticket?.id])

  function seleccionarBloque(bloque: CustomerBlock) {
    setSelectedBlock(bloque)
    setActiveCategory('all')
    setCartItems([])
    setSelectedOptions({})
    setCatalogError('')
    setIsLoading(true)
  }

  function addToCart(product: Product, optionIds: number[]) {
    if (
      !selectedBlock ||
      !product.available ||
      (selectedBlock === 'BLOQUE_B' && product.category.toLowerCase().startsWith('almuerzo'))
    ) return
    const key = cartItemKey(product.id, optionIds)
    setCheckoutError('')
    setCartItems((items) => {
      const currentItem = items.find((item) => item.key === key)
      if (currentItem) {
        return items.map((item) =>
          item.key === key
            ? { ...item, quantity: item.quantity + 1 }
            : item,
        )
      }
      return [...items, { key, product, quantity: 1, optionIds }]
    })
    setSelectedOptions((current) => ({ ...current, [product.id]: [] }))
  }

  function changeQuantity(key: string, delta: number) {
    setCartItems((items) =>
      items.flatMap((item) => {
        if (item.key !== key) return [item]
        const quantity = item.quantity + delta
        return quantity > 0 ? [{ ...item, quantity }] : []
      }),
    )
  }

  function removeFromCart(key: string) {
    setCartItems((items) => items.filter((item) => item.key !== key))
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
      setTicket({
        id: order.id,
        number: order.orderNumber ?? order.id,
        orderStatus: 'PENDIENTE',
        createdAt: order.createdAt,
        items: order.items.map((item) => ({
          name: item.options.length ? `${item.name} (${item.options.join(', ')})` : item.name,
          quantity: item.quantity,
          subtotal: item.subtotal,
        })),
        total: order.total,
      })
      setCartItems([])
      setIsPaymentModalOpen(false)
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
    <>
      {!selectedBlock && (
        <main className="kiosk-block-selection">
          <h1>Selecciona tu bloque</h1>
          <div>
            <button type="button" onClick={() => seleccionarBloque('BLOQUE_A')}>
              <strong>Bloque A</strong>
              <span>Ver menú del bloque A</span>
            </button>
            <button type="button" onClick={() => seleccionarBloque('BLOQUE_B')}>
              <strong>Bloque B</strong>
              <span>Ver menú del bloque B</span>
            </button>
          </div>
        </main>
      )}
      {selectedBlock && (
        <main className="kiosk-screen">
          <aside className="kiosk-order-panel" aria-label="Tu pedido">
            <div className="kiosk-order-top">
              <div className="kiosk-brand" aria-label="Cafetería Unifranz">
                <span className="kiosk-brand-mark" aria-hidden="true">C</span>
                <span><strong>CAFETERÍA UNIFRANZ</strong></span>
              </div>
              <div className="kiosk-order-heading">
                <div>
                  <h1>Tu pedido</h1>
                  <button
                    className="kiosk-change-block"
                    type="button"
                    onClick={() => seleccionarBloque(selectedBlock === 'BLOQUE_A' ? 'BLOQUE_B' : 'BLOQUE_A')}
                  >
                    Cambiar a {selectedBlock === 'BLOQUE_A' ? 'Bloque B' : 'Bloque A'}
                  </button>
                </div>
                <span className="kiosk-item-count">{itemCount}</span>
              </div>
            </div>

            <div className="kiosk-cart-list" aria-live="polite">
              {cartItems.length === 0 ? (
                <div className="kiosk-empty-cart">
                  <span aria-hidden="true">＋</span>
                  <strong>Carrito vacío</strong>
                </div>
              ) : (
                cartItems.map(({ key, product, quantity, optionIds }) => (
                  <article className="kiosk-cart-item" key={key}>
                    <div className="kiosk-cart-item-info">
                      <strong>{product.name}</strong>
                      {optionIds.length > 0 && (
                        <span>
                          {product.options
                            .filter((option) => optionIds.includes(option.id))
                            .map((option) => option.name)
                            .join(', ')}
                        </span>
                      )}
                      <span>{formatPrice(priceWithOptions(product, optionIds))} c/u</span>
                      <div className="kiosk-quantity-control" aria-label={`Cantidad de ${product.name}`}>
                        <button
                          type="button"
                          onClick={() => changeQuantity(key, -1)}
                          aria-label={`Quitar una unidad de ${product.name}`}
                        >−</button>
                        <span>{quantity}</span>
                        <button
                          type="button"
                          onClick={() => changeQuantity(key, 1)}
                          aria-label={`Agregar una unidad de ${product.name}`}
                        >+</button>
                      </div>
                    </div>
                    <div className="kiosk-cart-item-end">
                      <strong>{formatPrice(priceWithOptions(product, optionIds) * quantity)}</strong>
                      <button
                        className="kiosk-remove-item"
                        type="button"
                        onClick={() => removeFromCart(key)}
                        aria-label={`Eliminar ${product.name}`}
                      >Eliminar</button>
                    </div>
                  </article>
                ))
              )}
            </div>

            <div className="kiosk-order-footer">
              <div className="kiosk-total-row">
                <span>Total</span>
                <strong>{formatPrice(cartTotal)}</strong>
              </div>
              <button
                className="kiosk-pay-button"
                type="button"
                onClick={() => {
                  setCheckoutError('')
                  setIsPaymentModalOpen(true)
                }}
                disabled={cartItems.length === 0 || isSubmittingOrder}
              >
                PAGAR AHORA <span aria-hidden="true">→</span>
              </button>
            </div>
          </aside>

          <section className="kiosk-menu-panel" aria-labelledby="kiosk-menu-title">
            <header className="kiosk-menu-header">
              <div>
                <h2 id="kiosk-menu-title">Menú</h2>
              </div>
              <span className="kiosk-menu-header-mark" aria-hidden="true">
                <svg viewBox="0 0 32 32" focusable="false">
                  <path d="M7 12h16v7a7 7 0 0 1-7 7h-2a7 7 0 0 1-7-7v-7Z" />
                  <path d="M23 14h2a4 4 0 0 1 0 8h-3M10 5c0 2 2 2 2 4m5-4c0 2 2 2 2 4" />
                  <path d="M5 29h22" />
                </svg>
              </span>
            </header>

            <div className="kiosk-menu-scroll">
              <CategoryFilter
                categories={filterCategories}
                activeCategory={activeCategory}
                onSelect={setActiveCategory}
              />

              {isLoading ? (
                <p className="kiosk-menu-status" role="status">Cargando…</p>
              ) : catalogError ? (
                <p className="kiosk-menu-status" role="alert">{catalogError}</p>
              ) : visibleProducts.length === 0 ? (
                <p className="kiosk-menu-status" role="status">
                  No hay productos disponibles en el menú actual.
                </p>
              ) : (
                <div className="kiosk-product-grid">
                  {visibleProducts.map((product) => {
                    const selectedOptionIds = selectedOptions[product.id] ?? []
                    const requiredGroups = new Set(
                      product.options.filter((option) => option.required).map((option) => option.group),
                    )
                    const selectedGroups = new Set(
                      product.options
                        .filter((option) => selectedOptionIds.includes(option.id))
                        .map((option) => option.group),
                    )
                    const hasRequiredSelection = [...requiredGroups].every((group) => selectedGroups.has(group))
                    return (
                    <article className={`kiosk-product-card${product.available ? '' : ' is-soldout'}`} key={product.id}>
                      <div className="kiosk-product-image">
                        {product.imageUrl.trim() && (
                          <img
                            src={product.imageUrl}
                            alt=""
                            loading="lazy"
                            onError={(event) => {
                              event.currentTarget.style.visibility = 'hidden'
                            }}
                          />
                        )}
                        {!product.available && (
                          <SoldOutBadge label={product.stock === 0 ? 'Sin stock' : 'No disponible'} />
                        )}
                        <span className="kiosk-product-category">{product.category}</span>
                      </div>
                      <div className="kiosk-product-info">
                        <div>
                          <h3>{product.name}</h3>
                          <p>{product.description}</p>
                        </div>
                        <ProductOptionsPicker
                          options={product.options}
                          selectedOptionIds={selectedOptionIds}
                          onChange={(optionIds) => setSelectedOptions((current) => ({
                            ...current,
                            [product.id]: optionIds,
                          }))}
                        />
                        <div className="kiosk-product-action">
                          <strong>{formatPrice(Number(product.price))}</strong>
                          <button
                            type="button"
                            disabled={!product.available || !hasRequiredSelection}
                            onClick={() => addToCart(product, selectedOptionIds)}
                            aria-label={`Agregar ${product.name} al pedido`}
                          >
                            {product.available
                              ? <>Agregar <span aria-hidden="true">+</span></>
                              : product.stock === 0 ? 'Sin stock' : 'No disponible'}
                          </button>
                        </div>
                      </div>
                    </article>
                    )
                  })}
                </div>
              )}
            </div>
          </section>
        </main>
      )}

      {isPaymentModalOpen && (
        <PaymentModal
          variant="screen"
          total={cartTotal}
          onClose={() => {
            if (!isSubmittingOrder) {
              setIsPaymentModalOpen(false)
              setCheckoutError('')
            }
          }}
          onConfirm={confirmPayment}
          error={checkoutError}
        />
      )}

      {ticket && (
        <ConfirmacionTicket
          orderNumber={ticket.number}
          orderStatus={ticket.orderStatus}
          createdAt={ticket.createdAt}
          items={ticket.items}
          total={ticket.total}
          onDone={resetKiosk}
        />
      )}
    </>
  )
}