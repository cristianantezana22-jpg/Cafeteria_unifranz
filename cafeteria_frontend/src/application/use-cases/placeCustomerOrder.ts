import type { PlaceOrderRequest } from '../../domain/models'
import type { CafeteriaGateway } from '../services/CafeteriaGateway'
import type { SessionRepository } from '../services/SessionRepository'

export function createPlaceCustomerOrder(
  gateway: CafeteriaGateway,
  sessions: SessionRepository,
) {
  return async (request: PlaceOrderRequest) => {
    const session = sessions.get()
    return gateway.placeOrder(session?.token, request)
  }
}
