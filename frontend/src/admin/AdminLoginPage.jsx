import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import AdminHeader from './AdminHeader'
import { ArrowRight } from '../components/Icons'
import { getLoginUrl } from '../api/admin'
import './admin.css'

const forbiddenMessage = 'У этого аккаунта ТПУ нет доступа к админ-панели.'

function AdminLoginPage() {
  const [params] = useSearchParams()
  const [requestError, setRequestError] = useState('')
  const reason = params.get('error')
  const callbackError = reason === 'forbidden' ? forbiddenMessage
    : reason === 'invalid_state' ? 'Не удалось подтвердить попытку входа. Начните вход заново.' : ''
  const [loading, setLoading] = useState(false)

  // Просим у бэкенда адрес oauth.tpu.ru и уходим на него
  const onLogin = async () => {
    setLoading(true)
    setRequestError('')
    try {
      window.location.href = await getLoginUrl()
    } catch (e) {
      setRequestError(e.status === 403 ? forbiddenMessage : e.message)
      setLoading(false)
    }
  }

  const error = requestError || (!loading && callbackError)
  return (
    <div className="admin">
      <AdminHeader>
        <a className="btn btn--outline btn--header" href="/">На основной сайт</a>
      </AdminHeader>
      <main className="login">
        <h1 className="login__title">Авторизация</h1>
        <p className="login__text">Войдите с помощью корпоративной почты ТПУ</p>
        <button className="login__btn" onClick={onLogin} disabled={loading}>
          <span>Войти через аккаунт ТПУ (OAuth)</span>
          <ArrowRight size={20} />
        </button>
        {error && <p className="login__error" role="alert">{error}</p>}
      </main>
    </div>
  )
}

export default AdminLoginPage
