import { QRCodeSVG } from 'qrcode.react'
import { ArrowUpRight } from './Icons'

export default function CardQr({ url }) {
  return (
    <a className="card-qr" href={url} target="_blank" rel="noreferrer">
      <QRCodeSVG value={url} size={240} marginSize={4} aria-hidden="true" />
      <span>Открыть ссылку <ArrowUpRight /></span>
    </a>
  )
}
