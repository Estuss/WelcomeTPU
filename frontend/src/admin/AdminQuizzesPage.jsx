import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { deleteQuiz, getAdminQuizzes } from '../api/quizzes'
import ConfirmDialog from './ConfirmDialog'
import { formatDateTime } from './format'

export default function AdminQuizzesPage() {
  const [state, setState] = useState(null)
  const [attempt, setAttempt] = useState(0)
  const [selected, setSelected] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const [deleteError, setDeleteError] = useState('')

  useEffect(() => {
    let active = true
    getAdminQuizzes().then(
      (quizzes) => {
        if (active) setState({ quizzes: [...quizzes].sort((a, b) => Date.parse(b.updated_at) - Date.parse(a.updated_at)) })
      },
      (error) => { if (active) setState({ error: error.message }) },
    )
    return () => { active = false }
  }, [attempt])

  function reload() {
    setState(null)
    setAttempt((value) => value + 1)
  }

  async function remove() {
    if (!selected || deleting) return
    setDeleting(true)
    setDeleteError('')
    try {
      await deleteQuiz(selected.id)
      setSelected(null)
      reload()
    } catch (error) {
      if (error.status === 404) {
        setSelected(null)
        reload()
      } else {
        setDeleteError(error.message)
      }
    } finally {
      setDeleting(false)
    }
  }

  return (
    <section className="admin-page">
      <div className="admin-quiz-heading">
        <h1 className="admin-title">Опросники</h1>
        <Link className="btn btn--green" to="/admin/quizzes/new">Создать опросник</Link>
      </div>
      {!state && <p className="admin-state" role="status">Загружаем опросники…</p>}
      {state?.error && (
        <div className="admin-state">
          <p role="alert">Не удалось загрузить опросники. {state.error}</p>
          <button type="button" className="btn btn--outline" onClick={reload}>Повторить</button>
        </div>
      )}
      {state?.quizzes?.length === 0 && <p className="admin-state">Опросников пока нет.</p>}
      {state?.quizzes?.length > 0 && (
        <ul className="admin-quizzes">
          {state.quizzes.map((quiz) => (
            <li key={quiz.id}>
              <div>
                <h2>{quiz.title}</h2>
                {quiz.updated_at && <time dateTime={quiz.updated_at}>{formatDateTime(quiz.updated_at)}</time>}
              </div>
              <div className="admin-quiz-actions">
                <Link className="btn btn--outline" to={`/admin/quizzes/${quiz.id}`}>Редактировать</Link>
                <button type="button" className="btn btn--danger" onClick={() => {
                  setDeleteError('')
                  setSelected(quiz)
                }}>Удалить</button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <ConfirmDialog open={Boolean(selected)} title="Удалить опросник?"
        message={`Опросник «${selected?.title ?? ''}» исчезнет из списка для абитуриентов.`}
        loading={deleting} error={deleteError}
        onCancel={() => setSelected(null)} onConfirm={remove} />
    </section>
  )
}
