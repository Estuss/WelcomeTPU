import { useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import PreviewSheet from './PreviewSheet'

export default function DesktopPreview({ card, files, disabled }) {
  const dialog = useRef(null)
  const [open, setOpen] = useState(false)

  function show() {
    dialog.current.showModal()
    setOpen(true)
  }

  return <>
    <button type="button" className="btn btn--outline desktop-preview__expand" aria-haspopup="dialog" disabled={disabled} onClick={show}>
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5" />
      </svg>
      На весь экран
    </button>
    {createPortal(
      <dialog ref={dialog} className="desktop-preview"
        aria-label="Предпросмотр на десктопе" onClose={event => { if (event.target === event.currentTarget) setOpen(false) }}>
        <header className="desktop-preview__header">
          <span>Предпросмотр на десктопе</span>
          <button type="button" aria-label="Закрыть предпросмотр" onClick={() => dialog.current.close()}>×</button>
        </header>
        {open && <PreviewSheet card={card} files={files} />}
      </dialog>, document.body)}
  </>
}
