import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { createQuiz, getAdminQuizzes, updateQuiz } from '../api/quizzes'
import { getSchools } from '../api/schools'
import { ArrowLeft } from '../components/Icons'

const listPath = '/admin/quizzes'
let nextId = 0
const makeId = () => `${Date.now().toString(36)}-${++nextId}`
const newOption = () => ({ id: makeId(), text: '', scores: [] })
const newQuestion = () => ({ id: makeId(), text: '', options: [newOption(), newOption()] })

function toForm(quiz) {
  return {
    title: quiz?.title ?? '',
    questions: quiz ? quiz.payload.questions.map((question) => ({
      ...question,
      options: question.options.map((option) => ({
        ...option,
        scores: Object.entries(option.scores).map(([schoolId, points]) => ({
          id: makeId(), schoolId, points: String(points),
        })),
      })),
    })) : [newQuestion()],
  }
}

export default function AdminQuizFormPage() {
  const { id } = useParams()
  return <AdminQuizLoader key={id ?? 'new'} id={id} />
}

function AdminQuizLoader({ id }) {
  const [state, setState] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    Promise.all([getSchools(), id ? getAdminQuizzes() : Promise.resolve([])]).then(
      ([schools, quizzes]) => {
        if (active) setState({ schools, quiz: quizzes.find((quiz) => String(quiz.id) === id) })
      },
      (error) => { if (active) setState({ error: error.message }) },
    )
    return () => { active = false }
  }, [id, attempt])

  return (
    <div className="admin-page">
      <div className="admin-title-row">
        <Link to={listPath} className="btn btn--outline admin-title-row__back" aria-label="Назад к списку опросников">
          <ArrowLeft size={20} />
        </Link>
        <h1 className="admin-title">{id ? 'Редактирование опросника' : 'Новый опросник'}</h1>
      </div>
      {!state && <p className="admin-state" role="status">Загружаем данные…</p>}
      {state?.error && (
        <div className="admin-state">
          <p role="alert">Не удалось загрузить данные. {state.error}</p>
          <button type="button" className="btn btn--outline" onClick={() => {
            setState(null)
            setAttempt((value) => value + 1)
          }}>Повторить</button>
        </div>
      )}
      {state?.schools && id && !state.quiz && <p className="admin-state" role="status">Опросник не найден.</p>}
      {state?.schools && (!id || state.quiz) && <QuizForm quiz={state.quiz} schools={state.schools} />}
    </div>
  )
}

function QuizForm({ quiz, schools }) {
  const navigate = useNavigate()
  const [form, setForm] = useState(() => toForm(quiz))
  const [expanded, setExpanded] = useState(() => new Set())
  const [focusId, setFocusId] = useState(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  const changeQuestions = (change) => {
    setForm((current) => ({ ...current, questions: change(current.questions) }))
  }

  const changeQuestion = (id, change) => {
    changeQuestions((questions) => questions.map((question) => question.id === id ? change(question) : question))
  }

  function revealQuestion(id) {
    setExpanded((current) => new Set(current).add(id))
    setFocusId(id)
  }

  function toggleQuestion(id) {
    setFocusId(null)
    setExpanded((current) => {
      const next = new Set(current)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  function removeQuestion(id) {
    changeQuestions((items) => items.filter((item) => item.id !== id))
    setExpanded((current) => {
      const next = new Set(current)
      next.delete(id)
      return next
    })
  }

  async function onSave(event) {
    event.preventDefault()
    if (saving) return
    const title = form.title.trim()
    if (!title) {
      setError('Введите название опросника.')
      return
    }

    for (const [index, question] of form.questions.entries()) {
      if (!question.text.trim() || question.options.some((option) => !option.text.trim())) {
        setError(`Заполните текст вопроса ${index + 1} и его варианты ответа.`)
        revealQuestion(question.id)
        return
      }
      if (question.options.some(({ scores }) => scores.some(({ schoolId, points }) =>
        !schools.some((school) => String(school.id) === schoolId) || !/^-?\d+$/.test(points) || !Number.isSafeInteger(Number(points))
      ))) {
        setError(`В вопросе ${index + 1} проверьте школы и укажите целые баллы.`)
        revealQuestion(question.id)
        return
      }
    }

    const questions = form.questions.map((question) => ({
      ...question,
      text: question.text.trim(),
      options: question.options.map((option) => ({
        ...option,
        text: option.text.trim(),
        scores: Object.fromEntries(option.scores.map(({ schoolId, points }) => [schoolId, Number(points)])),
      })),
    }))
    const body = { title, payload: { ...quiz?.payload, questions } }
    setError('')
    setSaving(true)
    try {
      if (quiz) await updateQuiz(quiz.id, body)
      else await createQuiz(body)
      navigate(listPath)
    } catch (failure) {
      setError(failure.status === 404 ? 'Опросник уже удалён.' : `Не удалось сохранить опросник. ${failure.message}`)
      setSaving(false)
    }
  }

  return (
    <form className="admin-quiz-form" onSubmit={onSave} noValidate>
      <fieldset disabled={saving} className="admin-quiz-editor">
        <section className="panel">
          <div className="field admin-quiz-field">
            <label className="field__label" htmlFor="quiz-title">Название опросника</label>
            <input id="quiz-title" required maxLength={255} value={form.title}
              onChange={(event) => setForm((current) => ({ ...current, title: event.target.value }))} />
          </div>
        </section>
        {form.questions.map((question, index) => (
          <QuestionFields key={question.id} index={index} question={question} schools={schools}
            open={expanded.has(question.id)} focusText={focusId === question.id}
            toggle={() => toggleQuestion(question.id)}
            change={(update) => changeQuestion(question.id, update)}
            remove={form.questions.length > 1 ? () => removeQuestion(question.id) : null} />
        ))}
        <button type="button" className="btn btn--outline admin-quiz-add"
          onClick={() => {
            const question = newQuestion()
            changeQuestions((items) => [...items, question])
            revealQuestion(question.id)
          }}>Добавить вопрос</button>
      </fieldset>
      {error && <p role="alert" className="notice notice--error">{error}</p>}
      <div className="admin-quiz-actions">
        <button type="submit" className="btn btn--green" disabled={saving}>{saving ? 'Сохраняем…' : 'Сохранить опросник'}</button>
        <Link className="btn btn--outline" to={listPath}>Отмена</Link>
      </div>
    </form>
  )
}

function QuestionFields({ index, question, schools, open, focusText, toggle, change, remove }) {
  const sectionId = useId()
  const textId = `${sectionId}-text`
  const inputRef = useRef(null)
  const changeOptions = (update) => change((current) => ({ ...current, options: update(current.options) }))

  useEffect(() => {
    if (open && focusText) inputRef.current?.focus()
  }, [open, focusText])

  return (
    <section className="panel admin-quiz-question">
      <h2 className="panel__title admin-quiz-question__heading">
        <button type="button" className="admin-quiz-question__toggle" aria-expanded={open} aria-controls={sectionId} onClick={toggle}>
          <span>Вопрос {index + 1}</span>
          {question.text.trim() && <span className="admin-quiz-question__preview">{question.text.trim()}</span>}
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor"
            strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="m6 9 6 6 6-6" />
          </svg>
        </button>
      </h2>
      <div className="admin-quiz-question__body" id={sectionId} hidden={!open}>
        {open && (
          <>
            <div className="field">
              <label className="field__label" htmlFor={textId}>Текст вопроса</label>
              <input id={textId} ref={inputRef} required value={question.text}
                onChange={(event) => change((current) => ({ ...current, text: event.target.value }))} />
            </div>
            {question.options.map((option, optionIndex) => (
              <OptionFields key={option.id} index={optionIndex} questionId={question.id} option={option} schools={schools}
                change={(update) => changeOptions((items) => items.map((item) => item.id === option.id ? update(item) : item))}
                remove={question.options.length > 1 ? () => changeOptions((items) => items.filter((item) => item.id !== option.id)) : null} />
            ))}
            <div className="admin-quiz-actions">
              <button type="button" className="btn btn--outline" onClick={() => {
                const option = newOption()
                changeOptions((items) => [...items, option])
              }}>Добавить вариант</button>
              {remove && <button type="button" className="btn btn--danger" onClick={remove}>Удалить вопрос</button>}
            </div>
          </>
        )}
      </div>
    </section>
  )
}

function OptionFields({ questionId, index, option, schools, change, remove }) {
  const textId = `option-${questionId}-${option.id}`
  const assigned = new Set(option.scores.map(({ schoolId }) => schoolId))
  const changeScores = (update) => change((current) => ({ ...current, scores: update(current.scores) }))
  const changeScore = (id, fields) => changeScores((items) => items.map((score) => score.id === id ? { ...score, ...fields } : score))

  function addSchool() {
    const score = { id: makeId(), schoolId: '', points: '' }
    changeScores((items) => [...items, score])
  }

  return (
    <section className="admin-quiz-option">
      <div className="admin-quiz-heading">
        <h3>Вариант {index + 1}</h3>
        {remove && <button type="button" className="btn btn--danger" onClick={remove}>Удалить вариант</button>}
      </div>
      <div className="field">
        <label className="field__label" htmlFor={textId}>Текст ответа</label>
        <input id={textId} required value={option.text}
          onChange={(event) => change((current) => ({ ...current, text: event.target.value }))} />
      </div>
      {option.scores.map((score) => (
        <div className="admin-quiz-score" key={score.id}>
          <label className="field">
            <span className="field__label">Школа</span>
            <select required value={score.schoolId} onChange={(event) => changeScore(score.id, { schoolId: event.target.value })}>
              <option value="">Выберите школу</option>
              {score.schoolId && !schools.some((school) => String(school.id) === score.schoolId)
                && <option value={score.schoolId}>Школа с ID {score.schoolId} недоступна</option>}
              {schools.filter((school) => String(school.id) === score.schoolId || !assigned.has(String(school.id)))
                .map((school) => <option value={String(school.id)} key={school.id}>{school.name}</option>)}
            </select>
          </label>
          <label className="field">
            <span className="field__label">Баллы</span>
            <input type="number" step="1" required value={score.points}
              onChange={(event) => changeScore(score.id, { points: event.target.value })} />
          </label>
          <button type="button" className="btn btn--outline"
            onClick={() => changeScores((items) => items.filter((item) => item.id !== score.id))}>Убрать школу</button>
        </div>
      ))}
      <button type="button" className="btn btn--outline" onClick={addSchool}
        disabled={assigned.has('') || !schools.some((school) => !assigned.has(String(school.id)))}>Добавить баллы школе</button>
    </section>
  )
}
