import { createGetFeaturedProducts } from '../../application/use-cases/getFeaturedProducts'
import { createGetCashierOrders } from '../../application/use-cases/getCashierOrders'
import { createGetCashierProfile } from '../../application/use-cases/getCashierProfile'
import {
  createLoginCustomer,
  createLoginWithGoogle,
} from '../../application/use-cases/loginCustomer'
import { createPlaceCustomerOrder } from '../../application/use-cases/placeCustomerOrder'
import { createRegisterCustomer } from '../../application/use-cases/registerCustomer'
import { createUpdateCashierOrderStatus } from '../../application/use-cases/updateCashierOrderStatus'
import { HttpCafeteriaGateway } from './HttpCafeteriaGateway'
import { LocalSessionRepository } from '../repositories/LocalSessionRepository'
import type { CustomerBlock, CustomerSession, MenuProductRequest } from '../../domain/models'
import { createGetCustomerOrderStatus } from '../../application/use-cases/getCustomerOrderStatus'
import { createSetProductAvailability } from '../../application/use-cases/setProductAvailability'
import { createSubscribeToRealtime } from '../../application/use-cases/subscribeToRealtime'
import { SseRealtimeGateway } from './SseRealtimeGateway'

const gateway = new HttpCafeteriaGateway()
const sessions = new LocalSessionRepository()

export const loginCustomer = createLoginCustomer(gateway, sessions)
export const loginWithGoogle = createLoginWithGoogle(gateway, sessions)
export const registerCustomer = createRegisterCustomer(gateway, sessions)
export const getFeaturedProducts = createGetFeaturedProducts(gateway, sessions)
export const getCashierOrders = createGetCashierOrders(gateway, sessions)
export const getCashierProfile = createGetCashierProfile(gateway, sessions)
export const updateCashierOrderStatus = createUpdateCashierOrderStatus(
  gateway,
  sessions,
)
export const setProductAvailability = createSetProductAvailability(gateway, sessions)
export const getCustomerOrderStatus = createGetCustomerOrderStatus(gateway, sessions)
export const getCustomerOrderHistory = () =>
  gateway.getCustomerOrderHistory(requireSessionToken())
export const subscribeToRealtime = createSubscribeToRealtime(new SseRealtimeGateway())
function requireSessionToken() {
  const session = sessions.get()
  if (!session) throw new Error('Tu sesión expiró. Inicia sesión nuevamente.')
  return session.token
}

export const getMenuProducts = (
  page = 0,
  search = '',
  categoryId: number | null = null,
) => gateway.getMenuProducts(requireSessionToken(), page, search, categoryId)
export const getMenuCategories = () =>
  gateway.getMenuCategories(requireSessionToken())
export const adjustInventory = (
  productId: string,
  stock: number,
  reason: string,
) => gateway.adjustInventory(requireSessionToken(), productId, stock, reason)
export const createMenuProduct = (request: MenuProductRequest, image: File) =>
  gateway.createMenuProduct(requireSessionToken(), request, image)
export const updateMenuProduct = (
  productId: string,
  request: MenuProductRequest,
) => gateway.updateMenuProduct(requireSessionToken(), productId, request)
export const deleteMenuProduct = (productId: string) =>
  gateway.deleteMenuProduct(requireSessionToken(), productId)
export const placeCustomerOrder = createPlaceCustomerOrder(gateway, sessions)
export const getCurrentSession = () => sessions.get()
export const saveCustomerSession = (session: CustomerSession) =>
  sessions.save(session)
export const getProducts = async (bloque: CustomerBlock) => {
  return gateway.getProducts(undefined, bloque)
}
export const getCategories = async (bloque: CustomerBlock) => {
  return gateway.getCategories(undefined, bloque)
}
export const logoutCustomer = () => sessions.clear()
export const logoutCashier = logoutCustomer
