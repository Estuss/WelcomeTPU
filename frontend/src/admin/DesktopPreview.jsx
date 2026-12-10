import { useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import PreviewSheet from './PreviewSheet'

export default function DesktopPreview({ card, files, disabled, onOpen }) {
  const dialog = useRef(null)
  const [open, setOpen] = useState(false)

  function show() {
    onOpen?.()
    dialog.current.showModal()
    setOpen(true)
  }

  function closeOnBackdrop(event) {
    if (event.target !== event.currentTarget) return
    const { left, right, top, bottom } = event.currentTarget.getBoundingClientRect()
    if (event.clientX < left || event.clientX > right || event.clientY < top || event.clientY > bottom) {
      event.currentTarget.close()
    }
  }

  return <>
    <button type="button" aria-haspopup="dialog" disabled={disabled} onClick={show}>Десктоп</button>
    {createPortal(
      <dialog ref={dialog} className={'desktop-preview' + (card.type === 'EVENT' ? ' desktop-preview--event' : '')}
        aria-label="Предпросмотр на десктопе" onClick={closeOnBackdrop} onClose={event => { if (event.target === event.currentTarget) setOpen(false) }}>
        <header className="desktop-preview__header">
          <span>Предпросмотр на десктопе</span>
          <button type="button" aria-label="Закрыть предпросмотр" onClick={() => dialog.current.close()}>×</button>
        </header>
        {open && <PreviewSheet card={card} files={files} />}
      </dialog>, document.body)}
  </>
}
