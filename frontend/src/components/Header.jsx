import { Link } from 'react-router-dom'
import logo from '../assets/logo-tpu.png'

function Header({ school }) {
  return (
    <header className="header">
      <Link to="/" className="header__logo">
        <img src={school?.logo || logo} alt={school?.logo ? school.name : 'Томский политехнический университет'} className="header__img" />
      </Link>
    </header>
  )
}

export default Header
