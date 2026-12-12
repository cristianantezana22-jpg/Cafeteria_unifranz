import { useState } from 'react'

type CampoContrasenaProps = {
  id: string
  value: string
  onChange: (value: string) => void
  autoComplete: string
  minLength?: number
  pattern?: string
  required?: boolean
  descriptionId?: string
}

export function CampoContrasena({
  id,
  value,
  onChange,
  autoComplete,
  minLength,
  pattern,
  required = false,
  descriptionId,
}: CampoContrasenaProps) {
  const [visible, setVisible] = useState(false)

  return (
    <div className="password-field">
      <input
        id={id}
        type={visible ? 'text' : 'password'}
        autoComplete={autoComplete}
        minLength={minLength}
        pattern={pattern}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        required={required}
        aria-describedby={descriptionId}
      />
      <button
        className="password-field__toggle"
        type="button"
        onClick={() => setVisible(!visible)}
        aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
        aria-pressed={visible}
      >
        <svg viewBox="0 0 24 24" aria-hidden="true">
          {visible ? (
            <>
              <path d="M3 3l18 18" />
              <path d="M10.6 10.6a2 2 0 002.8 2.8" />
              <path d="M9.9 5.2A10.8 10.8 0 0112 5c5 0 8.5 4.5 9.5 7-.4 1-1.2 2.2-2.2 3.2" />
              <path d="M6.2 6.2C4.2 7.5 2.9 9.5 2.5 12c.5 1.3 1.5 2.7 2.9 3.8A10.5 10.5 0 0012 19c1 0 2-.2 2.9-.5" />
            </>
          ) : (
            <>
              <path d="M2.5 12s3.5-7 9.5-7 9.5 7 9.5 7-3.5 7-9.5 7-9.5-7-9.5-7z" />
              <circle cx="12" cy="12" r="3" />
            </>
          )}
        </svg>
      </button>
    </div>
  )
}
