import type { PaymentMethod } from '../../../domain/models/Payment'
import qrPaymentImage from '../../../../qr-pago.png'
import './payment-modal.css'

type PaymentModalProps = {
  variant: 'customer' | 'screen'
  total?: number
  onClose: () => void
  onConfirm: (method?: PaymentMethod) => void | Promise<void>
  error?: string
}

export function PaymentModal({ variant, total, onClose, onConfirm, error }: PaymentModalProps) {
  return (
    <div
      className="payment-modal-backdrop"
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <section
        className="payment-modal payment-modal-qr"
        role="dialog"
        aria-modal="true"
        aria-labelledby="payment-modal-title"
      >
        {variant === 'customer' && (
          <button
            className="payment-modal-close"
            type="button"
            onClick={onClose}
            aria-label="Cerrar"
          >
            <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
              <path d="m6 6 12 12M18 6 6 18" />
            </svg>
          </button>
        )}
        <div className="payment-modal-heading">
          <span className="payment-modal-mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" focusable="false">
              <path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4z" />
              <path d="M14 14h2v2h-2zM18 14h2v2h-2zM14 18h2v2h-2zM18 18h2v2h-2z" />
            </svg>
          </span>
        </div>
        <h2 id="payment-modal-title">
          {variant === 'customer' ? 'Paga con QR' : 'Pague aquí'}
        </h2>
        <p className="payment-modal-copy">
          {variant === 'customer'
            ? 'Escanea el código desde la aplicación de tu banco.'
            : `Monto a pagar: Bs. ${Number(total ?? 0).toFixed(2)}`}
        </p>
        {error && <p className="payment-modal-error" role="alert">{error}</p>}
        <div className="payment-qr-panel">
          <img src={qrPaymentImage} alt="Código QR para realizar el pago" />
          <p>Escanea el código QR con la aplicación de tu banco.</p>
        </div>
        <div className={variant === 'screen' ? 'payment-modal-actions' : undefined}>
          {variant === 'screen' && (
            <button
              className="payment-cancel-button"
              type="button"
              onClick={onClose}
            >
              Cancelar
            </button>
          )}
          <button
            className="payment-confirm-button"
            type="button"
            onClick={() => void onConfirm('QR')}
          >
            Confirmar pago QR
            {variant === 'customer' && <span aria-hidden="true">→</span>}
          </button>
        </div>
      </section>
    </div>
  )
}
