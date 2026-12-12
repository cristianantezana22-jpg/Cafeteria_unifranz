import { useNavigate } from '@tanstack/react-router'
import {
  logoutCustomer,
} from '../../../infrastructure/api/cafeteria'

export type RoleHomeProps = {
  title: string
}

export function useRoleHome() {
  const navigate = useNavigate()

  function handleLogout() {
    logoutCustomer()
    void navigate({ to: '/' })
  }

  return {
    handleLogout,
  }
}
