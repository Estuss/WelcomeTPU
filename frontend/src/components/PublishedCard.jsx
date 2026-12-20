import { useEffect, useRef, useState } from 'react'
import { ArrowRight, ArrowUpRight } from './Icons'
import CustomDocument from '../custom/CustomDocument'
import CardQr from './CardQr'
import { TYPE_NAMES } from '../admin/format'

export function External({ href, children, className = '' }) {
  return <a className={`category-link ${className}`} href={href} target="_blank" rel="noreferrer">{children} <ArrowUpRight /></a>
}

const monthFmt = new Intl.DateTimeFormat('ru-RU', { month: 'long', timeZone: 'UTC' })
function dateParts(card) {
  const start = new Date(`${card.startDate}T00:00:00Z`)
  const end = card.endDate ? new Date(`${card.endDate}T00:00:00Z`) : null
  if (!Number.isFinite(start.getTime())) return ['', '']
  const month = monthFmt.format(start)
  // Russian genitive month from a complete date.
  const genitive = new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long', timeZone: 'UTC' })
  if (end && card.endDate !== card.startDate) {
    if (end.getUTCMonth() === start.getUTCMonth() && end.getUTCFullYear() === start.getUTCFullYear()) return [`${start.getUTCDate()}–${end.getUTCDate()}`, genitive.format(start).split(' ').slice(1).join(' ')]
    return [genitive.format(start), `– ${genitive.format(end)}`]
  }
  return [String(start.getUTCDate()), genitive.format(start).split(' ').slice(1).join(' ') || month]
}
function EventPopup({ event, onClose }) {
  const dialog = useRef(null)
  useEffect(() => {
    const el = dialog.current
    el.showModal()
    return () => { if (el.open) el.close() }
  }, [])
  return <dialog ref={dialog} className="category-popup" onCancel={(e) => { e.preventDefault(); onClose() }} onClick={(e) => { if (e.target === e.currentTarget) { const r = e.currentTarget.getBoundingClientRect(); if (e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom) onClose() } }} aria-labelledby="event-title">
    <button className="category-popup-close" type="button" onClick={onClose} aria-label="Закрыть">×</button>
    {event.imageUrl && <img className="category-popup-img" src={event.imageUrl} alt=""/>}
    <h2 id="event-title">{event.title}</h2>
    {event.date && <p>{event.date}{event.time && ` · ${event.time}`}</p>}
    {event.place && <p>{event.place}</p>}
    {event.text && <p className="category-popup-text">{event.text}</p>}
    <div className="category-popup-links">{event.sourceUrl && <External href={event.sourceUrl}>Источник</External>}{event.linkUrl && <External className="category-primary" href={event.linkUrl}>Перейти к мероприятию</External>}</div>
  </dialog>
}
function EventCard({ event }) {
  const [open, setOpen] = useState(false)
  const [day, month] = dateParts(event)
  return <>
    <article className="category-event">
        <div className="category-event-date"><strong>{day}</strong><span>{month}</span><b>{event.time || 'Весь день'}</b></div>
        {event.imageUrl && <img className="category-event-img" src={event.imageUrl} alt=""/>}
        <div className="category-event-body"><h3>{event.title}</h3>{event.place && <p><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></svg>{event.place}</p>}<button className="category-link" type="button" onClick={() => setOpen(true)}>О мероприятии <ArrowRight size={15}/></button></div>
      </article>
    {open && <EventPopup event={event} onClose={() => setOpen(false)} />}
  </>
}

export default function PublishedCard({ card, files }) {
  if (card.type === 'EVENT') return <EventCard event={card} />
  const qr = card.qrTargetUrl && <CardQr url={card.qrTargetUrl} />
  return (
    <article className={card.type === 'CUSTOM' ? 'category-fact category-custom' : 'category-fact'}>
      <div className="category-fact-body">
        {card.type !== 'CUSTOM' && <div className="category-kicker">{TYPE_NAMES[card.type] || (card.type === 'HISTORY' && 'История') || card.type}</div>}
        <h3>{card.title}</h3>
        {card.type === 'CUSTOM' ? <CustomDocument payload={card.customPayload} files={files} /> : card.text && <p>{card.text}</p>}
        {card.imageUrl && qr}
        {card.sourceUrl && <External href={card.sourceUrl}>Источник</External>}
      </div>
      {card.type !== 'CUSTOM' && <div className="category-fact-visual">
        <div className="category-fact-art">{card.imageUrl ? <img src={card.imageUrl} alt="" /> : qr || <div className="category-cube" aria-hidden="true"><svg viewBox="0 0 120 130"><path fill="#25ad42" d="M60 4 116 36 60 68 4 36Z"/><path fill="#07803b" d="M4 36 60 68 60 126 4 94Z"/><path fill="#196b2d" d="M60 68 116 36 116 94 60 126Z"/></svg></div>}</div>
        {card.value != null && <div className="category-stat"><strong>{card.value}</strong>{card.label && <span>{card.label}</span>}</div>}
      </div>}
    </article>
  )
}
