import type {
  CustomerOrder,
  CustomerOrderHistory,
  CustomerBlock,
  CustomerOrderTracking,
  CustomerSession,
  Category,
  CashierOrder,
  CashierProfile,
  MenuCategory,
  MenuProductPage,
  MenuProduct,
  MenuProductRequest,
  InventoryProduct,
  OrderStatus,
  PlaceOrderRequest,
  Product,
  ProductAvailability,
} from '../../domain/models'

export interface CafeteriaGateway {
  login: (email: string, password: string) => Promise<CustomerSession>
  loginWithGoogle: (credential: string) => Promise<CustomerSession>
  register: (
    name: string,
    email: string,
    password: string,
  ) => Promise<CustomerSession>
  getProducts: (token?: string, bloque?: CustomerBlock) => Promise<Product[]>
  getCategories: (token?: string, bloque?: CustomerBlock) => Promise<Category[]>
  getFeaturedProducts: (token: string | undefined, bloque: CustomerBlock) => Promise<Product[]>
  getCashierOrders: (token: string) => Promise<CashierOrder[]>
  getCashierProfile: (token: string) => Promise<CashierProfile>
  updateOrderStatus: (
    token: string,
    orderId: number,
    status: OrderStatus,
  ) => Promise<CashierOrder>
  getMenuProducts: (
    token: string,
    page: number,
    search: string,
    categoryId: number | null,
  ) => Promise<MenuProductPage>
  adjustInventory: (
    token: string,
    productId: string,
    stock: number,
    reason: string,
  ) => Promise<InventoryProduct>
  getMenuCategories: (token: string) => Promise<MenuCategory[]>
  createMenuProduct: (
    token: string,
    request: MenuProductRequest,
    image: File,
  ) => Promise<MenuProduct>
  updateMenuProduct: (
    token: string,
    productId: string,
    request: MenuProductRequest,
  ) => Promise<MenuProduct>
  deleteMenuProduct: (token: string, productId: string) => Promise<void>
  setProductAvailability: (
    token: string,
    productId: string,
    available: boolean,
  ) => Promise<ProductAvailability>
  placeOrder: (
    token: string | undefined,
    request: PlaceOrderRequest,
  ) => Promise<CustomerOrder>
  getCustomerOrderStatus: (
    token: string,
    orderId: string,
  ) => Promise<CustomerOrderTracking>
  getCustomerOrderHistory: (token: string) => Promise<CustomerOrderHistory[]>
}