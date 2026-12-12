import type { Product } from '../../../domain/models'

export type CartItemProps = {
  itemKey: string
  product: Product
  quantity: number
  optionIds: number[]
  onQuantityChange: (itemKey: string, change: number) => void
  onRemove: (itemKey: string) => void
}

export function getCartItemDetails(product: Product, quantity: number, optionIds: number[]) {
  const selectedOptions = product.options.filter((option) => optionIds.includes(option.id))
  const price = Number(product.price) +
    selectedOptions.reduce((sum, option) => sum + option.additionalPrice, 0)

  return {
    imageUrl: product.imageUrl,
    name: product.name,
    optionNames: selectedOptions.map((option) => option.name),
    unitPrice: `Bs ${price.toFixed(2)}`,
    subtotal: `Bs ${(price * quantity).toFixed(2)}`,
  }
}
