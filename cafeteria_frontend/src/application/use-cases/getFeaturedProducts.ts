import type { CafeteriaGateway } from '../services/CafeteriaGateway'
import type { SessionRepository } from '../services/SessionRepository'
import type { CustomerBlock } from '../../domain/models'

export function createGetFeaturedProducts(
  gateway: CafeteriaGateway,
  sessions: SessionRepository,
) {
  return async (bloque: CustomerBlock) => {
    const session = sessions.get()
    return gateway.getFeaturedProducts(session?.token, bloque)
  }
}