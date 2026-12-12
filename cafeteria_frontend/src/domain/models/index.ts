import type { PaymentMethod } from './Payment'

export type { Category } from './Category'
export type { PaymentMethod } from './Payment'

export type Customer = {
  id: string
  name: string
  email: string
}

export type CustomerSession = {
  token: string
  customer: Customer
  role: UserRole
}

export type UserRole = 'CLIENTE' | 'CAJERO' | 'ADMIN' | 'PANTALLA'

export type Product = {
  id: string
  name: string
  description: string
  price: number
  category: string
  imageUrl: string
  featured: boolean
  available: boolean
  stock: number
  options: ProductOption[]
}

export type ProductOption = {
  id: number
  group: string
  name: string
  additionalPrice: number
  required: boolean
}

export type OrderRequestItem = {
  productId: string
  quantity: number
  optionIds?: number[]
}

export type CustomerBlock = 'BLOQUE_A' | 'BLOQUE_B'

export type PlaceOrderRequest = {
  items: OrderRequestItem[]
  serviceMode: 'COMER_AQUI' | 'LLEVAR'
  paymentMethod: PaymentMethod
  bloque: CustomerBlock
  totalAmount: number
}

export type CustomerOrder = {
  id: string
  orderNumber?: string
  customerId: string
  items: {
    productId: string
    name: string
    unitPrice: number
    quantity: number
    subtotal: number
    options: string[]
  }[]
  total: number
  createdAt: string
}

export type CustomerOrderTracking = {
  status: OrderStatus
  ticket: string | null
  paymentStatus: string | null
}

export type CustomerOrderHistory = {
  id: string
  ticket: string
  status: OrderStatus
  block: string
  createdAt: string
  total: number
  items: {
    name: string
    quantity: number
    unitPrice: number
    subtotal: number
    options: string[]
  }[]
}

export type MenuCategory = {
  id: number
  name: string
  productCount: number
}

export type MenuProduct = Product & {
  categoryId: number
}

export type MenuProductPage = {
  content: MenuProduct[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export type MenuProductRequest = {
  name: string
  categoryId: number
  description: string
  price: number
  featured: boolean
}

export type InventoryProduct = {
  productId: string
  productName: string
  stock: number
  available: boolean
}

export type OrderStatus =
  | 'PENDIENTE'
  | 'EN_PREPARACION'
  | 'LISTO'
  | 'ENTREGADO'
  | 'CANCELADO'

export type CashierBlock = 'Bloque A' | 'Bloque B'

export type CashierProfile = {
  block: CashierBlock
  canManageLunch: boolean
}

export type CashierOrderItem = {
  name: string
  quantity: number
  subtotal: number
}

export type CashierOrder = {
  id: number
  ticket: string
  status: OrderStatus
  origin: string
  customerName: string
  paymentMethod: string | null
  paymentStatus: string | null
  total: number
  createdAt: string
  isLunch: boolean
  isEditable: boolean
  nextStatus: OrderStatus | null
  isCancellable: boolean
  items: CashierOrderItem[]
}
export type ProductAvailability = {
  id: string
  available: boolean
}