import { jsPDF } from "jspdf";
import autoTable from "jspdf-autotable";

export function downloadInvoicePdf(invoice) {
  const doc = new jsPDF();

  doc.setFontSize(22);
  doc.text("INVOICE", 14, 20);

  doc.setFontSize(11);
  doc.text(`Number: ${invoice.number}`, 14, 32);
  doc.text(`Date: ${invoice.date}`, 14, 38);
  doc.text(`Client: ${invoice.client ? invoice.client.name : ""}`, 14, 44);
  if (invoice.client && invoice.client.address) {
    doc.text(`Address: ${invoice.client.address}`, 14, 50);
  }

  autoTable(doc, {
    startY: 60,
    head: [["Product", "Quantity", "Unit price (DT)", "Line total (DT)"]],
    body: invoice.lines.map((l) => [
      l.product ? l.product.name : "",
      l.quantity,
      Number(l.unitPrice).toFixed(2),
      (Number(l.unitPrice) * l.quantity).toFixed(2),
    ]),
  });

  const y = doc.lastAutoTable.finalY + 12;
  doc.setFontSize(14);
  doc.text(`Total: ${Number(invoice.total).toFixed(2)} DT`, 14, y);

  doc.save(`${invoice.number}.pdf`);
}