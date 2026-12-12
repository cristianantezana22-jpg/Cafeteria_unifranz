import { createFileRoute } from '@tanstack/react-router'
import { VistaCliente } from '../views/VistaCliente'
import { requireRole } from '../auth/routeAuth'
import { ThemeProvider } from '../theme/ThemeContext'

export const Route = createFileRoute('/cliente')({
  ssr: false,
  beforeLoad: () => requireRole('CLIENTE'),
  component: ThemedCustomerView,
})

function ThemedCustomerView() {
  return (
    <ThemeProvider>
      <VistaCliente />
    </ThemeProvider>
  )
}
