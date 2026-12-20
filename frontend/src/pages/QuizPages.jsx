import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getQuiz, getQuizzes, submitQuiz } from '../api/quizzes'
import { ArrowLeft, ArrowRight } from '../components/Icons'
import './quiz.css'

export function QuizListPage() {
  const [state, setState] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    getQuizzes().then(
      (quizzes) => { if (active) setState({ quizzes }) },
      (error) => { if (active) setState({ error: error.message }) },
    )
    return () => { active = false }
  }, [attempt])

  return (
    <section className="quiz-page">
      <Link className="quiz-back" to="/"><ArrowLeft size={18} /> На главную</Link>
      <h1>Выбрать профессию</h1>
      {!state && <p role="status">Загружаем опросники…</p>}
      {state?.error && (
        <div>
          <p role="alert">Не удалось загрузить опросники. {state.error}</p>
          <button type="button" className="quiz-button" onClick={() => {
            setState(null)
            setAttempt((value) => value + 1)
          }}>Повторить</button>
        </div>
      )}
      {state?.quizzes?.length === 0 && <p>Опросников пока нет.</p>}
      {state?.quizzes?.length > 0 && (
        <>
          <p className="quiz-intro">Ответьте на вопросы, чтобы узнать, какие школы ТПУ подходят вашим интересам.</p>
          <ul className="quiz-catalog">
            {state.quizzes.map((quiz) => (
              <li key={quiz.id}>
                <Link to={`/quizzes/${quiz.id}`}><span>{quiz.title}</span><ArrowRight size={22} /></Link>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}

export function QuizPage() {
  const { id } = useParams()
  return <QuizPageContent key={id} id={id} />
}

function QuizPageContent({ id }) {
  const [state, setState] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    getQuiz(id).then(
      (quiz) => { if (active) setState({ quiz }) },
      (error) => { if (active) setState({ error: error.status === 404 ? 'Опросник не найден.' : error.message, missing: error.status === 404 }) },
    )
    return () => { active = false }
  }, [id, attempt])

  return (
    <section className="quiz-page">
      <Link className="quiz-back" to="/quizzes"><ArrowLeft size={18} /> К опросникам</Link>
      {!state && <p role="status">Загружаем опросник…</p>}
      {state?.error && (
        <div>
          <h1>Опросник</h1>
          <p role="alert">{state.error}</p>
          {!state.missing && <button type="button" className="quiz-button" onClick={() => {
            setState(null)
            setAttempt((value) => value + 1)
          }}>Повторить</button>}
        </div>
      )}
      {state?.quiz && (
        <>
          <h1>{state.quiz.title}</h1>
          {state.quiz.payload.questions.length
            ? <QuizRunner quiz={state.quiz} />
            : <p>В этом опроснике пока нет вопросов.</p>}
        </>
      )}
    </section>
  )
}

function QuizRunner({ quiz }) {
  const questions = quiz.payload.questions
  const [step, setStep] = useState(0)
  const [answers, setAnswers] = useState(() => new Map())
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [results, setResults] = useState(null)
  const heading = useRef(null)
  const question = questions[step]
  const selected = answers.get(question.id)
  const isLast = step === questions.length - 1

  useEffect(() => { heading.current?.focus() }, [step, results])

  async function advance(event) {
    event.preventDefault()
    if (selected === undefined || submitting) return
    if (!isLast) {
      setStep((value) => value + 1)
      return
    }
    setError('')
    setSubmitting(true)
    try {
      const response = await submitQuiz(quiz.id, questions.map(({ id }) => ({
        question_id: id,
        option_id: answers.get(id),
      })))
      setResults(response.results)
    } catch (failure) {
      setError(failure.status === 404 ? 'Этот опросник больше недоступен.' : `Не удалось получить результат. ${failure.message}`)
    } finally {
      setSubmitting(false)
    }
  }

  if (results !== null) {
    return (
      <section className="quiz-panel">
        <h2 tabIndex={-1} ref={heading}>Ваш результат</h2>
        {results.length ? (
          <ol className="quiz-results">
            {results.map((school) => (
              <li key={school.school_id}>
                <Link to={`/school/${school.school_id}`}>{school.name}<ArrowRight size={16} /></Link>
                <span>Баллы: {school.score}</span>
              </li>
            ))}
          </ol>
        ) : <p>По выбранным ответам рейтинг школ не сформировался.</p>}
        <button type="button" className="quiz-button quiz-button--secondary" onClick={() => {
          setAnswers(new Map())
          setStep(0)
          setResults(null)
        }}>Пройти ещё раз</button>
      </section>
    )
  }

  return (
    <form className="quiz-panel" onSubmit={advance}>
      <p className="quiz-progress">Вопрос {step + 1} из {questions.length}</p>
      <progress className="quiz-progress-bar" value={step + 1} max={questions.length} aria-label="Прогресс опросника" />
      <h2 id="quiz-question" tabIndex={-1} ref={heading}>{question.text}</h2>
      <fieldset className="quiz-options" aria-labelledby="quiz-question" disabled={submitting}>
        {question.options.map((option) => (
          <label key={option.id}>
            <input type="radio" name="quiz-answer" checked={selected === option.id}
              onChange={() => {
                setError('')
                setAnswers((current) => new Map(current).set(question.id, option.id))
              }} />
            <span>{option.text}</span>
          </label>
        ))}
      </fieldset>
      {error && <p className="quiz-error" role="alert">{error}</p>}
      <div className="quiz-actions">
        {step > 0 && <button type="button" className="quiz-button quiz-button--secondary" disabled={submitting} onClick={() => {
          setError('')
          setStep((value) => value - 1)
        }}>Назад</button>}
        <button type="submit" className="quiz-button" disabled={selected === undefined || submitting}>
          {submitting ? 'Считаем результат…' : isLast ? 'Получить результат' : 'Далее'}
        </button>
      </div>
    </form>
  )
}
