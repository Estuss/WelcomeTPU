import { useEffect, useMemo, useRef, useState } from 'react'
import { NavLink, Outlet, useMatch, useNavigate } from 'react-router-dom'
import AdminHeader from './AdminHeader'
import { downloadBackup, getMe, logout } from '../api/admin'
import './admin.css'

// Обёртка для всех страниц админки: проверяет вход и рисует шапку.
function AdminLayout() {
  const navigate = useNavigate()
  const isCardEditor = useMatch('/admin/cards/*')
  const cardsListScroll = useRef(null)
  const cardsListNavigation = useMemo(() => ({
    rememberScroll(search) {
      cardsListScroll.current = { search, top: window.scrollY }
    },
    restoreScroll(search) {
      const saved = cardsListScroll.current
      cardsListScroll.current = null
      if (saved?.search === search) window.scrollTo({ top: saved.top, behavior: 'instant' })
    },
  }), [])
  const [status, setStatus] = useState('checking') // checking | ok | error
  const [error, setError] = useState('')
  const [backup, setBackup] = useState('idle') // idle | loading | error

  useEffect(() => {
    getMe()
      .then(user => {
        if (user.is_admin === false) navigate('/admin/login?error=forbidden', { replace: true })
        else setStatus('ok')
      })
      .catch((e) => {
        if (e.status === 401 || e.status === 403) {
          navigate(e.status === 403 ? '/admin/login?error=forbidden' : '/admin/login', { replace: true })
        } else {
          setError(e.message)
          setStatus('error')
        }
      })
  }, [navigate])

  const onLogout = async () => {
    try {
      await logout()
    } finally {
      navigate('/admin/login', { replace: true })
    }
  }

  const onBackup = async () => {
    setBackup('loading')
    try {
      await downloadBackup()
      setBackup('idle')
    } catch (e) {
      setBackup('error')
      window.alert(`Не удалось скачать копию: ${e.message}`)
    }
  }

  if (status === 'checking') {
    return (
      <div className="admin">
        <AdminHeader />
        <div className="admin-state">Проверяем вход…</div>
      </div>
    )
  }
  if (status === 'error') {
    return (
      <div className="admin">
        <AdminHeader />
        <div className="admin-state">Не удалось проверить вход. {error}</div>
      </div>
    )
  }

  return (
    <div className="admin">
      <AdminHeader
        navigation={
          <nav className="admin-tabs" aria-label="Разделы админ-панели">
            <NavLink to="/admin" end className={({ isActive }) => isActive || isCardEditor ? 'admin-tabs__active' : undefined}>
              Карточки
            </NavLink>
            <NavLink to="/admin/admins">Администраторы</NavLink>
            <NavLink to="/admin/quizzes">Опросники</NavLink>
          </nav>
        }
        tools={
          <>
            <button className="btn btn--outline btn--header" onClick={onBackup} disabled={backup === 'loading'}>
              {backup === 'loading' ? 'Готовим копию…' : 'Скачать резервную копию'}
            </button>
            <a className="btn btn--outline btn--header" href="/">На основной сайт</a>
          </>
        }
      >
        <button className="btn btn--green btn--header" onClick={onLogout}>Выйти</button>
      </AdminHeader>
      <main className="admin-main">
        <Outlet context={cardsListNavigation} />
      </main>
    </div>
  )
}

export default AdminLayout
