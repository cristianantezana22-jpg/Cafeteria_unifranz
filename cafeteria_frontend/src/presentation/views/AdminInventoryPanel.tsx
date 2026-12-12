import { useEffect, useState, type FormEvent } from 'react'
import type { MenuCategory, MenuProduct, MenuProductRequest } from '../../domain/models'
import {
  adjustInventory,
  createMenuProduct,
  getMenuCategories,
  getMenuProducts,
} from '../../infrastructure/api/cafeteria'
import './admin-inventory.css'

const EMPTY_PRODUCT: MenuProductRequest = {
  name: '',
  description: '',
  categoryId: 0,
  price: 0,
  featured: false,
}

export function AdminInventoryPanel() {
  const [products, setProducts] = useState<MenuProduct[]>([])
  const [categories, setCategories] = useState<MenuCategory[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [search, setSearch] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [stocks, setStocks] = useState<Record<string, string>>({})
  const [productForm, setProductForm] = useState<MenuProductRequest>(EMPTY_PRODUCT)
  const [productImage, setProductImage] = useState<File | null>(null)
  const [isCreating, setIsCreating] = useState(false)
  const [savingProductId, setSavingProductId] = useState<string | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  async function loadMenu(currentPage = page, currentSearch = search, currentCategory = categoryId) {
    setError('')
    try {
      const [menuPage, loadedCategories] = await Promise.all([
        getMenuProducts(
          currentPage,
          currentSearch,
          currentCategory ? Number(currentCategory) : null,
        ),
        getMenuCategories(),
      ])
      setProducts(menuPage.content)
      setTotalPages(menuPage.totalPages)
      setTotalElements(menuPage.totalElements)
      setCategories(loadedCategories)
      if (menuPage.totalPages > 0 && currentPage >= menuPage.totalPages) {
        setPage(menuPage.totalPages - 1)
      }
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : 'No se pudo cargar el inventario.')
    } finally {
      setIsLoading(false)
    }
  }

  useEffect(() => {
    void loadMenu(page, search, categoryId)
  }, [page, search, categoryId])

  async function handleCreateProduct(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const textOnly = /^[\p{L}\p{M}\s.,;:!?¡¿'’()-]*$/u
    if (!productForm.name.trim() || !textOnly.test(productForm.name)) {
      setError('El nombre es obligatorio y solo puede contener texto.')
      return
    }
    if (!textOnly.test(productForm.description)) {
      setError('La descripción solo puede contener texto.')
      return
    }
    if (!productImage) {
      setError('Selecciona una imagen JPG, PNG o WEBP.')
      return
    }
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(productImage.type)) {
      setError('La imagen debe ser JPG, PNG o WEBP.')
      return
    }
    if (productImage.size > 5 * 1024 * 1024) {
      setError('La imagen no puede superar los 5 MB.')
      return
    }
    setIsCreating(true)
    setError('')
    setNotice('')
    try {
      await createMenuProduct(productForm, productImage)
      setProductForm(EMPTY_PRODUCT)
      setProductImage(null)
      setNotice('Producto creado con stock inicial.')
      setPage(0)
      await loadMenu(0, search, categoryId)
    } catch (createError) {
      setError(createError instanceof Error ? createError.message : 'No se pudo crear el producto.')
    } finally {
      setIsCreating(false)
    }
  }

  async function handleAdjustStock(product: MenuProduct) {
    const stock = Number(stocks[product.id] ?? product.stock)
    if (!Number.isInteger(stock) || stock < 0) {
      setError('El stock debe ser un número entero igual o mayor que cero.')
      return
    }
    setSavingProductId(product.id)
    setError('')
    setNotice('')
    try {
      const updated = await adjustInventory(product.id, stock, 'Ajuste desde el panel Admin')
      setProducts((current) => current.map((item) =>
        item.id === updated.productId
          ? { ...item, stock: updated.stock, available: updated.available }
          : item,
      ))
      setNotice(`Stock de ${updated.productName} actualizado.`)
    } catch (adjustError) {
      setError(adjustError instanceof Error ? adjustError.message : 'No se pudo ajustar el stock.')
    } finally {
      setSavingProductId(null)
    }
  }

  return (
    <div className="fade admin-inventory-panel">
      <section className="card">
        <div className="card-head">
          <h3 className="card-title nomargin">Menú e inventario</h3>
          <span className="count">{totalElements} productos</span>
        </div>
        {error && <div className="banner" role="alert">{error}</div>}
        {notice && <div className="banner admin-inventory-notice" role="status">{notice}</div>}
        <div className="admin-inventory-filters">
          <label className="search">
            <span aria-hidden="true">⌕</span>
            <input
              aria-label="Buscar producto"
              placeholder="Buscar producto..."
              value={search}
              onChange={(event) => {
                setSearch(event.target.value)
                setPage(0)
              }}
            />
          </label>
          <label className="field">
            <span>Categoría</span>
            <select
              className="input"
              value={categoryId}
              onChange={(event) => {
                setCategoryId(event.target.value)
                setPage(0)
              }}
            >
              <option value="">Todas las categorías</option>
              {categories.map((category) => (
                <option key={category.id} value={category.id}>{category.name}</option>
              ))}
            </select>
          </label>
        </div>
        <div className="table-wrap">
          <table className="table admin-inventory-table">
            <thead>
              <tr>
                <th>Imagen</th>
                <th>Producto</th>
                <th>Categoría</th>
                <th>Precio</th>
                <th>Stock</th>
                <th>Estado</th>
                <th>Ajustar inventario</th>
              </tr>
            </thead>
            <tbody>
              {products.map((product) => (
                <tr key={product.id}>
                  <td>
                    {product.imageUrl && (
                      <img
                        alt=""
                        src={product.imageUrl}
                        style={{ width: 52, height: 52, objectFit: 'cover', borderRadius: 8 }}
                      />
                    )}
                  </td>
                  <td><span className="cell-main">{product.name}</span></td>
                  <td>{product.category}</td>
                  <td>Bs {product.price.toFixed(2)}</td>
                  <td>{product.stock}</td>
                  <td>
                    <span className={`chip ${product.stock === 0 ? 'red' : product.available ? 'green' : 'amber'}`}>
                      {product.stock === 0 ? 'Sin stock' : product.available ? 'Disponible' : 'Inactivo'}
                    </span>
                  </td>
                  <td>
                    <div className="admin-inventory-stock-control">
                      <input
                        aria-label={`Nuevo stock de ${product.name}`}
                        className="input"
                        min="0"
                        onChange={(event) => setStocks((current) => ({
                          ...current,
                          [product.id]: event.target.value,
                        }))}
                        type="number"
                        value={stocks[product.id] ?? String(product.stock)}
                      />
                      <button
                        className="btn primary sm"
                        disabled={savingProductId === product.id}
                        onClick={() => void handleAdjustStock(product)}
                        type="button"
                      >
                        {savingProductId === product.id ? 'Guardando…' : 'Guardar'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {isLoading && <div className="empty">Cargando menú e inventario...</div>}
          {!isLoading && products.length === 0 && (
            <div className="empty">No hay productos para mostrar.</div>
          )}
        </div>
        {totalPages > 0 && (
          <nav className="admin-inventory-pagination" aria-label="Paginación del menú">
            <button
              className="btn ghost sm"
              disabled={page === 0}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
              type="button"
            >
              Anterior
            </button>
            {Array.from({ length: totalPages }, (_, index) => (
              <button
                aria-current={page === index ? 'page' : undefined}
                className={`btn sm ${page === index ? 'primary' : 'ghost'}`}
                key={index}
                onClick={() => setPage(index)}
                type="button"
              >
                {index + 1}
              </button>
            ))}
            <button
              className="btn ghost sm"
              disabled={page >= totalPages - 1}
              onClick={() => setPage((current) => Math.min(totalPages - 1, current + 1))}
              type="button"
            >
              Siguiente
            </button>
          </nav>
        )}
      </section>

      <section className="card admin-inventory-create">
        <h3 className="card-title">Agregar producto</h3>
        <form className="form" onSubmit={(event) => void handleCreateProduct(event)}>
          <label className="field">
            <span>Nombre</span>
            <input
              className="input"
              maxLength={120}
              required
              value={productForm.name}
              pattern="[\p{L}\p{M}\s.,;:!?¡¿'’()-]+"
              onChange={(event) => setProductForm((current) => ({ ...current, name: event.target.value }))}
            />
          </label>
          <label className="field">
            <span>Descripción</span>
            <input
              className="input"
              maxLength={500}
              value={productForm.description}
              pattern="[\p{L}\p{M}\s.,;:!?¡¿'’()-]*"
              onChange={(event) => setProductForm((current) => ({ ...current, description: event.target.value }))}
            />
          </label>
          <label className="field">
            <span>Imagen del producto (JPG, PNG o WEBP; máximo 5 MB)</span>
            <input
              accept="image/jpeg,image/png,image/webp"
              className="input"
              onChange={(event) => setProductImage(event.target.files?.[0] ?? null)}
              required
              type="file"
            />
          </label>
          <label className="field">
            <span>Categoría</span>
            <select
              className="input"
              required
              value={productForm.categoryId || ''}
              onChange={(event) => setProductForm((current) => ({
                ...current,
                categoryId: Number(event.target.value),
              }))}
            >
              <option value="" disabled>Selecciona una categoría</option>
              {categories.map((category) => (
                <option key={category.id} value={category.id}>{category.name}</option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Precio (Bs)</span>
            <input
              className="input"
              min="0.01"
              required
              step="0.01"
              type="number"
              value={productForm.price || ''}
              onChange={(event) => setProductForm((current) => ({
                ...current,
                price: Number(event.target.value),
              }))}
            />
          </label>
          <button className="btn primary block" disabled={isCreating} type="submit">
            {isCreating ? 'Creando…' : 'Crear producto'}
          </button>
        </form>
      </section>
    </div>
  )
}
