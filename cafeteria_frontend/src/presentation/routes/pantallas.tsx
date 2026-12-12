import { createFileRoute } from '@tanstack/react-router'
import { requireRole } from '../auth/routeAuth'
import { VistaPantallas } from '../views/VistaPantallas'

export const Route = createFileRoute('/pantallas')({
  ssr: false,
  beforeLoad: () => requireRole('PANTALLA'),
  component: VistaPantallas,
})
