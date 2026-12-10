import { useMemo, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import Pagination from './Pagination'
import { deleteCard, getAdminCards, getCardTypes, updateCard } from '../api/admin'
import { getSchools } from '../api/schools'
import { TYPE_NAMES, shortDate } from './format'
import ConfirmDialog from './ConfirmDialog'

function ChevronDown() {
  return (
    <svg className="field__chevron" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 9l7 7 7-7" />
    </svg>
  )
}

function SearchIcon() {
  return (
    <svg className="search__icon" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <circle cx="11" cy="11" r="7" />
      <path d="M20 20l-4-4" />
    </svg>
  )
}

function SortIcon() {
  return (
    <svg className="field__lead" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <path d="M4 7h16M7 12h10M10 17h4" />
    </svg>
  )
}

function VisibilityIcon({ visible }) {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {visible ? (
        <>
          <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z" />
          <circle cx="12" cy="12" r="3" />
        </>
      ) : (
        <path d="M10.6 5.1A11 11 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-3 3.8M6.5 6.5A18 18 0 0 0 2 12s3.5 7 10 7a11 11 0 0 0 5.5-1.5M9.9 9.9a3 3 0 0 0 4.2 4.2M3 3l18 18" />
      )}
    </svg>
  )
}

function publicationBody(card, publishedAt) {
  const body = {
    type: card.type,
    school_id: card.school_id,
    title: card.title,
    content: card.content,
    content_format: card.content_format,
    published_at: publishedAt,
    image_ids: (card.images ?? []).map((image) => image.id),
    sources: (card.sources ?? []).map(({ title, url }) => ({ title, url })),
  }
  if (card.event_details) body.eventDetails = card.event_details
  if (card.statistic_details) body.statisticDetails = card.statistic_details
  if (card.person_details) {
    body.person_details = {
      full_name: card.person_details.full_name,
      photo_asset_id: card.person_details.photo?.id ?? null,
      bio: card.person_details.bio,
      achievements: card.person_details.achievements,
    }
  }
  if (card.media_details) {
    body.media_details = {
      media_type: card.media_details.media_type,
      asset_id: card.media_details.asset?.id ?? null,
      external_url: card.media_details.external_url,
      caption: card.media_details.caption,
      description: card.media_details.description,
      source: card.media_details.source,
    }
  }
  if (card.qr_details) body.qr_details = card.qr_details
  if (card.custom_details) body.custom_details = card.custom_details
  return body
}

const SORTS = [
  { value: 'created_at,desc', label: 'Дата добавления: позже' },
  { value: 'created_at,asc', label: 'Дата добавления: раньше' },
  { value: 'updated_at,desc', label: 'Дата обновления: позже' },
  { value: 'updated_at,asc', label: 'Дата обновления: раньше' },
]

function AdminCardsPage() {
  const [schools, setSchools] = useState([])
  const [typeOptions, setTypeOptions] = useState(Object.entries(TYPE_NAMES).map(([code, label]) => ({ code, label })))
  const [data, setData] = useState(null) // страница от сервера
  const [error, setError] = useState('')
  const [page, setPage] = useState(0)
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [type, setType] = useState('')
  const [schoolId, setSchoolId] = useState('')
  const [published, setPublished] = useState('') // '' | 'true' | 'false'
  const [sort, setSort] = useState(SORTS[0].value)
  const [cardToDelete, setCardToDelete] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const [changingVisibilityId, setChangingVisibilityId] = useState(null)
  const [visibilityError, setVisibilityError] = useState('')

  // школы нужны для бейджей и фильтра
  useEffect(() => {
    getSchools().then(setSchools).catch(() => {})
    getCardTypes().then((items) => {
      if (Array.isArray(items)) setTypeOptions(items.map(({ code, label }) => ({ code, label: TYPE_NAMES[code] || label || code })))
    }).catch(() => {})
  }, [])

  // поиск запускается, когда человек перестал печатать
  useEffect(() => {
    const t = setTimeout(() => {
      setSearch(searchInput.trim())
      setPage(0)
    }, 400)
    return () => clearTimeout(t)
  }, [searchInput])

  const [revision, setRevision] = useState(0)
  const request = useMemo(() => ({ page, search, type, schoolId, published, sort }),
    [page, search, type, schoolId, published, sort])
  const [result, setResult] = useState(null)
  const status = result?.request === request && result.revision === revision ? result.status : 'loading'
  const reload = () => setRevision((n) => n + 1)

  useEffect(() => {
    let active = true
    getAdminCards(request)
      .then((res) => {
        if (!active) return
        setData(res)
        setResult({ request, revision, status: 'ready' })
      })
      .catch((e) => {
        if (!active) return
        setError(e.message)
        setResult({ request, revision, status: 'error' })
      })
    return () => { active = false }
  }, [request, revision])

  const onDelete = async () => {
    if (!cardToDelete) return
    setDeleting(true)
    try {
      await deleteCard(cardToDelete.id)
      setCardToDelete(null)
      // если удалили последнюю на странице, возвращаемся назад
      if (data.content.length === 1 && page > 0) setPage(page - 1)
      else reload()
    } catch (e) {
      window.alert(`Не удалось удалить: ${e.message}`)
    } finally {
      setDeleting(false)
    }
  }

  const toggleVisibility = async (card) => {
    if (changingVisibilityId !== null) return
    const publishedAt = card.published_at ? null : new Date().toISOString()
    setChangingVisibilityId(card.id)
    setVisibilityError('')
    try {
      await updateCard(card.id, publicationBody(card, publishedAt))
      reload()
    } catch (e) {
      const action = publishedAt ? 'опубликовать' : 'скрыть'
      setVisibilityError(`Не удалось ${action} карточку «${card.title}»: ${e.message}`)
    } finally {
      setChangingVisibilityId(null)
    }
  }

  const badgeFor = (card) => {
    if (card.school_id == null) return { text: 'ТПУ', color: '#0ee48c' }
    const s = schools.find((x) => x.id === card.school_id)
    return s ? { text: s.shortName, color: s.color } : { text: 'ИШ', color: '#3b7499' }
  }

  const cards = data?.content ?? []

  return (
    <div className="admin-page">
      <h1 className="admin-title">Управление карточками</h1>

      <Link to="/admin/cards/new" className="btn btn--green btn--create-mobile">Создать карточку</Link>

      <div className="filters">
        <label className="search">
          <SearchIcon />
          <input
            type="search"
            placeholder="Поиск"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
        </label>
        <div className="filters__selects">
          <div className="field__select">
            <select value={type} onChange={(e) => { setType(e.target.value); setPage(0) }} aria-label="Тип карточек">
              <option value="">Все типы карточек</option>
              {typeOptions.map(({ code, label }) => (
                <option key={code} value={code}>{label}</option>
              ))}
            </select>
            <ChevronDown />
          </div>
          <div className="field__select">
            <select value={schoolId} onChange={(e) => { setSchoolId(e.target.value); setPage(0) }} aria-label="Школа">
              <option value="">Все школы</option>
              {schools.map((s) => (
                <option key={s.id} value={s.id}>{s.shortName} — {s.name}</option>
              ))}
            </select>
            <ChevronDown />
          </div>
          <div className="field__select">
            <select value={published} onChange={(e) => { setPublished(e.target.value); setPage(0) }} aria-label="Статус">
              <option value="">Статус</option>
              <option value="true">Опубликованные</option>
              <option value="false">Не опубликованные</option>
            </select>
            <ChevronDown />
          </div>
          <div className="field__select field__select--sort">
            <SortIcon />
            <select value={sort} onChange={(e) => { setSort(e.target.value); setPage(0) }} aria-label="Сортировка">
              {SORTS.map((o) => (
                <option key={o.value} value={o.value}>{o.label}</option>
              ))}
            </select>
          </div>
          <Link to="/admin/cards/new" className="btn btn--green btn--create-desktop">Создать карточку</Link>
        </div>
      </div>

      {visibilityError && <p className="notice notice--error" role="alert">{visibilityError}</p>}
      {status === 'loading' && !data && <div className="admin-state">Загружаем карточки…</div>}
      {status === 'error' && (
        <div className="admin-state">
          <p>Не удалось загрузить карточки. {error}</p>
          <button className="btn btn--outline" onClick={reload}>Попробовать ещё раз</button>
        </div>
      )}
      {status !== 'error' && data && cards.length === 0 && <div className="admin-state">Карточек не найдено</div>}

      {status !== 'error' && cards.length > 0 && (
        <div className={`cards-grid${status === 'loading' ? ' cards-grid--loading' : ''}`}>
          {cards.map((card) => {
            const badge = badgeFor(card)
            const visible = Boolean(card.published_at)
            const visibilityLabel = visible ? 'Скрыть карточку' : 'Опубликовать карточку'
            return (
              <article className="acard" key={card.id}>
                <div className="acard__top">
                  <span className="acard__badge" style={{ background: badge.color }}>{badge.text}</span>
                  <span className="acard__type">{typeOptions.find((item) => item.code === card.type)?.label || TYPE_NAMES[card.type] || card.type}</span>
                  <span className="acard__date">{shortDate(card.published_at || card.created_at)}</span>
                  <button
                    type="button"
                    className={`acard__visibility${visible ? ' acard__visibility--visible' : ''}`}
                    aria-label={`${visibilityLabel} «${card.title}»`}
                    title={visibilityLabel}
                    disabled={changingVisibilityId !== null || status === 'loading'}
                    onClick={() => toggleVisibility(card)}
                  >
                    <VisibilityIcon visible={visible} />
                  </button>
                </div>
                <h2 className="acard__title">{card.title}</h2>
                <p className="acard__text">{card.content}</p>
                <div className="acard__actions">
                  <Link to={`/admin/cards/${card.id}`} state={{ card }} className="btn btn--outline">Редактировать</Link>
                  <button className="btn btn--danger" disabled={changingVisibilityId === card.id} onClick={() => setCardToDelete(card)}>Удалить</button>
                </div>
              </article>
            )
          })}
        </div>
      )}

      <Pagination page={page} totalPages={data?.totalPages ?? 0} onChange={setPage} />
      <ConfirmDialog
        open={Boolean(cardToDelete)}
        title="Подтвердите удаление карточки"
        message={cardToDelete ? `Карточка «${cardToDelete.title}» будет удалена без возможности восстановления.` : ''}
        loading={deleting}
        onCancel={() => setCardToDelete(null)}
        onConfirm={onDelete}
      />
    </div>
  )
}

export default AdminCardsPage
