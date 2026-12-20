import { useEffect, useMemo, useRef, useState } from 'react'

const WEEKDAYS = ['пн', 'вт', 'ср', 'чт', 'пт', 'сб', 'вс']
const MONTHS = Array.from({ length: 12 }, (_, month) =>
  new Intl.DateTimeFormat('ru-RU', { month: 'long' }).format(new Date(2024, month, 1)),
)

function parseDate(value) {
  if (!value) return null
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day)
}

function toIsoDate(date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function formatDate(date) {
  return new Intl.DateTimeFormat('ru-RU', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(date)
}

function CalendarDatePicker({ id, value, onChange, hasError = false, describedBy }) {
  const [open, setOpen] = useState(false)
  const [view, setView] = useState(() => parseDate(value) || new Date())
  const rootRef = useRef(null)
  const selected = parseDate(value)
  const year = view.getFullYear()
  const month = view.getMonth()

  const [today, setToday] = useState(() => new Date())
  const toggleCalendar = () => {
    if (!open) {
      setToday(new Date())
      if (selected) setView(selected)
    }
    setOpen(!open)
  }

  useEffect(() => {
    if (!open) return undefined

    const onPointerDown = (event) => {
      if (!rootRef.current?.contains(event.target)) setOpen(false)
    }
    const onKeyDown = (event) => {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  const days = useMemo(() => {
    const firstOfMonth = new Date(year, month, 1)
    const offset = (firstOfMonth.getDay() + 6) % 7
    const count = new Date(year, month + 1, 0).getDate()
    const cells = Math.ceil((offset + count) / 7) * 7
    return Array.from({ length: cells }, (_, index) => new Date(year, month, index - offset + 1))
  }, [year, month])

  const shiftMonth = (amount) => setView(new Date(year, month + amount, 1))
  const years = Array.from({ length: 101 }, (_, index) => today.getFullYear() - 50 + index)

  return (
    <div className={`date-picker${hasError ? ' date-picker--error' : ''}`} ref={rootRef}>
      <button
        id={id}
        type="button"
        className={`date-picker__trigger${value ? '' : ' date-picker__trigger--empty'}`}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-invalid={hasError || undefined}
        aria-describedby={describedBy}
        onClick={toggleCalendar}
      >
        <span>{selected ? formatDate(selected) : 'ДД.ММ.ГГГГ'}</span>
        <svg className="date-picker__icon" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <rect x="3.5" y="5" width="17" height="16" rx="2" />
          <path d="M7.5 3v4M16.5 3v4M3.5 9.5h17" />
        </svg>
      </button>

      {open && (
        <div className="date-picker__popover" role="dialog" aria-label="Выбор даты">
          <div className="date-picker__header">
            <button type="button" className="date-picker__nav" onClick={() => shiftMonth(-1)} aria-label="Предыдущий месяц">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="m14.5 5-7 7 7 7" /></svg>
            </button>
            <div className="date-picker__period">
              <select
                aria-label="Месяц"
                value={month}
                onChange={(event) => setView(new Date(year, Number(event.target.value), 1))}
              >
                {MONTHS.map((name, index) => <option key={name} value={index}>{name}</option>)}
              </select>
              <select
                aria-label="Год"
                value={year}
                onChange={(event) => setView(new Date(Number(event.target.value), month, 1))}
              >
                {years.map((item) => <option key={item} value={item}>{item} г.</option>)}
              </select>
            </div>
            <button type="button" className="date-picker__nav" onClick={() => shiftMonth(1)} aria-label="Следующий месяц">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="m9.5 5 7 7-7 7" /></svg>
            </button>
          </div>

          <div className="date-picker__weekdays" aria-hidden="true">
            {WEEKDAYS.map((day) => <span key={day}>{day}</span>)}
          </div>

          <div className="date-picker__days">
            {days.map((day) => {
              const iso = toIsoDate(day)
              const isSelected = iso === value
              const isToday = iso === toIsoDate(today)
              const isCurrentMonth = day.getMonth() === month
              const weekend = day.getDay() === 0 || day.getDay() === 6
              return (
                <button
                  key={iso}
                  type="button"
                  className={[
                    'date-picker__day',
                    !isCurrentMonth && 'date-picker__day--outside',
                    weekend && 'date-picker__day--weekend',
                    isToday && 'date-picker__day--today',
                    isSelected && 'date-picker__day--selected',
                  ].filter(Boolean).join(' ')}
                  aria-label={new Intl.DateTimeFormat('ru-RU', { dateStyle: 'long' }).format(day)}
                  aria-pressed={isSelected}
                  onClick={() => {
                    onChange(iso)
                    setView(day)
                    setOpen(false)
                  }}
                >
                  {day.getDate()}
                </button>
              )
            })}
          </div>

          <div className="date-picker__footer">
            <button type="button" className="date-picker__clear" onClick={() => { onChange(''); setOpen(false) }}>
              Очистить
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

export default CalendarDatePicker
