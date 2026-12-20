import { apiDelete, apiGet, apiPost, apiPut } from './client'

export const getQuizzes = () => apiGet('/quizzes')
export const getQuiz = (id) => apiGet(`/quizzes/${encodeURIComponent(id)}`)
export const submitQuiz = (id, answers) => apiPost(`/quizzes/${encodeURIComponent(id)}/submit`, { answers })

export const getAdminQuizzes = () => apiGet('/admin/quizzes')
export const createQuiz = (body) => apiPost('/admin/quizzes', body)
export const updateQuiz = (id, body) => apiPut(`/admin/quizzes/${encodeURIComponent(id)}`, body)
export const deleteQuiz = (id) => apiDelete(`/admin/quizzes/${encodeURIComponent(id)}`)
