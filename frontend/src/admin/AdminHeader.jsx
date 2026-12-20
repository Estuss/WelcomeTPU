import { Link } from 'react-router-dom'
import logo from '../assets/logo-tpu.png'

function AdminHeader({ children, tools, navigation }) {
  return (
    <header className={navigation ? 'admin-header admin-header--with-tabs' : 'admin-header'}>
      <Link to="/admin" className="admin-header__logo" aria-label="Админ-панель">
        <img src={logo} alt="Томский политехнический университет" />
      </Link>
      {navigation}
      <div className="admin-header__actions">
        {tools && <div className="admin-header__tools">{tools}</div>}
        {children}
      </div>
    </header>
  )
}

export default AdminHeader
