import { Link, useMatch } from 'react-router-dom'
import logo from '../assets/logo-tpu.png'

function Header({ school }) {
  const isHome = useMatch('/')
  const schoolLogo = school?.wordmark
  return (
    <header className="header">
      <Link to="/" className="header__logo">
        <img src={schoolLogo || logo} alt={schoolLogo ? school.name : 'Томский политехнический университет'} className={`header__img${school?.logoOnDark ? ' school-logo--dark' : ''}`} />
      </Link>
      {isHome && (
        <nav className="header__links site-links" aria-label="Основные ссылки">
          <Link to="/tpu">О Политехе</Link>
          <a href="#schools">Наши школы</a>
          <a href="https://tpu.ru/abiturient/">Абитуриентам</a>
        </nav>
      )}
    </header>
  )
}

export default Header
