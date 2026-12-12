import { jsPDF } from 'jspdf'
import type { ReceiptData } from './datosRecibo'

export function descargarReciboPdf(receipt: ReceiptData) {
  const pdf = new jsPDF()
  pdf.setFont('helvetica', 'bold')
  pdf.setFontSize(20)
  pdf.text('CAFETERÍA UNIFRANZ', 20, 24)
  pdf.setFontSize(15)
  pdf.text('Comprobante de compra', 20, 36)
  pdf.setFont('helvetica', 'normal')
  pdf.setFontSize(11)
  pdf.text(`Ticket: ${receipt.ticketCode}`, 20, 50)
  pdf.text(`Fecha: ${receipt.date}`, 20, 58)
  pdf.text(`Hora: ${receipt.time}`, 20, 66)
  pdf.text(`Estado: ${receipt.status}`, 20, 74)
  pdf.line(20, 81, 190, 81)

  let y = 92
  for (const item of receipt.items) {
    if (y > 265) {
      pdf.addPage()
      y = 22
    }
    const nameLines = pdf.splitTextToSize(item.name, 115)
    pdf.setFont('helvetica', 'bold')
    pdf.text(nameLines, 20, y)
    pdf.setFont('helvetica', 'normal')
    pdf.text(`Bs ${item.subtotal.toFixed(2)}`, 190, y, { align: 'right' })
    y += nameLines.length * 6
    pdf.setFontSize(9)
    pdf.text(`${item.quantity} x Bs ${item.unitPrice.toFixed(2)}`, 20, y)
    pdf.setFontSize(11)
    y += 10
  }

  if (y > 265) {
    pdf.addPage()
    y = 22
  }
  pdf.line(20, y, 190, y)
  pdf.setFont('helvetica', 'bold')
  pdf.text('Total', 20, y + 11)
  pdf.text(`Bs ${receipt.total.toFixed(2)}`, 190, y + 11, { align: 'right' })
  pdf.save(`recibo-${receipt.ticketCode}.pdf`)
}
