import { useEffect, useId, useRef, useState } from 'react'
import { ArrowRight, ArrowUpRight } from './Icons'
import CustomDocument from '../custom/CustomDocument'
import CardQr from './CardQr'
import CardVideo from './CardVideo'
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
const weekdayFmt = new Intl.DateTimeFormat('ru-RU', { weekday: 'long', timeZone: 'UTC' })
const eventIcons = {
  date: <><rect x="4" y="6" width="16" height="14" rx="2"/><path d="M8 3v6m8-6v6M4 10h16"/></>,
  time: <><circle cx="12" cy="12" r="8"/><path d="M12 8v4l3 2"/></>,
  place: <><path d="M19 10c0 4-7 10-7 10s-7-6-7-10a7 7 0 1 1 14 0Z"/><circle cx="12" cy="10" r="2"/></>,
  link: <><path d="m9 15 6-6m-5 8-2 2a4 4 0 0 1-5-5l4-4a4 4 0 0 1 5 0m2-3 2-2a4 4 0 0 1 5 5l-4 4a4 4 0 0 1-5 0"/></>,
}

function EventIcon({ name }) {
  return <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{eventIcons[name]}</svg>
}

function EventInfo({ icon, label, value, note }) {
  return <div className={`event-popup__info event-popup__info--${icon}`}>
    <span className="event-popup__info-icon"><EventIcon name={icon} /></span>
    <div><dt>{label}</dt><dd>{value}{note && <small>{note}</small>}</dd></div>
  </div>
}

function EventDescription({ text }) {
  const blocks = []
  for (const [index, line] of text.split(/\r?\n/).entries()) {
    const item = /^\s*[-–•]\s+(.+)$/.exec(line)?.[1]
    const previous = blocks.at(-1)
    if (item && previous?.items) previous.items.push(item)
    else if (item) blocks.push({ index, items: [item] })
    else if (previous?.lines) previous.lines.push(line)
    else blocks.push({ index, lines: [line] })
  }
  return <section className="event-popup__description" aria-label="О событии">
    <h3>О событии</h3>
    {blocks.map(({ index, lines, items }) => items
      ? <ul key={index}>{items.map((item, i) => <li key={i}>{item}</li>)}</ul>
      : <p key={index}>{lines.join('\n')}</p>)}
  </section>
}

function EventPopup({ event, schoolLabel, onClose }) {
  const dialog = useRef(null)
  const titleId = useId()
  const start = new Date(`${event.startDate}T00:00:00Z`)
  const weekday = Number.isFinite(start.getTime()) && (!event.endDate || event.endDate === event.startDate)
    ? weekdayFmt.format(start) : ''
  const hasMedia = Boolean(event.imageUrl || event.videoUrl)
  const target = event.linkUrl || event.sourceUrl
  useEffect(() => {
    const el = dialog.current
    el.showModal()
    return () => { if (el.open) el.close() }
  }, [])
  function closeOnBackdrop(event) {
    if (event.target !== event.currentTarget) return
    const { left, right, top, bottom } = event.currentTarget.getBoundingClientRect()
    if (event.clientX < left || event.clientX > right || event.clientY < top || event.clientY > bottom) onClose()
  }

  return <dialog ref={dialog} className={`category-popup${hasMedia ? ' category-popup--media' : ''}`}
    onCancel={(e) => { e.preventDefault(); onClose() }} onClick={closeOnBackdrop} aria-labelledby={titleId}>
    <div className="event-popup">
      {hasMedia && <div className="event-popup__media">
        {event.imageUrl && <img className="event-popup__image" src={event.imageUrl} alt="" />}
        <CardVideo url={event.videoUrl} title={event.title} poster={event.imageUrl} />
      </div>}
      <div className="event-popup__body">
        <div className="event-popup__content">
          <div className="event-popup__header">
            <div className="event-popup__labels">
              <span className="category-kicker">Мероприятие</span>
              {schoolLabel && <span className="event-popup__school">{schoolLabel}</span>}
            </div>
            <button className="event-popup__close" type="button" onClick={onClose} aria-label="Закрыть">×</button>
          </div>
          <h2 id={titleId}>{event.title}</h2>
          {(event.date || event.time || event.place) && <dl className="event-popup__details">
            {event.date && <EventInfo icon="date" label="Дата" value={event.date} note={weekday} />}
            {event.time && <EventInfo icon="time" label="Время" value={event.time} note="Томск (UTC+7)" />}
            {event.place && <EventInfo icon="place" label="Место проведения" value={event.place} />}
          </dl>}
          {event.text && <EventDescription text={event.text} />}
        </div>
        {target && <div className="event-popup__links">
          <External className="category-primary" href={target}>Перейти к мероприятию</External>
          {event.sourceUrl && event.sourceUrl !== target && <a className="event-popup__source" href={event.sourceUrl}
            target="_blank" rel="noreferrer" aria-label="Открыть источник" title="Открыть источник"><EventIcon name="link" /></a>}
        </div>}
      </div>
    </div>
  </dialog>
}
function EventCard({ event, schoolLabel }) {
  const [open, setOpen] = useState(false)
  const [day, month] = dateParts(event)
  return <>
    <article className="category-event">
        <div className="category-event-date"><strong>{day}</strong><span>{month}</span><b>{event.time || 'Весь день'}</b></div>
        {event.imageUrl && <img className="category-event-img" src={event.imageUrl} alt=""/>}
        <div className="category-event-body"><h3>{event.title}</h3>{event.place && <p><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></svg>{event.place}</p>}<button className="category-link" type="button" onClick={() => setOpen(true)}>О мероприятии <ArrowRight size={15}/></button></div>
      </article>
    {open && <EventPopup event={event} schoolLabel={schoolLabel} onClose={() => setOpen(false)} />}
  </>
}

export default function PublishedCard({ card, files, schoolLabel }) {
  if (card.type === 'EVENT') return <EventCard event={card} schoolLabel={schoolLabel} />
  const qr = card.qrTargetUrl && <CardQr url={card.qrTargetUrl} />
  const video = card.videoUrl && <CardVideo key={card.videoUrl} url={card.videoUrl} title={card.title}
    poster={card.imageUrl} caption={card.videoCaption} cover={card.type !== 'CUSTOM'} />
  const custom = card.type === 'CUSTOM'
  const art = video || (card.imageUrl ? <img src={card.imageUrl} alt="" /> : qr)
  const hasVisual = custom ? Boolean(card.imageUrl) : Boolean(art || card.value != null)
  const visual = custom && card.imageUrl ? <img src={card.imageUrl} alt="" /> : art
  return (
    <article className={custom ? 'category-fact category-custom' : hasVisual ? 'category-fact' : 'category-fact category-fact--text'}>
      <div className="category-fact-body">
        {card.type !== 'CUSTOM' && <div className="category-kicker">{TYPE_NAMES[card.type] || (card.type === 'HISTORY' && 'История') || card.type}</div>}
        <h3>{card.title}</h3>
        {card.type === 'CUSTOM' ? <CustomDocument payload={card.customPayload} files={files} /> : card.text && <p>{card.text}</p>}
        {(video || card.imageUrl) && qr}
        {custom && video}
        {card.sourceUrl && <External href={card.sourceUrl}>Источник</External>}
      </div>
      {hasVisual && <div className="category-fact-visual">
        {visual && <div className="category-fact-art">{visual}</div>}
        {card.value != null && <div className="category-stat"><strong>{card.value}</strong>{card.label && <span>{card.label}</span>}</div>}
      </div>}
    </article>
  )
}
