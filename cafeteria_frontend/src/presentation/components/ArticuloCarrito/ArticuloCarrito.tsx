import './cart-item.css'
import type { CartItemProps } from './ArticuloCarrito.logic'
import { getCartItemDetails } from './ArticuloCarrito.logic'

export function CartItem({
  itemKey,
  product,
  quantity,
  optionIds,
  onQuantityChange,
  onRemove,
}: CartItemProps) {
  const details = getCartItemDetails(product, quantity, optionIds)
  const imageUrl = details.imageUrl.trim()

  return (
    <article className="cart-item">
      {imageUrl ? (
        <img src={imageUrl} alt="" />
      ) : (
        <div className="cart-item-image-placeholder" aria-hidden="true" />
      )}
      <div className="cart-item-info">
        <h3>{details.name}</h3>
        <span>{details.unitPrice} c/u</span>
        {details.optionNames.length > 0 && (
          <small>{details.optionNames.join(', ')}</small>
        )}
      </div>
      <div className="cart-quantity" aria-label={`Cantidad de ${details.name}`}>
        <button
          type="button"
          onClick={() => onQuantityChange(itemKey, -1)}
          aria-label={`Quitar una unidad de ${details.name}`}
        >
          −
        </button>
        <span>{quantity}</span>
        <button
          type="button"
          onClick={() => onQuantityChange(itemKey, 1)}
          aria-label={`Agregar una unidad de ${details.name}`}
        >
          +
        </button>
      </div>
      <strong className="cart-subtotal">
        {details.subtotal}
      </strong>
      <button
        className="remove-cart-item"
        type="button"
        onClick={() => onRemove(itemKey)}
        aria-label={`Eliminar ${details.name} del carrito`}
      >
        Quitar
      </button>
    </article>
  )
}
