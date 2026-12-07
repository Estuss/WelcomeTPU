import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import Card, { FinishCard } from '../components/Card'
import { ArrowLeft, ArrowRight } from '../components/Icons'
import { getCards } from '../api/cards'
import { getSchool } from '../api/schools'

function CardsPage() {
  const { schoolId } = useParams()
  return <CardsViewer key={schoolId || 'tpu'} schoolId={schoolId} />
}

function CardsViewer({ schoolId }) {
  const navigate = useNavigate()
  const [schoolName, setSchoolName] = useState('')
  const title = schoolId ? schoolName : 'О ТПУ'

  const [cards, setCards] = useState([])
  const [status, setStatus] = useState('loading') // loading | error | ready
  const [error, setError] = useState('')
  const [index, setIndex] = useState(0)
  const touchStart = useRef(null)
  const [dir, setDir] = useState('next') // куда листаем, для анимации

  const [attempt, setAttempt] = useState(0)
  const retry = () => {
    setStatus('loading')
    setAttempt((n) => n + 1)
  }

  useEffect(() => {
    let active = true
    getCards(schoolId)
      .then((data) => {
        if (!active) return
        setCards(data)
        setStatus('ready')
      })
      .catch((e) => {
        if (!active) return
        setError(e.message)
        setStatus('error')
      })
    // название школы для заголовка; если не загрузилось, заголовок просто будет пустым
    if (schoolId) {
      getSchool(schoolId)
        .then((s) => { if (active) setSchoolName(s.name) })
        .catch(() => {})
    }
    return () => { active = false }
  }, [schoolId, attempt])

  // последний экран "Спасибо за просмотр" считается отдельным шагом
  const total = cards.length + 1
  const isFinish = index === cards.length

  const next = useCallback(() => {
    setDir('next')
    setIndex((i) => Math.min(i + 1, total - 1))
  }, [total])
  const prev = useCallback(() => {
    setDir('prev')
    setIndex((i) => Math.max(i - 1, 0))
  }, [])

  useEffect(() => {
    if (status !== 'ready') return
    const onKey = (e) => {
      if (e.key === 'ArrowRight') next()
      if (e.key === 'ArrowLeft') prev()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [status, next, prev])

  const onTouchStart = (e) => {
    touchStart.current = { x: e.touches[0].clientX, y: e.touches[0].clientY }
  }
  const onTouchEnd = (e) => {
    if (!touchStart.current) return
    const dx = e.changedTouches[0].clientX - touchStart.current.x
    const dy = e.changedTouches[0].clientY - touchStart.current.y
    touchStart.current = null
    if (Math.abs(dx) < 50 || Math.abs(dx) < Math.abs(dy)) return
    if (dx < 0) next()
    else prev()
  }

  const counter = `${index + 1} из ${total}`

  let content
  if (status === 'loading') {
    content = <div className="state">Загрузка…</div>
  } else if (status === 'error') {
    content = (
      <div className="state">
        <p>Не удалось загрузить карточки. {error}</p>
        <button className="state__btn" onClick={retry}>Попробовать ещё раз</button>
      </div>
    )
  } else if (cards.length === 0) {
    content = (
      <div className="state">
        <p>Карточек пока нет</p>
        <Link className="state__btn" to="/">На главную</Link>
      </div>
    )
  }

  return (
    <div className="viewer">
      <div className="viewer__top">
        <Link to="/" className="back">
          <ArrowLeft size={16} />
          <span>На главную</span>
        </Link>
        <div className="viewer__title">{title}</div>
        {status === 'ready' && cards.length > 0 && <div className="viewer__count">{counter}</div>}
      </div>

      {content ? (
        <div className="viewer__stage viewer__stage--state">{content}</div>
      ) : (
        <>
          <div className="viewer__stage" onTouchStart={onTouchStart} onTouchEnd={onTouchEnd}>
            <button className="round round--prev" onClick={prev} disabled={index === 0} aria-label="Назад">
              <ArrowLeft size={28} />
            </button>
            <div className={`stack${isFinish ? ' stack--finish' : ''}`}>
              <div key={index} className={`slide slide--${dir}`}>
                {isFinish ? <FinishCard /> : <Card card={cards[index]} />}
              </div>
            </div>
            <button
              className={`round round--next${isFinish ? ' round--filled' : ''}`}
              onClick={isFinish ? () => navigate('/') : next}
              aria-label={isFinish ? 'На главную' : 'Вперёд'}
            >
              <ArrowRight size={28} />
            </button>
          </div>
          <div className="viewer__count viewer__count--mobile">{counter}</div>
        </>
      )}
    </div>
  )
}

export default CardsPage
