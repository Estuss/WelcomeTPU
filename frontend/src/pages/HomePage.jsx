import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import SchoolCard from '../components/SchoolCard'
import { ArrowRight } from '../components/Icons'
import { getSchools } from '../api/schools'
import photoBlob from '../assets/photo-blob.webp'
import photo from '../assets/photo.jpg'
import logo from '../assets/logo-tpu.png'
import swirls from '../assets/swirls.svg'
import swirlsMobile from '../assets/swirls-mobile.svg'

const START_LINKS = [
  { title: 'Выбрать профессию', to: '/quizzes' },
  { title: 'Узнать жизнь студентов', href: 'https://tpu.ru/tpu-life/' },
  { title: 'Посмотреть реальные проекты', href: 'https://news.tpu.ru/news/16-studencheskikh-komand-predstavili-rezultaty-vitriny-proektov-/' },
]

function HomePage() {
  const [schools, setSchools] = useState([])
  const [status, setStatus] = useState('loading') // loading | error | ready
  const [error, setError] = useState('')

  const [attempt, setAttempt] = useState(0)
  const retry = () => {
    setStatus('loading')
    setAttempt((n) => n + 1)
  }

  useEffect(() => {
    let active = true
    getSchools()
      .then((data) => {
        if (!active) return
        setSchools(data)
        setStatus('ready')
      })
      .catch((e) => {
        if (!active) return
        setError(e.message)
        setStatus('error')
      })
    return () => { active = false }
  }, [attempt])

  return (
    <>
      <section className="hero">
        <div className="hero__sw hero__sw--l" style={{ backgroundImage: `url(${swirls})` }} />
        <div className="hero__sw hero__sw--r" style={{ backgroundImage: `url(${swirls})` }} />
        <img className="hero__swirls" src={swirlsMobile} alt="" />
        <div className="hero__photo-mobile" style={{ backgroundImage: `url(${photo})` }} />
        <img className="hero__photo" src={photoBlob} alt="Главный корпус ТПУ" />
        <div className="hero__content">
          <h1 className="hero__title">
            Добро пожаловать в <br className="br-desktop" />
            <span className="hero__title-accent">Томский Политехнический Университет</span>
          </h1>
          <p className="hero__text">
            Изучайте интересные факты, истории студентов, статистику и предстоящие мероприятия.
            <br />
            Выберите категорию «О Политехе» или интересующую вас инженерную школу, чтобы начать
            просмотр карточек.
          </p>
          <Link to="/tpu" className="about">
            <span className="about__title">О Политехе</span>
            <span className="about__more">
              Читайте в нашей подборке
              <ArrowRight size={28} />
            </span>
          </Link>
        </div>
      </section>

      <section className="schools">
        <nav className="home-start" aria-labelledby="home-start-title">
          <h2 className="home-start__title" id="home-start-title">С чего начнём?</h2>
          <div className="home-start__links">
            {START_LINKS.map(({ title, href, to }) => {
              const content = <>{title}<span aria-hidden="true"><ArrowRight size={22} /></span></>
              return to
                ? <Link className="home-start__link" key={to} to={to}>{content}</Link>
                : <a className="home-start__link" key={href} href={href}>{content}</a>
            })}
          </div>
        </nav>
        <h2 className="schools__title" id="schools">Наши школы</h2>
        {status === 'loading' && <div className="schools__state">Загружаем школы…</div>}
        {status === 'error' && (
          <div className="schools__state">
            <p>Не удалось загрузить школы. {error}</p>
            <button className="state__btn" onClick={retry}>Попробовать ещё раз</button>
          </div>
        )}
        {status === 'ready' && schools.length === 0 && (
          <div className="schools__state">Школ пока нет</div>
        )}
        {status === 'ready' && schools.length > 0 && (
          <div className="schools__grid">
            {schools.map((s, i) => (
              <SchoolCard key={s.id} school={s} index={i} />
            ))}
          </div>
        )}
      </section>
      <footer className="home-footer">
        <div className="home-footer__inner">
          <a href="https://tpu.ru/" className="home-footer__brand">
            <img src={logo} alt="Томский политехнический университет" />
          </a>
          <nav className="site-links" aria-label="Ссылки внизу страницы">
            <Link to="/tpu">О Политехе</Link>
            <a href="#schools">Наши школы</a>
            <a href="https://tpu.ru/abiturient/">Абитуриентам</a>
          </nav>
        </div>
      </footer>
    </>
  )
}

export default HomePage
