import { useEffect } from 'react'

function ConfirmDialog({ open, title, message, confirmLabel = 'Удалить', loading = false, error = '', onConfirm, onCancel }) {
  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !loading) onCancel()
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => document.removeEventListener('keydown', handleKeyDown)
  }, [open, loading, onCancel])

  if (!open) return null

  return (
    <div className="confirm-overlay" onMouseDown={(event) => {
      if (event.target === event.currentTarget && !loading) onCancel()
    }}>
      <section className="confirm-dialog" role="alertdialog" aria-modal="true" aria-labelledby="confirm-dialog-title" aria-describedby="confirm-dialog-message">
        <div className="confirm-dialog__icon" aria-hidden="true">!</div>
        <h2 className="confirm-dialog__title" id="confirm-dialog-title">{title}</h2>
        <p className="confirm-dialog__message" id="confirm-dialog-message">{message}</p>
        {error && <p className="confirm-dialog__error" role="alert">{error}</p>}
        <div className="confirm-dialog__actions">
          <button type="button" className="btn btn--outline" onClick={onCancel} disabled={loading}>Отмена</button>
          <button type="button" className="btn btn--danger" onClick={onConfirm} disabled={loading}>
            {loading ? 'Удаляем…' : confirmLabel}
          </button>
        </div>
      </section>
    </div>
  )
}

export default ConfirmDialog
