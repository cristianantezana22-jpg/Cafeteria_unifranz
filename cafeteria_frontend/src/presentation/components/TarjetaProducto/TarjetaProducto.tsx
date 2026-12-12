import { useState } from 'react'
import { Button } from '../Boton/Boton'
import { SoldOutBadge } from '../InsigniaAgotado/InsigniaAgotado'
import { ProductOptionsPicker } from '../SelectorOpcionesProducto/SelectorOpcionesProducto'
import type { ProductCardProps } from './TarjetaProducto.logic'
import { getProductCardDetails } from './TarjetaProducto.logic'
import './product-card.css'

export function ProductCard({
  product,
  index,
  onAddToCart,
}: ProductCardProps) {
  const [selectedOptionIds, setSelectedOptionIds] = useState<number[]>([])
  const details = getProductCardDetails(product, index)
  const requiredGroups = new Set(
    product.options.filter((option) => option.required).map((option) => option.group),
  )
  const selectedGroups = new Set(
    product.options
      .filter((option) => selectedOptionIds.includes(option.id))
      .map((option) => option.group),
  )
  const hasRequiredSelection = [...requiredGroups].every((group) => selectedGroups.has(group))

  return (
    <article className={`product-item${product.available ? '' : ' is-soldout'}`}>
      <div className="product-image-wrap">
        {details.imageUrl.trim() && (
          <img
            src={details.imageUrl}
            alt={details.name}
            loading="lazy"
            onError={(event) => {
              event.currentTarget.style.visibility = 'hidden'
            }}
          />
        )}
        {!product.available && (
          <SoldOutBadge label={product.stock === 0 ? 'Sin stock' : 'No disponible'} />
        )}
        <span className="product-index">{details.indexLabel}</span>
        <span className="product-category">{details.category}</span>
      </div>
      <div className="product-details">
        <div>
          <h3>{details.name}</h3>
          <p>{details.description}</p>
        </div>
        <strong className="product-price">{details.formattedPrice}</strong>
      </div>
      <ProductOptionsPicker
        options={product.options}
        selectedOptionIds={selectedOptionIds}
        onChange={setSelectedOptionIds}
      />
      <Button
        disabled={!product.available || !hasRequiredSelection}
        onClick={() => {
          if (!product.available || !hasRequiredSelection) return
          onAddToCart(product, selectedOptionIds)
          setSelectedOptionIds([])
        }}
        variant="outlined"
      >
        {product.available ? (
          <>
            Agregar al carrito <span aria-hidden="true">+</span>
          </>
        ) : (
          product.stock === 0 ? 'Sin stock' : 'No disponible'
        )}
      </Button>
    </article>
  )
}