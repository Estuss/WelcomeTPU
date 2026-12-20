import { useEffect, useMemo, useRef, useState } from 'react'
import { NavLink, Outlet, useMatch, useNavigate } from 'react-router-dom'
import AdminHeader from './AdminHeader'
import { downloadBackup, getMe, importCardBackup, logout } from '../api/admin'
import './admin.css'

function BackupIcon({ upload = false }) {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M4 16v4h16v-4M12 4v11" />
      <path d={upload ? 'm8 8 4-4 4 4' : 'm8 11 4 4 4-4'} />
    </svg>
  )
}

// Обёртка для всех страниц админки: проверяет вход и рисует шапку.
function AdminLayout() {
  const navigate = useNavigate()
  const isCardEditor = useMatch('/admin/cards/*')
  const cardsListScroll = useRef(null)
  const importFile = useRef(null)
  const [importing, setImporting] = useState(false)
  const [importMessage, setImportMessage] = useState('')
  const [importVersion, setImportVersion] = useState(0)
  const cardsListNavigation = useMemo(() => ({
    importVersion,
    rememberScroll(search) {
      cardsListScroll.current = { search, top: window.scrollY }
    },
    restoreScroll(search) {
      const saved = cardsListScroll.current
      cardsListScroll.current = null
      if (saved?.search === search) window.scrollTo({ top: saved.top, behavior: 'instant' })
    },
  }), [importVersion])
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

  const onImport = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || importing) return
    setImporting(true)
    setImportMessage('')
    try {
      const { added, skipped, missingImages } = await importCardBackup(file)
      setImportMessage(`Добавлено черновиков: ${added}. Пропущено дублей: ${skipped}.`
        + (missingImages ? ` Пропущено ссылок на отсутствующие изображения: ${missingImages}.` : ''))
      if (added) {
        setImportVersion((version) => version + 1)
        navigate('/admin?published=false')
      }
    } catch (e) {
      setImportMessage(`Не удалось импортировать карточки. ${e.message}`)
    } finally {
      setImporting(false)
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
            <div className="admin-header__backup" role="group" aria-label="Резервная копия и импорт">
              <button type="button" className="btn btn--outline btn--header btn--header-icon"
                onClick={onBackup} disabled={backup === 'loading'} aria-busy={backup === 'loading'}
                aria-label="Скачать резервную копию" title="Скачать резервную копию">
                <BackupIcon />
              </button>
              <input ref={importFile} type="file" accept=".sql" hidden onChange={onImport} />
              <button type="button" className="btn btn--outline btn--header btn--header-icon"
                disabled={importing} aria-busy={importing} onClick={() => importFile.current?.click()}
                aria-label="Загрузить карточки из SQL" title="Загрузить карточки из SQL">
                <BackupIcon upload />
              </button>
            </div>
            <a className="btn btn--outline btn--header" href="/">На основной сайт</a>
          </>
        }
      >
        <button className="btn btn--green btn--header" onClick={onLogout}>Выйти</button>
      </AdminHeader>
      <main className="admin-main">
        {importMessage && <p role="status">{importMessage}</p>}
        <Outlet context={cardsListNavigation} />
      </main>
    </div>
  )
}

export default AdminLayout
