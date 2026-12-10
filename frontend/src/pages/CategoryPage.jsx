import CustomDocument from '../custom/CustomDocument'
import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, ArrowRight, ArrowUpRight } from '../components/Icons'
import { getCategoryCards, upcomingEvents } from '../api/cards'
import { getSchool } from '../api/schools'
import photo from '../assets/photo.jpg'
import './category.css'

const university = 'Томский политехнический университет'
const description = 'Томский политехнический университет открылся в 1896 году как Томский технологический институт. Это первый технический вуз в азиатской части Российской империи, где готовили инженеров для всей Сибири.'
const labels = { CUSTOM: 'Свободная карточка', FACT: 'Факт', STATISTIC: 'Статистика', PERSON: 'Персона', MEDIA: 'Медиа', QR: 'QR-код', HISTORY: 'История' }
const historyUrl = 'https://tpu.ru/university/history/'

function External({ href, children, className = '' }) {
  return <a className={`category-link ${className}`} href={href} target="_blank" rel="noreferrer">{children} <ArrowUpRight /></a>
}

function Arrow({ back, onClick, disabled }) {
  return <button type="button" className="category-arrow" aria-label={back ? 'Назад' : 'Вперёд'} onClick={onClick} disabled={disabled}>{back ? <ArrowLeft size={17} /> : <ArrowRight size={17} />}</button>
}

function ImagePlaceholder() {
  return <svg className="category-placeholder" viewBox="0 0 32 32" fill="none" stroke="currentColor" strokeWidth="1.7" aria-hidden="true"><rect x="3" y="3" width="26" height="26" rx="3"/><circle cx="11" cy="11" r="3"/><path d="m4 26 10-10 5 5 4-5 5 5"/></svg>
}

function UniversityHero({ cards }) {
  const images = [{ url: photo, title: '1896 · Главный корпус', caption: 'Историческое здание ТПУ на проспекте Ленина, 30' }]
  const seen = new Set([photo])
  for (const card of cards) {
    if (card.imageUrl && !seen.has(card.imageUrl)) {
      seen.add(card.imageUrl)
      images.push({ url: card.imageUrl, title: labels[card.type], caption: card.title })
    }
    if (images.length === 3) break
  }
  const [index, setIndex] = useState(0)
  const current = images[index % images.length]
  return <section className="category-hero">
    <div className="category-intro">
      <div className="category-kicker">Об университете</div>
      <h1>{university}</h1><p>{description}</p>
      <div className="category-actions">
        <External className="category-primary" href={historyUrl}>Подробнее об истории</External>
        <External href="https://tpu.ru/">ТПУ в цифрах</External>
      </div>
    </div>
    <div className="category-gallery">
      <img src={current.url} alt={current.caption || university} />
      <div className="category-caption"><div className="category-kicker">{current.title}</div><strong>{current.caption}</strong></div>
      <div className="category-gallery-controls">
        <Arrow back onClick={() => setIndex((i) => (i - 1 + images.length) % images.length)} disabled={images.length < 2}/>
        <span className="category-dots">{images.map((image, i) => <button key={image.url} type="button" aria-label={`Фото ${i + 1}`} aria-pressed={i === index % images.length} onClick={() => setIndex(i)} />)}</span>
        <Arrow onClick={() => setIndex((i) => (i + 1) % images.length)} disabled={images.length < 2}/>
      </div>
    </div>
  </section>
}

function SchoolHero({ school }) {
  return <section className="category-hero category-school-hero">
    <div className="category-intro"><div className="category-kicker">О школе</div><h1>{school.name}</h1>
      {school.description && <p>{school.description}</p>}
      {school.siteUrl && <External className="category-primary" href={school.siteUrl}>Официальный сайт школы</External>}
    </div>
    <div className="category-school-logo">{school.logo ? <img src={school.logo} alt={`Логотип ${school.name}`} /> : <ImagePlaceholder />}</div>
  </section>
}

function Facts({ cards, isSchool, status }) {
  const [index, setIndex] = useState(0)
  const touch = useRef(null)
  const active = Math.min(index, Math.max(0, cards.length - 1))
  const card = cards[active]
  const prev = () => setIndex(Math.max(0, active - 1))
  const next = () => setIndex(Math.min(cards.length - 1, active + 1))
  const count = `${active + 1} из ${cards.length}`
  return <section className="category-section">
    <div className="category-section-head"><h2>{isSchool ? 'Факты о школе' : 'Факты о ТПУ'}</h2>{card && <span className="category-count">{count}</span>}</div>
    {!card ? <p className="category-empty">{status === 'loading' ? 'Загрузка карточек…' : status === 'error' ? 'Не удалось загрузить карточки' : 'Карточек пока нет'}</p> : <>
      <div className="category-fact-stage" onTouchStart={(e) => { touch.current = [e.touches[0].clientX, e.touches[0].clientY] }} onTouchEnd={(e) => {
        if (!touch.current) return
        const dx = e.changedTouches[0].clientX - touch.current[0], dy = e.changedTouches[0].clientY - touch.current[1]
        touch.current = null
        if (Math.abs(dx) > 50 && Math.abs(dx) > Math.abs(dy)) { if (dx < 0) next(); else prev() }
      }}>
        <div className="category-fact-desktop-arrow"><Arrow back onClick={prev} disabled={active === 0}/></div>
        <article className={card.type === 'CUSTOM' ? 'category-fact category-custom' : 'category-fact'} key={card.id}>
          <div className="category-fact-body"><div className="category-kicker">{labels[card.type] || card.type}</div><h3>{card.title}</h3>{card.type === 'CUSTOM' ? <CustomDocument payload={card.customPayload} /> : card.text && <p>{card.text}</p>}{card.sourceUrl && <External href={card.sourceUrl}>Источник</External>}</div>
          {card.type !== 'CUSTOM' && <div className="category-fact-visual">
            <div className="category-fact-art">{card.imageUrl ? <img src={card.imageUrl} alt="" /> : <div className="category-cube" aria-hidden="true"><svg viewBox="0 0 120 130"><path fill="#25ad42" d="M60 4 116 36 60 68 4 36Z"/><path fill="#07803b" d="M4 36 60 68 60 126 4 94Z"/><path fill="#196b2d" d="M60 68 116 36 116 94 60 126Z"/></svg></div>}</div>
            {card.value != null && <div className="category-stat"><strong>{card.value}</strong>{card.label && <span>{card.label}</span>}</div>}
          </div>}
        </article>
        <div className="category-fact-desktop-arrow"><Arrow onClick={next} disabled={active >= cards.length - 1}/></div>
      </div>
      <div className="category-fact-mobile-controls"><span className="category-count">{count}</span><div><Arrow back onClick={prev} disabled={active === 0}/><Arrow onClick={next} disabled={active >= cards.length - 1}/></div></div>
    </>}
  </section>
}

const monthFmt = new Intl.DateTimeFormat('ru-RU', { month: 'long', timeZone: 'UTC' })
function dateParts(card) {
  const start = new Date(`${card.startDate}T00:00:00Z`)
  const end = card.endDate ? new Date(`${card.endDate}T00:00:00Z`) : null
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
function Events({ events, isSchool, status }) {
  const [selected, setSelected] = useState(null)
  const [position, setPosition] = useState(0)
  const rail = useRef(null)
  function scroll(direction) {
    const el = rail.current
    const width = el.firstElementChild?.getBoundingClientRect().width || el.clientWidth
    el.scrollBy({ left: direction * (width + 16), behavior: 'smooth' })
  }
  return <section className="category-section category-events">
    <div className="category-section-head"><h2>Ближайшие мероприятия</h2>{!isSchool && <External href="https://tpu.ru/">Календарь событий</External>}</div>
    {events.length ? <><div className="category-event-grid" ref={rail} onScroll={() => { const el = rail.current; setPosition(el.scrollLeft / Math.max(1, el.scrollWidth - el.clientWidth)) }}>
      {events.map((event) => { const [day, month] = dateParts(event); return <article className="category-event" key={event.id}>
        <div className="category-event-date"><strong>{day}</strong><span>{month}</span><b>{event.startTime ? event.startTime.slice(0, 5) : 'Весь день'}</b></div>
        {event.imageUrl && <img className="category-event-img" src={event.imageUrl} alt=""/>}
        <div className="category-event-body"><h3>{event.title}</h3>{event.place && <p><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></svg>{event.place}</p>}<button className="category-link" type="button" onClick={() => setSelected(event)}>О мероприятии <ArrowRight size={15}/></button></div>
      </article> })}
    </div>{events.length > 1 && <div className="category-event-controls"><Arrow back onClick={() => scroll(-1)} disabled={position < 0.01}/><Arrow onClick={() => scroll(1)} disabled={position > 0.99}/></div>}</> : <p className="category-empty">{status === 'loading' ? 'Загрузка мероприятий…' : status === 'error' ? 'Не удалось загрузить мероприятия' : 'Предстоящих мероприятий пока нет'}</p>}
    {selected && <EventPopup event={selected} onClose={() => setSelected(null)}/>}
  </section>
}

function CategoryContent({ schoolId }) {
  const [data, setData] = useState({ school: null, cards: [], status: 'loading', error: '' })
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    let ignore = false
    Promise.all([schoolId ? getSchool(schoolId) : Promise.resolve(null), getCategoryCards(schoolId)])
      .then(([school, cards]) => { if (!ignore) setData({ school, cards, status: 'ready', error: '' }) })
      .catch((e) => { if (!ignore) setData({ school: null, cards: [], status: 'error', error: e.message }) })
    return () => { ignore = true }
  }, [schoolId, attempt])
  const retry = () => {
    setData({ school: null, cards: [], status: 'loading', error: '' })
    setAttempt((i) => i + 1)
  }
  const facts = data.cards.filter((card) => card.type !== 'EVENT')
  return <div className="category-page">
    <nav className="category-breadcrumb" aria-label="Хлебные крошки"><Link to="/">⌂ Главная</Link><span>/</span><span>{schoolId ? 'Наши школы' : 'Университет'}</span><span>/</span><strong>{schoolId ? data.school?.name || 'Школа' : 'О Политехе'}</strong></nav>
    {schoolId ? data.school && <SchoolHero school={data.school}/> : <UniversityHero cards={facts}/>}
    {data.status === 'loading' && <p className="category-empty">Загрузка…</p>}
    {data.status === 'error' && <div className="category-empty"><p>Не удалось загрузить данные. {data.error}</p><button className="state__btn" onClick={retry}>Попробовать ещё раз</button></div>}
    <Facts cards={facts} isSchool={Boolean(schoolId)} status={data.status}/>
    <Events events={upcomingEvents(data.cards)} isSchool={Boolean(schoolId)} status={data.status}/>
  </div>
}
export default function CategoryPage() {
  const { schoolId } = useParams()
  return <CategoryContent key={schoolId || 'tpu'} schoolId={schoolId}/>
}
