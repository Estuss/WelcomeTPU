import { useEffect, useState } from 'react'
import { getCardHistory } from '../api/admin'
import { formatDateTime } from './format'

const ACTIONS = {
  CREATE: 'Создание карточки',
  UPDATE: 'Редактирование',
  PUBLISH: 'Публикация',
  UNPUBLISH: 'Снятие с публикации',
  ATTACH_IMAGE: 'Добавление изображения',
  ATTACH_VIDEO: 'Добавление видео',
  DETACH_IMAGE: 'Удаление изображения',
  DELETE: 'Удаление карточки',
}

const FIELDS = [
  ['Заголовок', 'title'],
  ['Содержимое', 'content', 'content_format', 'custom_details'],
  ['Категория', 'school_id'],
  ['Тип карточки', 'type'],
  ['Дата публикации', 'published_at', 'publish_at'],
  ['Источники', 'sources'],
  ['Изображения', 'images'],
  ['Теги', 'tags'],
  ['Детали карточки', 'event_details', 'statistic_details', 'person_details', 'media_details', 'qr_details'],
]

function HistoryEntries({ cardId }) {
  const [result, setResult] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    getCardHistory(cardId).then(
      (entries) => { if (active) setResult({ entries }) },
      (error) => { if (active) setResult({ error: error.message }) },
    )
    return () => { active = false }
  }, [cardId, attempt])

  if (!result) return <p role="status">Загружаем историю…</p>
  if (result.error) {
    return (
      <>
        <p role="alert">Не удалось загрузить историю. {result.error}</p>
        <button type="button" className="btn btn--outline" onClick={() => {
          setResult(null)
          setAttempt((value) => value + 1)
        }}>Повторить</button>
      </>
    )
  }
  if (!result.entries.length) return <p>Пока нет записей об изменениях.</p>

  return (
    <ol className="card-history__list">
      {result.entries.map((entry, index) => {
        const snapshot = entry.snapshot
        const previous = result.entries[index + 1]?.snapshot
        const changes = snapshot && previous ? FIELDS
          .filter(([, ...keys]) => keys.some((key) => JSON.stringify(snapshot[key]) !== JSON.stringify(previous[key])))
          .map(([label]) => label) : []
        const author = entry.changed_by_username || (entry.changed_by_user_id != null ? `ID ${entry.changed_by_user_id}` : 'Автор неизвестен')
        return (
          <li key={entry.id}>
            <strong>{ACTIONS[entry.action] ?? entry.action}</strong>
            <div className="card-history__meta">
              <time dateTime={entry.created_at}>{formatDateTime(entry.created_at)}</time>
              <span>{author}</span>
            </div>
            {changes.length > 0 && <p className="card-history__changes">{changes.join(', ')}</p>}
            {snapshot && (
              <details className="card-history__snapshot">
                <summary>Состояние карточки</summary>
                <p><strong>{snapshot.title}</strong></p>
                {snapshot.content && <p className="card-history__text">{snapshot.content}</p>}
                {snapshot.publish_at && (
                  <p>Время публикации <time dateTime={snapshot.publish_at}>{formatDateTime(snapshot.publish_at)}</time></p>
                )}
              </details>
            )}
          </li>
        )
      })}
    </ol>
  )
}

export default function CardHistory({ cardId }) {
  const [open, setOpen] = useState(false)
  return (
    <details className="panel card-history" onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary>История изменений</summary>
      {open && <HistoryEntries key={cardId} cardId={cardId} />}
    </details>
  )
}
