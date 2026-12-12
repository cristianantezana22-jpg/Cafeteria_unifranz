import { Button } from '../Boton/Boton'
import type { RoleHomeProps } from './InicioPerfil.logic'
import { useRoleHome } from './InicioPerfil.logic'
import './role-home.css'

export function RoleHome({ title }: RoleHomeProps) {
  const { handleLogout } = useRoleHome()

  return (
    <main className="role-home">
      <section className="welcome-band">
        <div>
          <h1>{title}</h1>
        </div>
        <div className="role-home-logout">
          <Button variant="outlined" onClick={handleLogout}>
            Cerrar sesión
            <span aria-hidden="true">↗</span>
          </Button>
        </div>
      </section>
    </main>
  )
}
