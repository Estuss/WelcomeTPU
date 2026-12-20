import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { addAdministrator, deleteAdministrator, getAdministrators } from '../api/admin'
import ConfirmDialog from './ConfirmDialog'

function AdminUsersPage() {
  const navigate = useNavigate()
  const [admins, setAdmins] = useState(null)
  const [loadError, setLoadError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [userId, setUserId] = useState('')
  const [addError, setAddError] = useState('')
  const [adding, setAdding] = useState(false)
  const [selected, setSelected] = useState(null)
  const [deleteError, setDeleteError] = useState('')
  const [deleting, setDeleting] = useState(false)

  useEffect(() => {
    let active = true
    getAdministrators().then(
      (data) => { if (active) setAdmins(data) },
      (error) => {
        if (!active) return
        if (error.status === 401 || error.status === 403) {
        navigate(error.status === 403 ? '/admin/login?error=forbidden' : '/admin/login', { replace: true })
        } else {
          setLoadError(error.message)
        }
      },
    )
    return () => { active = false }
  }, [attempt, navigate])

  function reload() {
    setAdmins(null)
    setLoadError('')
    setAttempt((value) => value + 1)
  }

  async function onAdd(event) {
    event.preventDefault()
    const id = userId.trim()
    if (!/^[1-9]\d{0,18}$/.test(id) || BigInt(id) > 9223372036854775807n) {
      setAddError('Введите положительный ID пользователя ТПУ.')
      return
    }

    setAddError('')
    setAdding(true)
    try {
      await addAdministrator(id)
      setUserId('')
      reload()
    } catch (error) {
      setAddError(error.status === 409 ? 'Пользователь уже в списке администраторов.' : error.message)
    } finally {
      setAdding(false)
    }
  }

  async function onDelete() {
    setDeleteError('')
    setDeleting(true)
    try {
      await deleteAdministrator(selected.user_id)
      setSelected(null)
      reload()
    } catch (error) {
      if (error.status === 404) {
        setSelected(null)
        reload()
      } else {
        setDeleteError(error.status === 400 ? 'Нельзя убрать себя из администраторов.' : error.message)
      }
    } finally {
      setDeleting(false)
    }
  }

  const busy = !admins || adding || deleting || Boolean(selected)

  return (
    <section className="admin-page">
      <h1 className="admin-title">Администраторы</h1>
      <form className="admin-users-form" onSubmit={onAdd}>
        <label htmlFor="admin-user-id">ID пользователя ТПУ</label>
        <input id="admin-user-id" inputMode="numeric" value={userId} required disabled={busy}
          aria-describedby={addError ? 'admin-add-error' : undefined}
          onChange={(event) => {
            setUserId(event.target.value)
            setAddError('')
          }}
        />
        <button type="submit" className="btn btn--green" disabled={busy}>
          {adding ? 'Добавляем…' : 'Добавить администратора'}
        </button>
      </form>
      {addError && <p id="admin-add-error" className="admin-users-error" role="alert">{addError}</p>}

      {loadError ? (
        <div className="admin-state" role="alert">
          <p>Не удалось загрузить список. {loadError}</p>
          <button type="button" className="btn btn--outline" onClick={reload}>Повторить</button>
        </div>
      ) : !admins ? (
        <p className="admin-state" role="status">Загружаем список…</p>
      ) : admins.length === 0 ? (
        <p className="admin-state">Администраторов пока нет</p>
      ) : (
        <ul className="admin-users-list">
          {admins.map((admin) => (
            <li key={admin.user_id ?? `login:${admin.username}`}>
              <span>
                {admin.username && <strong>{admin.username}</strong>}
                {admin.user_id && <span>ID {admin.user_id}</span>}
              </span>
              {admin.configured ? (
                <span>Из конфигурации</span>
              ) : (
                <button type="button" className="btn btn--danger" disabled={busy}
                  aria-label={`Удалить администратора с ID ${admin.user_id}`}
                  onClick={() => {
                    setDeleteError('')
                    setSelected(admin)
                  }}
                >
                  Удалить
                </button>
              )}
            </li>
          ))}
        </ul>
      )}

      <ConfirmDialog
        open={Boolean(selected)}
        title="Удалить администратора?"
        message={`Пользователь с ID ${selected?.user_id} потеряет доступ к админ-панели.`}
        loading={deleting}
        error={deleteError}
        onCancel={() => setSelected(null)}
        onConfirm={onDelete}
      />
    </section>
  )
}

export default AdminUsersPage
