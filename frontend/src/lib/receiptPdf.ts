// The receipt as a PDF, made in the browser from the same order the page shows.
// Loaded only when someone asks for it.
import { jsPDF } from 'jspdf';
import { RECEIPT_FONTS } from '../assets/receiptFonts';
import { PRESENT_NAMES, THANKS, sums } from '../components/Paper';
import type { Order } from '../types/api';
import { money, orderDate } from './format';

const picture = (src: string, w: number, h: number, type = 'image/png') =>
  new Promise<string>((done, fail) => {
    const image = new Image();
    image.onload = () => {
      const canvas = document.createElement('canvas');
      canvas.width = w;
      canvas.height = h;
      canvas.getContext('2d')?.drawImage(image, 0, 0, w, h);
      done(canvas.toDataURL(type, 0.86));
    };
    image.onerror = () => fail(new Error('A picture for the receipt did not load'));
    image.src = src;
  });

const W = 396;
const M = 38;
const R = W - M;
const INK = '#231b16';
const MUTE = '#5e5147';

export async function receiptPdf(order: Order): Promise<Blob> {
  const customer = order.customerName;
  const svg = document.querySelector('.rcpt .sprig')?.cloneNode(true) as SVGElement | undefined;
  svg?.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
  const sprig =
    svg &&
    (await picture(
      `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg.outerHTML)}`,
      1000,
      240,
    ));
  const top = await picture('/images/scenes/receipt.webp', 940, 1410, 'image/jpeg');
  const tile = await picture('/images/scenes/paper.webp', 450, 450, 'image/jpeg');

  const open = (height: number) => {
    const doc = new jsPDF({
      unit: 'pt',
      format: [W, height],
      orientation: 'portrait',
      compress: true,
    });
    for (const [name, data] of Object.entries(RECEIPT_FONTS)) {
      doc.addFileToVFS(`${name}.ttf`, data);
      doc.addFont(`${name}.ttf`, name, 'normal');
    }
    return doc;
  };
  /** Draws everything and returns the height it needed. */
  const draw = (doc: jsPDF, height: number) => {
    let y = 0;
    const text = (
      value: string | number,
      x: number,
      font: string,
      size: number,
      color = INK,
      align: 'left' | 'center' | 'right' = 'left',
    ) => {
      doc.setFont(font, 'normal').setFontSize(size).setTextColor(color);
      doc.text(String(value), x, y, { align });
    };
    const wrap = (value: string, width: number, font: string, size: number) => {
      doc.setFont(font, 'normal').setFontSize(size);
      return doc.splitTextToSize(value, width) as string[];
    };
    const rule = (offset: number, color = '#b9ab95') => {
      doc
        .setDrawColor(color)
        .setLineWidth(0.5)
        .line(M, y + offset, R, y + offset);
    };
    const pair = (name: string, value: string | number, font = 'sans') => {
      text(name, M, 'sans', 10, MUTE);
      text(value, R, font, 10, INK, 'right');
      y += 17.5;
    };
    if (height) {
      doc.setFillColor('#f9f3e8').rect(0, 0, W, height, 'F');
      const size = (W * 450) / 940;
      for (let a = 594; a < height; a += size)
        for (let b = 0; b < W; b += size) doc.addImage(tile, 'JPEG', b, a, size, size, 'tile');
      doc.addImage(top, 'JPEG', 0, 0, W, 594, 'top');
    }
    if (sprig) doc.addImage(sprig, 'PNG', W / 2 - 78, 28, 156, 37.4, 'sprig');
    y = 100;
    doc.setFont('serif', 'normal').setFontSize(35).setTextColor(INK);
    const letters = [...'HAERIN'];
    const gap = 7.5;
    let x = W / 2 - (letters.reduce((n, c) => n + doc.getTextWidth(c), 0) + gap * 5) / 2;
    for (const c of letters) {
      doc.text(c, x, y);
      x += doc.getTextWidth(c) + gap;
    }
    y += 42;
    pair('Order number', order.orderId, 'bold');
    pair('Date', orderDate(order));
    if (customer) pair('Customer', customer);
    y += 2;
    rule(-8);
    y += 10;
    text('Item', M, 'sans', 8.5, MUTE);
    text('Qty', 246, 'sans', 8.5, MUTE, 'right');
    text('Price', 302, 'sans', 8.5, MUTE, 'right');
    text('Amount', R, 'sans', 8.5, MUTE, 'right');
    y += 18;
    for (const line of order.items) {
      text(line.quantity, 246, 'sans', 10, INK, 'right');
      text(money(line.salesPrice), 302, 'sans', 10, INK, 'right');
      text(money(line.lineTotal), R, 'sans', 10, INK, 'right');
      for (const part of wrap(line.productName, 176, 'serif', 14)) {
        text(part, M, 'serif', 14);
        y += 14;
      }
      if (line.discount > 0) {
        text(`Less ${money(line.discount)}`, M, 'sans', 8.5, MUTE);
        y += 11;
      }
      y += 9;
    }
    rule(-8);
    y += 10;
    for (const [name, value] of sums(order)) pair(name, value);
    y += 6;
    rule(-14, INK);
    y += 8;
    text('Total', M, 'serif', 20);
    text(money(order.total), R, 'serif', 24, INK, 'right');
    y += 34;
    text('Delivery', M, 'serif', 15);
    y += 16;
    for (const part of [customer, order.address, `${order.city}, ${order.state} ${order.zip}`])
      if (part)
        for (const row of wrap(part, W - M * 2, 'sans', 10)) {
          text(row, M, 'sans', 10, MUTE);
          y += 14;
        }
    if (!order.productNamesRecorded) {
      y += 8;
      for (const row of wrap(PRESENT_NAMES, W - M * 2, 'sans', 8.5)) {
        text(row, M, 'sans', 8.5, MUTE);
        y += 12;
      }
    }
    y += 26;
    text(THANKS[0], W / 2, 'serif', 15.5, INK, 'center');
    y += 18;
    text(THANKS[1], W / 2, 'serif', 15.5, INK, 'center');
    y += 14;
    if (sprig) doc.addImage(sprig, 'PNG', W / 2 - 60, y, 120, 28.8, 'sprig');
    return y + 58;
  };
  const height = Math.max(draw(open(5000), 0), W + 1);
  const doc = open(height);
  draw(doc, height);
  doc.setProperties({ title: `HAERIN receipt ${order.orderId}`, author: 'HAERIN' });
  return doc.output('blob');
}

export async function downloadReceipt(order: Order) {
  const url = URL.createObjectURL(await receiptPdf(order));
  const link = document.createElement('a');
  link.href = url;
  link.download = `HAERIN-receipt-${order.orderId}.pdf`;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
