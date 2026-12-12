import axios, { isAxiosError } from 'axios'
import type { CafeteriaGateway } from '../../application/services/CafeteriaGateway'
import type {
  CashierOrder,
  CashierProfile,
  Category,
  CustomerOrder,
  CustomerOrderHistory,
  CustomerBlock,
  CustomerOrderTracking,
  CustomerSession,
  MenuCategory,
  MenuProductPage,
  MenuProduct,
  MenuProductRequest,
  OrderStatus,
  PlaceOrderRequest,
  Product,
  ProductOption,
  InventoryProduct,
  ProductAvailability,
  UserRole,
} from '../../domain/models'
import { LocalSessionRepository } from '../repositories/LocalSessionRepository'

function resolveApiBaseUrl() {
  const configured = import.meta.env.VITE_API_URL
  if (typeof configured === 'string' && configured.trim() !== '') {
    return configured.replace(/\/+$/, '')
  }
  const hostname =
    typeof window !== 'undefined' && window.location.hostname
      ? window.location.hostname
      : '127.0.0.1'
  const protocol =
    typeof window !== 'undefined' && window.location.protocol
      ? window.location.protocol
      : 'http:'
  return `${protocol}//${hostname}:8080`
}

const API_BASE_URL = resolveApiBaseUrl()
const PRODUCTS_ENDPOINT = '/api/products'
const CATEGORIES_ENDPOINT = '/api/categories'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
  timeout: 12_000,
})

const sessions = new LocalSessionRepository()

function isJwtToken(token: string) {
  return token.split('.').length === 3
}

api.interceptors.request.use((config) => {
  config.baseURL = resolveApiBaseUrl()
  const token = sessions.get()?.token
  if (token && isJwtToken(token)) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (isAxiosError(error) && error.response?.status === 401) {
      sessions.clear()
    }
    return Promise.reject(error)
  },
)

export class HttpApiError extends Error {
  constructor(
    message: string,
    readonly status?: number,
  ) {
    super(message)
    this.name = 'HttpApiError'
  }
}

function bearer(token: string) {
  return { Authorization: `Bearer ${token}` }
}

function toReadableError(error: unknown, fallback: string): Error {
  if (isAxiosError<{ detail?: string; message?: string }>(error)) {
    if (!error.response) {
      return new HttpApiError(
        'No se pudo conectar con el servidor. Verifica que el backend esté activo.',
      )
    }
    return new HttpApiError(
      error.response.data?.message ?? error.response.data?.detail ?? fallback,
      error.response.status,
    )
  }
  if (error instanceof Error && error.message.trim() !== '') {
    return new HttpApiError(error.message)
  }
  return new Error(fallback)
}

export class HttpCafeteriaGateway implements CafeteriaGateway {
  async login(email: string, password: string): Promise<CustomerSession> {
    try {
      const response = await api.post<AuthResponse>('/api/auth/login', {
        email,
        password,
      })
      return mapSession(response.data)
    } catch (error) {
      throw toReadableError(
        error,
        'No pudimos validar tus datos. Revisa el correo y la contraseña.',
      )
    }
  }

  async loginWithGoogle(credential: string): Promise<CustomerSession> {
    try {
      const response = await api.post<AuthResponse>('/api/auth/google', {
        credential,
      })
      return mapSession(response.data)
    } catch (error) {
      throw toReadableError(
        error,
        'No se pudo iniciar sesión con Google. Comprueba que el Client ID del frontend y del backend coincidan y que el origen esté autorizado.',
      )
    }
  }

  async register(
    name: string,
    email: string,
    password: string,
  ): Promise<CustomerSession> {
    try {
      const response = await api.post<AuthResponse>('/api/auth/register', {
        nombreCompleto: name,
        email,
        password,
      })
      return mapSession(response.data)
    } catch (error) {
      throw toReadableError(error, 'No se pudo crear la cuenta. Inténtalo de nuevo.')
    }
  }

  async getProducts(token?: string, bloque: CustomerBlock = 'BLOQUE_A'): Promise<Product[]> {
    try {
      const response = await api.get<ProductResponse[]>(
        PRODUCTS_ENDPOINT,
        { params: { bloque }, ...(token ? { headers: bearer(token) } : {}) },
      )
      return response.data.map(mapProduct)
    } catch (error) {
      throw toReadableError(error, 'No se pudo cargar el menú.')
    }
  }

  async getCategories(token?: string, bloque: CustomerBlock = 'BLOQUE_A'): Promise<Category[]> {
    try {
      const response = await api.get<CategoryResponse[]>(
        CATEGORIES_ENDPOINT,
        { params: { bloque }, ...(token ? { headers: bearer(token) } : {}) },
      )
      return response.data.map((category) => ({
        id: String(category.id),
        nombre: category.name,
      }))
    } catch (error) {
      throw toReadableError(error, 'No se pudieron cargar las categorías.')
    }
  }

  async getFeaturedProducts(token: string | undefined, bloque: CustomerBlock): Promise<Product[]> {
    return this.getProducts(token, bloque)
  }

  async getCashierOrders(token: string): Promise<CashierOrder[]> {
    try {
      const response = await api.get<CashierOrderResponse[]>(
        '/api/cajero/pedidos',
        { headers: bearer(token) },
      )
      return response.data.map(mapCashierOrder)
    } catch (error) {
      throw toReadableError(error, 'No se pudieron cargar los pedidos de caja.')
    }
  }

  async getCashierProfile(token: string): Promise<CashierProfile> {
    try {
      const response = await api.get<CashierProfileResponse>(
        '/api/cajero/perfil',
        { headers: bearer(token) },
      )
      return {
        block: response.data.bloque,
        canManageLunch: response.data.gestionaAlmuerzos,
      }
    } catch (error) {
      throw toReadableError(error, 'No se pudo cargar el perfil de caja.')
    }
  }

  async updateOrderStatus(
    token: string,
    orderId: number,
    status: OrderStatus,
  ): Promise<CashierOrder> {
    try {
      const response = await api.patch<CashierOrderResponse>(
        `/api/cajero/pedidos/${orderId}/estado`,
        { estado: status },
        { headers: bearer(token) },
      )
      return mapCashierOrder(response.data)
    } catch (error) {
      throw toReadableError(error, 'No se pudo actualizar el estado del pedido.')
    }
  }

  async getMenuProducts(
    token: string,
    page: number,
    search: string,
    categoryId: number | null,
  ): Promise<MenuProductPage> {
    try {
      const response = await api.get<MenuProductPageResponse>(
        '/api/cajero/menu/products',
        {
          headers: bearer(token),
          params: { page, search, categoryId: categoryId ?? 0 },
        },
      )
      return {
        ...response.data,
        content: response.data.content.map(mapMenuProduct),
      }
    } catch (error) {
      throw toReadableError(error, 'No se pudieron cargar los productos del menú.')
    }
  }

  async getMenuCategories(token: string): Promise<MenuCategory[]> {
    try {
      const response = await api.get<MenuCategoryResponse[]>(
        '/api/cajero/menu/categories',
        { headers: bearer(token) },
      )
      return response.data.map((category) => ({
        id: category.id,
        name: category.name,
        productCount: category.productCount,
      }))
    } catch (error) {
      throw toReadableError(error, 'No se pudieron cargar las categorías del menú.')
    }
  }

  async adjustInventory(
    token: string,
    productId: string,
    stock: number,
    reason: string,
  ): Promise<InventoryProduct> {
    try {
      const response = await api.patch<{
        productId: number
        productName: string
        stock: number
        available: boolean
      }>(
        `/api/admin/inventory/products/${productId}`,
        { stock, reason },
        { headers: bearer(token) },
      )
      return {
        productId: String(response.data.productId),
        productName: response.data.productName,
        stock: response.data.stock,
        available: response.data.available,
      }
    } catch (error) {
      throw toReadableError(error, 'No se pudo actualizar el inventario.')
    }
  }

  async createMenuProduct(
    token: string,
    request: MenuProductRequest,
    image: File,
  ): Promise<MenuProduct> {
    try {
      const formData = new FormData()
      formData.append('product', new Blob([JSON.stringify(toMenuProductRequest(request))], {
        type: 'application/json',
      }))
      formData.append('image', image)
      const response = await api.post<MenuProductResponse>(
        '/api/cajero/menu/products',
        formData,
        { headers: { ...bearer(token), 'Content-Type': 'multipart/form-data' } },
      )
      return mapMenuProduct(response.data)
    } catch (error) {
      throw toReadableError(error, 'No se pudo crear el producto.')
    }
  }

  async updateMenuProduct(
    token: string,
    productId: string,
    request: MenuProductRequest,
  ): Promise<MenuProduct> {
    try {
      const response = await api.put<MenuProductResponse>(
        `/api/cajero/menu/products/${productId}`,
        toMenuProductRequest(request),
        { headers: bearer(token) },
      )
      return mapMenuProduct(response.data)
    } catch (error) {
      throw toReadableError(error, 'No se pudo actualizar el producto.')
    }
  }

  async deleteMenuProduct(token: string, productId: string): Promise<void> {
    try {
      await api.delete(`/api/cajero/menu/products/${productId}`, {
        headers: bearer(token),
      })
    } catch (error) {
      throw toReadableError(error, 'No se pudo eliminar el producto.')
    }
  }

  async placeOrder(
    token: string | undefined,
    request: PlaceOrderRequest,
  ): Promise<CustomerOrder> {
    try {
      const response = await api.post<OrderResponse>(
        '/api/orders',
        request,
        token && isJwtToken(token) ? { headers: bearer(token) } : undefined,
      )
      return mapOrder(response.data)
    } catch (error) {
      throw toReadableError(error, 'No se pudo registrar el pedido.')
    }
  }

  async setProductAvailability(
    token: string,
    productId: string,
    available: boolean,
  ): Promise<ProductAvailability> {
    try {
      const response = await api.patch<{ id: number; available: boolean }>(
        `/api/cajero/menu/products/${productId}/availability`,
        { available },
        { headers: bearer(token) },
      )
      return { id: String(response.data.id), available: response.data.available }
    } catch (error) {
      throw toReadableError(error, 'No se pudo cambiar la disponibilidad del producto.')
    }
  }

  async getCustomerOrderStatus(
    token: string,
    orderId: string,
  ): Promise<CustomerOrderTracking> {
    try {
      const response = await api.get<{
        estado: OrderStatus
        ticket: string | null
        estadoPago: string | null
      }>(
        `/api/orders/${orderId}/estado`,
        { headers: bearer(token) },
      )
      return {
        status: response.data.estado,
        ticket: response.data.ticket,
        paymentStatus: response.data.estadoPago,
      }
    } catch (error) {
      throw toReadableError(error, 'No se pudo consultar el estado del pedido.')
    }
  }

  async getCustomerOrderHistory(token: string): Promise<CustomerOrderHistory[]> {
    try {
      const response = await api.get<PedidoClienteResponse[]>(
        '/api/orders/cliente/historial',
        { headers: bearer(token) },
      )
      return response.data.map(mapCustomerOrder)
    } catch (error) {
      throw toReadableError(error, 'No se pudo cargar el historial de pedidos.')
    }
  }

}

type CategoryResponse = {
  id: number
  name: string
}

type AuthResponse = {
  token: string
  user: {
    id: string
    name: string
    email: string
  }
  role: UserRole
}

type CashierProfileResponse = {
  bloque: CashierProfile['block']
  gestionaAlmuerzos: boolean
}

type CashierOrderResponse = {
  id: number
  ticket: string | null
  estado: OrderStatus
  origen: string
  cliente: string
  metodoPago: string | null
  estadoPago: string | null
  total: number
  creadoEn: string
  almuerzo: boolean
  editable: boolean
  siguienteEstado: OrderStatus | null
  cancelable: boolean
  items: {
    nombre: string
    cantidad: number
    subtotal: number
  }[]
}

type MenuCategoryResponse = {
  id: number
  name: string
  productCount: number
}

type MenuProductResponse = {
  id: number
  name: string
  description: string
  price: number
  category: string
  categoryId: number
  imageUrl: string
  featured: boolean
  available?: boolean
  stock: number
  options: ProductOptionResponse[]
}

type MenuProductPageResponse = {
  content: MenuProductResponse[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

type ProductOptionResponse = {
  id: number
  group: string
  name: string
  additionalPrice: number
  required: boolean
}

type ProductResponse = {
  id: number
  name: string
  description: string
  price: number
  imageUrl: string
  category: CategoryResponse
  available?: boolean
  stock: number
  options: ProductOptionResponse[]
}

type OrderResponse = {
  id: number
  orderNumber: string | null
  customerId: number | null
  items: {
    productId: number
    name: string
    unitPrice: number
    quantity: number
    subtotal: number
    options: string[]
  }[]
  totalAmount: number
  createdAt: string
}

type PedidoClienteResponse = {
  id: number
  ticket: string
  estado: OrderStatus
  bloque: string
  creadoEn: string
  total: number
  productos: {
    nombre: string
    cantidad: number
    precioUnitario: number
    subtotal: number
    opciones: string[]
  }[]
}

function mapCustomerOrder(pedido: PedidoClienteResponse): CustomerOrderHistory {
  return {
    id: String(pedido.id),
    ticket: pedido.ticket,
    status: pedido.estado,
    block: pedido.bloque,
    createdAt: pedido.creadoEn,
    total: Number(pedido.total),
    items: pedido.productos.map((producto) => ({
      name: producto.nombre,
      quantity: producto.cantidad,
      unitPrice: Number(producto.precioUnitario),
      subtotal: Number(producto.subtotal),
      options: producto.opciones,
    })),
  }
}

function mapSession(response: AuthResponse): CustomerSession {
  return {
    token: response.token,
    customer: response.user,
    role: response.role,
  }
}

function mapCashierOrder(order: CashierOrderResponse): CashierOrder {
  return {
    id: order.id,
    ticket: order.ticket ?? 'Por asignar',
    status: order.estado,
    origin: order.origen,
    customerName: order.cliente,
    paymentMethod: order.metodoPago,
    paymentStatus: order.estadoPago,
    total: Number(order.total),
    createdAt: order.creadoEn,
    isLunch: order.almuerzo,
    isEditable: order.editable,
    nextStatus: order.siguienteEstado,
    isCancellable: order.cancelable,
    items: order.items.map((item) => ({
      name: item.nombre,
      quantity: item.cantidad,
      subtotal: Number(item.subtotal),
    })),
  }
}

function mapMenuProduct(product: MenuProductResponse): MenuProduct {
  return {
    id: String(product.id),
    name: product.name,
    description: product.description,
    price: Number(product.price),
    category: product.category,
    categoryId: product.categoryId,
    imageUrl: resolveImageUrl(product.imageUrl),
    featured: product.featured,
    available: product.available === true,
    stock: product.stock,
    options: product.options.map(mapProductOption),
  }
}

function toMenuProductRequest(request: MenuProductRequest) {
  return {
    name: request.name,
    categoryId: request.categoryId,
    description: request.description,
    price: request.price,
    featured: request.featured,
  }
}

function mapProduct(product: ProductResponse): Product {
  return {
    id: String(product.id),
    name: product.name,
    description: product.description,
    price: Number(product.price),
    category: product.category.name,
    imageUrl: resolveImageUrl(product.imageUrl),
    featured: true,
    available: product.available === true,
    stock: product.stock,
    options: product.options.map(mapProductOption),
  }
}

function resolveImageUrl(imageUrl: string) {
  if (!imageUrl.startsWith('/')) return imageUrl
  return `${API_BASE_URL}${imageUrl}`
}

function mapProductOption(option: ProductOptionResponse): ProductOption {
  return {
    id: option.id,
    group: option.group,
    name: option.name,
    additionalPrice: Number(option.additionalPrice),
    required: option.required,
  }
}

function mapOrder(order: OrderResponse): CustomerOrder {
  return {
    id: String(order.id),
    orderNumber: order.orderNumber ?? undefined,
    customerId: order.customerId === null ? '' : String(order.customerId),
    items: order.items.map((item) => ({
      productId: String(item.productId),
      name: item.name,
      unitPrice: Number(item.unitPrice),
      quantity: item.quantity,
      subtotal: Number(item.subtotal),
      options: item.options,
    })),
    total: Number(order.totalAmount),
    createdAt: order.createdAt,
  }
}