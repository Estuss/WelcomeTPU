import PublishedCard, { External } from '../components/PublishedCard'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext, useParams } from 'react-router-dom'
import { ArrowLeft, ArrowRight } from '../components/Icons'
import { getCategoryCards, upcomingEvents } from '../api/cards'
import mainBuilding from '../assets/photo.jpg'
import reactor from '../assets/cards/reactor.jpg'
import itrLab from '../assets/itr/robotics-lab.jpg'
import itrTeam from '../assets/itr/ascentway-team.jpg'
import itrLearning from '../assets/itr/study-programmes.jpg'
import './category.css'

const university = 'Томский политехнический университет'
const description = 'Томский политехнический университет открылся в 1896 году как Томский технологический институт. Это первый технический вуз в азиатской части Российской империи, где готовили инженеров для всей Сибири.'
const universityPhotos = [
  { url: mainBuilding, alt: 'Главный корпус Томского политехнического университета' },
  { url: reactor, alt: 'Исследовательский реактор ТПУ' },
]
const itrPhotos = [
  { url: itrLab, alt: 'Практическая подготовка в лаборатории промышленной робототехники ИШИТР' },
  { url: itrTeam, alt: 'Студенты ИШИТР на хакатоне U-NOVUS «Система Хак»' },
  { url: itrLearning, alt: 'Фотография из публикации ИШИТР об образовательных программах' },
]
const historyUrl = 'https://tpu.ru/university/history/'

function Arrow({ back, onClick, disabled }) {
  return <button type="button" className="category-arrow" aria-label={back ? 'Назад' : 'Вперёд'} onClick={onClick} disabled={disabled}>{back ? <ArrowLeft size={17} /> : <ArrowRight size={17} />}</button>
}

function ImagePlaceholder() {
  return <svg className="category-placeholder" viewBox="0 0 32 32" fill="none" stroke="currentColor" strokeWidth="1.7" aria-hidden="true"><rect x="3" y="3" width="26" height="26" rx="3"/><circle cx="11" cy="11" r="3"/><path d="m4 26 10-10 5 5 4-5 5 5"/></svg>
}

function HeroGallery({ photos, label }) {
  const [index, setIndex] = useState(0)
  const current = photos[index]
  return <div className="category-gallery" role="group" aria-label={label}>
    <img src={current.url} alt={current.alt} />
    <div className="category-gallery-controls">
      <Arrow back onClick={() => setIndex((i) => (i - 1 + photos.length) % photos.length)} />
      <span className="category-dots">{photos.map((image, i) => <button key={image.url} type="button" aria-label={`Фото ${i + 1}`}
        aria-pressed={i === index} onClick={() => setIndex(i)} />)}</span>
      <Arrow onClick={() => setIndex((i) => (i + 1) % photos.length)} />
    </div>
  </div>
}

function UniversityHero() {
  return <section className="category-hero">
    <div className="category-intro">
      <div className="category-kicker">Об университете</div>
      <h1>{university}</h1><p>{description}</p>
      <div className="category-actions">
        <External className="category-primary" href={historyUrl}>Подробнее об истории</External>
        <External href="https://tpu.ru/">ТПУ в цифрах</External>
      </div>
    </div>
    <HeroGallery photos={universityPhotos} label="Фотографии Томского политеха" />
  </section>
}

function SchoolHero({ school }) {
  return <section className="category-hero category-school-hero">
    <div className="category-intro"><div className="category-kicker">О школе</div><h1>{school.name}</h1>
      {school.description && <p>{school.description}</p>}
      {school.siteUrl && <External className="category-primary" href={school.siteUrl}>Официальный сайт школы</External>}
    </div>
    {school.shortName === 'ИШИТР' ? <HeroGallery photos={itrPhotos} label="Фотографии ИШИТР" /> : <div className="category-school-logo">{school.wordmark ? (
      <img
        className={`${school.logo !== school.wordmark ? 'category-school-logo__wordmark' : ''}${school.logoOnDark ? ' school-logo--dark' : ''}`}
        src={school.wordmark}
        alt={`Логотип ${school.name}`}
      />
    ) : <ImagePlaceholder />}</div>}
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
        <PublishedCard key={card.id} card={card} />
        <div className="category-fact-desktop-arrow"><Arrow onClick={next} disabled={active >= cards.length - 1}/></div>
      </div>
      <div className="category-fact-mobile-controls"><span className="category-count">{count}</span><div><Arrow back onClick={prev} disabled={active === 0}/><Arrow onClick={next} disabled={active >= cards.length - 1}/></div></div>
    </>}
  </section>
}

function Events({ events, isSchool, schoolLabel, status }) {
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
      {events.map(event => <PublishedCard key={event.id} card={event} schoolLabel={schoolLabel} />)}
    </div>{events.length > 1 && <div className="category-event-controls"><Arrow back onClick={() => scroll(-1)} disabled={position < 0.01}/><Arrow onClick={() => scroll(1)} disabled={position > 0.99}/></div>}</> : <p className="category-empty">{status === 'loading' ? 'Загрузка мероприятий…' : status === 'error' ? 'Не удалось загрузить мероприятия' : 'Предстоящих мероприятий пока нет'}</p>}
  </section>
}

function CategoryContent({ schoolId }) {
  const { school, schoolError, schoolLoading, retrySchool } = useOutletContext()
  const [data, setData] = useState({ cards: [], status: 'loading', error: '' })
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    let ignore = false
    getCategoryCards(schoolId)
      .then((cards) => { if (!ignore) setData({ cards, status: 'ready', error: '' }) })
      .catch((e) => { if (!ignore) setData({ cards: [], status: 'error', error: e.message }) })
    return () => { ignore = true }
  }, [schoolId, attempt])
  const retry = () => {
    if (schoolError) retrySchool()
    if (data.status === 'error') {
      setData({ cards: [], status: 'loading', error: '' })
      setAttempt((i) => i + 1)
    }
  }
  const status = schoolError || data.status === 'error' ? 'error' : schoolLoading ? 'loading' : data.status
  const facts = data.cards.filter((card) => card.type !== 'EVENT')
  return <div className="category-page">
    <nav className="category-breadcrumb" aria-label="Хлебные крошки"><Link to="/">⌂ Главная</Link><span>/</span><span>{schoolId ? 'Наши школы' : 'Университет'}</span><span>/</span><strong>{schoolId ? school?.name || 'Школа' : 'О Политехе'}</strong></nav>
    {schoolId ? school && <SchoolHero school={school}/> : <UniversityHero/>}
    {status === 'loading' && <p className="category-empty">Загрузка…</p>}
    {status === 'error' && <div className="category-empty"><p>Не удалось загрузить данные. {schoolError || data.error}</p><button className="state__btn" onClick={retry}>Попробовать ещё раз</button></div>}
    <Facts cards={facts} isSchool={Boolean(schoolId)} status={data.status}/>
    <Events events={upcomingEvents(data.cards)} isSchool={Boolean(schoolId)}
      schoolLabel={schoolId ? school?.shortName || school?.name : 'ТПУ · Общее'} status={data.status}/>
  </div>
}
export default function CategoryPage() {
  const { schoolId } = useParams()
  return <CategoryContent key={schoolId || 'tpu'} schoolId={schoolId}/>
}
