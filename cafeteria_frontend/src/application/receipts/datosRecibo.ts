export type ReceiptItem = {
  name: string
  quantity: number
  unitPrice: number
  subtotal: number
}

export type ReceiptData = {
  ticketCode: string
  date: string
  time: string
  status: string
  items: ReceiptItem[]
  total: number
}
