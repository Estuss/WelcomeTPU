import { useEffect, useState } from 'react'
import { Outlet, Route, Routes, useMatch } from 'react-router-dom'
import Header from './components/Header'
import { getSchool } from './api/schools'
import HomePage from './pages/HomePage'
import CardsPage from './pages/CardsPage'
import CategoryPage from './pages/CategoryPage'
import AnnouncementsPage from './pages/AnnouncementsPage'
import NotFoundPage from './pages/NotFoundPage'
import { QuizListPage, QuizPage } from './pages/QuizPages'
import AdminLayout from './admin/AdminLayout'
import AdminLoginPage from './admin/AdminLoginPage'
import AdminCardsPage from './admin/AdminCardsPage'
import AdminUsersPage from './admin/AdminUsersPage'
import AdminCardFormPage from './admin/AdminCardFormPage'
import AdminQuizzesPage from './admin/AdminQuizzesPage'
import AdminQuizFormPage from './admin/AdminQuizFormPage'

// Обычный сайт: шапка Welcome TPU и страница внутри
function SiteLayout() {
  const schoolPage = useMatch('/school/:schoolId')
  const schoolCards = useMatch('/cards/:schoolId')
  const schoolId = schoolPage?.params.schoolId ?? schoolCards?.params.schoolId
  const [schoolResult, setSchoolResult] = useState(null)
  const [attempt, setAttempt] = useState(0)
  const current = schoolResult?.id === schoolId && schoolResult?.attempt === attempt ? schoolResult : null
  const school = current?.school ?? null
  const schoolError = current?.error ?? ''

  useEffect(() => {
    if (!schoolId) return
    let active = true
    getSchool(schoolId).then(
      (data) => { if (active) setSchoolResult({ id: schoolId, attempt, school: data }) },
      (error) => { if (active) setSchoolResult({ id: schoolId, attempt, error: error.message }) },
    )
    return () => { active = false }
  }, [schoolId, attempt])

  return (
    <div className="app">
      <Header school={school} />
      <main className="main">
        <Outlet context={{ school, schoolError, schoolLoading: Boolean(schoolId && !current), retrySchool: () => setAttempt((n) => n + 1) }} />
      </main>
    </div>
  )
}

function App() {
  return (
    <Routes>
      <Route path="/admin/login" element={<AdminLoginPage />} />
      <Route path="/admin" element={<AdminLayout />}>
        <Route index element={<AdminCardsPage />} />
        <Route path="admins" element={<AdminUsersPage />} />
        <Route path="quizzes" element={<AdminQuizzesPage />} />
        <Route path="quizzes/new" element={<AdminQuizFormPage />} />
        <Route path="quizzes/:id" element={<AdminQuizFormPage />} />
        <Route path="cards/new" element={<AdminCardFormPage />} />
        <Route path="cards/:id" element={<AdminCardFormPage />} />
      </Route>

      <Route element={<SiteLayout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/tpu" element={<CategoryPage key="tpu" />} />
        <Route path="/school/:schoolId" element={<CategoryPage key="school" />} />
        <Route path="/cards" element={<CardsPage />} />
        <Route path="/cards/:schoolId" element={<CardsPage />} />
        <Route path="/announcements" element={<AnnouncementsPage />} />
        <Route path="/quizzes" element={<QuizListPage />} />
        <Route path="/quizzes/:id" element={<QuizPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export default App
