import { useEffect, useState, type FormEvent } from 'react'
import type {
  MenuCategory,
  MenuProduct,
  MenuProductRequest,
} from '../../domain/models'
import {
  getCurrentSession,
  getMenuCategories,
  getMenuProducts,
  setProductAvailability,
  updateMenuProduct,
} from '../../infrastructure/api/cafeteria'
import { useRealtimeEvents } from '../hooks/useRealtimeEvents'
import { ThemeToggle } from '../components/AlternarTema/AlternarTema'
import './cashier-menu-view.css'
import './cashier-menu-availability.css'

type Section = 'menu' | 'categories'
type MenuForm = {
  name: string
  description: string
  categoryId: string
  price: string
  featured: boolean
}
type CashierMenuViewProps = {
  onBackToOrders: () => void
  onLogout: () => void
}

const emptyForm: MenuForm = {
  name: '',
  description: '',
  categoryId: '',
  price: '',
  featured: false,
}

function isSessionExpired(error: unknown) {
  return (
    typeof error === 'object' &&
    error !== null &&
    'status' in error &&
    error.status === 401
  )
}

export function CashierMenuView({ onBackToOrders, onLogout }: CashierMenuViewProps) {
  const session = getCurrentSession()
  const [section, setSection] = useState<Section>('menu')
  const [products, setProducts] = useState<MenuProduct[]>([])
  const [categories, setCategories] = useState<MenuCategory[]>([])
  const [search, setSearch] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('all')
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [isLoading, setIsLoading] = useState(true)
  const [isFormOpen, setIsFormOpen] = useState(false)
  const [editingProduct, setEditingProduct] = useState<MenuProduct | null>(null)
  const [form, setForm] = useState<MenuForm>(emptyForm)
  const [isSaving, setIsSaving] = useState(false)
  const [togglingId, setTogglingId] = useState<string | null>(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  async function loadMenu(
    silent = false,
    currentPage = page,
    currentSearch = search,
    currentCategoryFilter = categoryFilter,
  ) {
    if (!silent) setIsLoading(true)
    setError('')
    try {
      const [menuPage, menuCategories] = await Promise.all([
        getMenuProducts(
          currentPage,
          currentSearch,
          currentCategoryFilter === 'all' ? null : Number(currentCategoryFilter),
        ),
        getMenuCategories(),
      ])
      setProducts(menuPage.content)
      setTotalElements(menuPage.totalElements)
      setTotalPages(menuPage.totalPages)
      if (menuPage.totalPages > 0 && currentPage >= menuPage.totalPages) {
        setPage(menuPage.totalPages - 1)
      }
      setCategories(menuCategories)
    } catch (loadError) {
      if (isSessionExpired(loadError)) {
        onLogout()
        return
      }
      setError(loadError instanceof Error ? loadError.message : 'No se pudo cargar el menú.')
    } finally {
      if (!silent) setIsLoading(false)
    }
  }

  useEffect(() => {
    void loadMenu(false, page, search, categoryFilter)
  }, [page, search, categoryFilter])

  useRealtimeEvents({
    'products-changed': () => void loadMenu(true, page, search, categoryFilter),
    reconnected: () => void loadMenu(true, page, search, categoryFilter),
  })

  function openEditForm(product: MenuProduct) {
    setEditingProduct(product)
    setForm({
      name: product.name,
      description: product.description,
      categoryId: String(product.categoryId),
      price: String(product.price),
      featured: product.featured,
    })
    setError('')
    setIsFormOpen(true)
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!editingProduct) return
    setIsSaving(true)
    setError('')
    const request: MenuProductRequest = {
      name: form.name.trim(),
      description: form.description.trim(),
      categoryId: Number(form.categoryId),
      price: Number(form.price),
      featured: form.featured,
    }
    try {
      const updated = await updateMenuProduct(editingProduct.id, request)
      setProducts((current) => current.map((p) => (p.id === updated.id ? updated : p)))
      setNotice('El producto se actualizó correctamente.')
      setIsFormOpen(false)
    } catch (saveError) {
      if (isSessionExpired(saveError)) {
        onLogout()
        return
      }
      setError(saveError instanceof Error ? saveError.message : 'No se pudo guardar el producto.')
    } finally {
      setIsSaving(false)
    }
  }

  async function handleToggleAvailability(product: MenuProduct) {
    setTogglingId(product.id)
    setError('')
    setNotice('')
    try {
      const result = await setProductAvailability(product.id, !product.available)
      setProducts((current) =>
        current.map((p) => (p.id === result.id ? { ...p, available: result.available } : p)),
      )
      setNotice(result.available ? 'Producto habilitado.' : 'Producto deshabilitado.')
    } catch (toggleError) {
      if (isSessionExpired(toggleError)) {
        onLogout()
        return
      }
      setError(toggleError instanceof Error ? toggleError.message : 'No se pudo cambiar el estado.')
    } finally {
      setTogglingId(null)
    }
  }

  return (
    <main className="cashier-menu-dashboard">
      <aside className="cashier-menu-sidebar">
        <div className="cashier-menu-brand">
          <span className="cashier-menu-brand-mark">C</span>
          <span>
            <strong>CAFETERÍA</strong>
            <span>UNIFRANZ · CAJA</span>
          </span>
        </div>

        <nav className="cashier-menu-navigation" aria-label="Navegación de caja">
          <button className="cashier-menu-nav-item" onClick={onBackToOrders} type="button">
            <span aria-hidden="true">▤</span>
            Pedidos
          </button>
          <button
            className={section === 'menu' ? 'cashier-menu-nav-item is-active' : 'cashier-menu-nav-item'}
            onClick={() => setSection('menu')}
            type="button"
          >
            <span aria-hidden="true">▦</span>
            Menú
          </button>
          <button
            className={
              section === 'categories' ? 'cashier-menu-nav-item is-active' : 'cashier-menu-nav-item'
            }
            onClick={() => setSection('categories')}
            type="button"
          >
            <span aria-hidden="true">◫</span>
            Categorías
            <span className="cashier-menu-nav-count">{categories.length}</span>
          </button>
        </nav>

        <div className="cashier-menu-sidebar-bottom">
          <div className="cashier-menu-profile">
            <span className="cashier-menu-avatar">
              {(session?.customer.name ?? 'C').slice(0, 1).toUpperCase()}
            </span>
            <span className="cashier-menu-profile-copy">
              <strong>{session?.customer.name ?? 'Cajero'}</strong>
            </span>
          </div>
          <button className="cashier-menu-logout" onClick={onLogout} type="button">
            <span aria-hidden="true">↪</span>
            Cerrar sesión
          </button>
        </div>
      </aside>

      <section className="cashier-menu-main">
        <header className="cashier-menu-topbar">
          <div className="cashier-menu-breadcrumb">Caja <span>/</span> Menú</div>
          <div className="cashier-menu-topbar-date">
            <ThemeToggle />
          </div>
        </header>

        <div className="cashier-menu-content">
          <div className="cashier-menu-page-heading">
            <div>
              <h1>{section === 'menu' ? 'Menú' : 'Categorías'}</h1>
            </div>
          </div>

          {error && !isFormOpen && (
            <div className="cashier-menu-alert cashier-menu-alert-error" role="alert">
              <span>{error}</span>
              <button onClick={() => void loadMenu()} type="button">Reintentar</button>
            </div>
          )}
          {notice && <div className="cashier-menu-alert cashier-menu-alert-success" role="status">{notice}</div>}

          <div className="cashier-menu-stats">
            <article className="cashier-menu-stat-card">
              <span className="cashier-menu-stat-icon stat-icon-violet">▦</span>
              <span className="cashier-menu-stat-label">PRODUCTOS EN MENÚ</span>
              <strong>{totalElements}</strong>
            </article>
            <article className="cashier-menu-stat-card">
              <span className="cashier-menu-stat-icon stat-icon-peach">◫</span>
              <span className="cashier-menu-stat-label">CATEGORÍAS</span>
              <strong>{categories.length}</strong>
            </article>
            <article className="cashier-menu-stat-card">
              <span className="cashier-menu-stat-icon stat-icon-green">✦</span>
              <span className="cashier-menu-stat-label">MENÚ DESTACADO</span>
              <strong>{products.filter((product) => product.featured).length}</strong>
            </article>
          </div>

          {section === 'menu' ? (
            <section className="cashier-menu-panel">
              <div className="cashier-menu-panel-heading">
                <div>
                  <h2>Productos</h2>
                </div>
                <span className="cashier-menu-results-count">{totalElements} productos</span>
              </div>
              <div className="cashier-menu-toolbar">
                <label className="cashier-menu-search">
                  <span aria-hidden="true">⌕</span>
                  <input
                    aria-label="Buscar productos"
                    onChange={(event) => {
                      setSearch(event.target.value)
                      setPage(0)
                    }}
                    placeholder="Buscar producto..."
                    value={search}
                  />
                </label>
                <label>
                  Descripción
                  <input
                    maxLength={500}
                    onChange={(event) => setForm({ ...form, description: event.target.value })}
                    value={form.description}
                  />
                </label>
                <label className="cashier-menu-filter">
                  <span>Filtrar por</span>
                  <select
                    aria-label="Filtrar por categoría"
                    onChange={(event) => {
                      setCategoryFilter(event.target.value)
                      setPage(0)
                    }}
                    value={categoryFilter}
                  >
                    <option value="all">Todas las categorías</option>
                    {categories.map((category) => (
                      <option key={category.id} value={category.id}>{category.name}</option>
                    ))}
                  </select>
                </label>
              </div>

              {isLoading ? (
                <div className="cashier-menu-empty-state">Cargando productos...</div>
              ) : products.length === 0 ? (
                <div className="cashier-menu-empty-state">
                  <span className="cashier-menu-empty-icon">▦</span>
                  <strong>{products.length ? 'No encontramos productos' : 'Tu menú está vacío'}</strong>
                  {products.length > 0 && <p>Sin resultados. Ajusta la búsqueda.</p>}
                </div>
              ) : (
                <div className="cashier-menu-table-wrap">
                  <table className="cashier-menu-table">
                    <thead>
                      <tr>
                        <th>PRODUCTO</th>
                        <th>CATEGORÍA</th>
                        <th>PRECIO</th>
                        <th>STOCK</th>
                        <th>ESTADO</th>
                        <th className="cashier-menu-actions-heading">ACCIONES</th>
                      </tr>
                    </thead>
                    <tbody>
                      {products.map((product) => (
                        <tr key={product.id}>
                          <td>
                            <div className="cashier-menu-product-cell">
                              <span className="cashier-menu-product-avatar">
                                {product.name.slice(0, 1).toUpperCase()}
                              </span>
                              <strong>{product.name}</strong>
                            </div>
                          </td>
                          <td><span className="cashier-menu-category-tag">{product.category}</span></td>
                          <td className="cashier-menu-price">Bs {product.price.toFixed(2)}</td>
                          <td>{product.stock}</td>
                          <td>
                            <span
                              className={
                                product.available === false
                                  ? 'cashier-menu-badge is-unavailable'
                                  : product.featured
                                    ? 'cashier-menu-badge is-featured'
                                    : 'cashier-menu-badge'
                              }
                            >
                              <span />
                              {product.stock === 0
                                ? 'Sin stock'
                                : product.available === false
                                  ? 'Inactivo'
                                : product.featured
                                  ? 'Destacado'
                                  : 'Disponible'}
                            </span>
                          </td>
                          <td>
                            <div className="cashier-menu-row-actions">
                              <button
                                aria-label={`Editar ${product.name}`}
                                className="cashier-menu-action-button"
                                onClick={() => openEditForm(product)}
                                title="Editar"
                                type="button"
                              >
                                Editar
                              </button>
                              <button
                                aria-label={
                                  product.available === false
                                    ? `Habilitar ${product.name}`
                                    : `Deshabilitar ${product.name}`
                                }
                                className="cashier-menu-action-button"
                                disabled={togglingId === product.id}
                                onClick={() => void handleToggleAvailability(product)}
                                title={product.available === false ? 'Habilitar' : 'Deshabilitar'}
                                type="button"
                              >
                                {togglingId === product.id
                                  ? 'Actualizando…'
                                  : product.available === false
                                    ? 'Habilitar'
                                    : 'Deshabilitar'}
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              {totalPages > 0 && (
                <nav className="cashier-menu-pagination" aria-label="Paginación del menú">
                  <button
                    className="cashier-menu-secondary-button"
                    type="button"
                    disabled={page === 0}
                    onClick={() => setPage((current) => Math.max(0, current - 1))}
                  >
                    Anterior
                  </button>
                  {Array.from({ length: totalPages }, (_, index) => (
                    <button
                      className={`cashier-menu-page-number${page === index ? ' is-active' : ''}`}
                      key={index}
                      type="button"
                      aria-current={page === index ? 'page' : undefined}
                      onClick={() => setPage(index)}
                    >
                      {index + 1}
                    </button>
                  ))}
                  <button
                    className="cashier-menu-secondary-button"
                    type="button"
                    disabled={page >= totalPages - 1}
                    onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))}
                  >
                    Siguiente
                  </button>
                </nav>
              )}
            </section>
          ) : (
            <section className="cashier-menu-panel cashier-menu-category-panel">
              <div className="cashier-menu-panel-heading">
                <div>
                  <h2>Categorías del menú</h2>
                </div>
                <span className="cashier-menu-results-count">{categories.length} categorías</span>
              </div>
              {categories.length ? (
                <div className="cashier-menu-category-grid">
                  {categories.map((category, index) => (
                    <article className="cashier-menu-category-card" key={category.id}>
                      <span className={`cashier-menu-category-icon category-icon-${index % 3}`}>◫</span>
                      <div>
                        <strong>{category.name}</strong>
                        <span>{category.productCount} productos</span>
                      </div>
                    </article>
                  ))}
                </div>
              ) : (
                <div className="cashier-menu-empty-state">No hay categorías registradas.</div>
              )}
            </section>
          )}
        </div>
      </section>

      {isFormOpen && editingProduct && (
        <div
          className="cashier-menu-modal-backdrop"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget && !isSaving) setIsFormOpen(false)
          }}
        >
          <section
            aria-labelledby="cashier-menu-form-title"
            aria-modal="true"
            className="cashier-menu-modal"
            role="dialog"
          >
            <div className="cashier-menu-modal-heading">
              <div>
                <h2 id="cashier-menu-form-title">Editar producto</h2>
              </div>
              <button
                aria-label="Cerrar formulario"
                className="cashier-menu-modal-close"
                disabled={isSaving}
                onClick={() => setIsFormOpen(false)}
                type="button"
              >
                ×
              </button>
            </div>
            {error && <div className="cashier-menu-alert cashier-menu-alert-error" role="alert">{error}</div>}
            <form className="cashier-menu-form" onSubmit={(event) => void handleSubmit(event)}>
              <label>
                Nombre del producto
                <input
                  autoFocus
                  maxLength={120}
                  onChange={(event) => setForm({ ...form, name: event.target.value })}
                  placeholder="Ej. Sándwich de pollo"
                  required
                  value={form.name}
                />
              </label>
              <label>
                Categoría
                <select
                  onChange={(event) => setForm({ ...form, categoryId: event.target.value })}
                  required
                  value={form.categoryId}
                >
                  <option disabled value="">Selecciona una categoría</option>
                  {categories.map((category) => (
                    <option key={category.id} value={category.id}>{category.name}</option>
                  ))}
                </select>
              </label>
              <label>
                Precio (Bs)
                <input
                  inputMode="decimal"
                  min="0.01"
                  onChange={(event) => setForm({ ...form, price: event.target.value })}
                  placeholder="0.00"
                  required
                  step="0.01"
                  type="number"
                  value={form.price}
                />
              </label>
              <label className="cashier-menu-featured-toggle">
                <input
                  checked={form.featured}
                  onChange={(event) => setForm({ ...form, featured: event.target.checked })}
                  type="checkbox"
                />
                <span>
                  <strong>Producto del día</strong>
                </span>
              </label>
              <div className="cashier-menu-form-actions">
                <button
                  className="cashier-menu-secondary-button"
                  disabled={isSaving}
                  onClick={() => setIsFormOpen(false)}
                  type="button"
                >
                  Cancelar
                </button>
                <button className="cashier-menu-primary-button" disabled={isSaving} type="submit">
                  {isSaving ? 'Guardando...' : 'Guardar cambios'}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </main>
  )
}