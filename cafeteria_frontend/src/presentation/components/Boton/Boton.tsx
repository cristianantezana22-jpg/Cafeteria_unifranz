import './button.css'
import type { ButtonProps } from './Boton.logic'
import { getButtonClassName } from './Boton.logic'

export function Button({
  children,
  className,
  type = 'button',
  variant,
  disabled,
  onClick,
}: ButtonProps) {
  return (
    <button
      className={getButtonClassName(variant, className)}
      type={type}
      disabled={disabled}
      onClick={onClick}
    >
      {children}
    </button>
  )
}
