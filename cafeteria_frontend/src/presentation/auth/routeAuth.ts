import { redirect } from '@tanstack/react-router'
import type { UserRole } from '../../domain/models'
import { getCurrentSession } from '../../infrastructure/api/cafeteria'

export function getRolePath(role: UserRole) {
  switch (role) {
    case 'CLIENTE':
      return '/cliente' as const
    case 'CAJERO':
      return '/cajero' as const
    case 'ADMIN':
      return '/admin' as const
    case 'PANTALLA':
      return '/pantallas' as const
    default:
      throw new Error('Rol de usuario no compatible.')
  }
}

export function requireRole(role: UserRole) {
  if (typeof window === 'undefined') return

  const session = getCurrentSession()
  if (!session) {
    if (role === 'CLIENTE') return
    throw redirect({ to: '/' })
  }
  if (session.role !== role) throw redirect({ to: getRolePath(session.role) })
}
