import DesktopPreview from '../admin/DesktopPreview'
import PreviewSheet from '../admin/PreviewSheet'
import { useRef, useState } from 'react'
import { EditorContent, useEditor } from '@tiptap/react'
import StarterKit from '@tiptap/starter-kit'
import Image from '@tiptap/extension-image'
import { NodeSelection } from '@tiptap/pm/state'
import { imageUrl, readDocument, webUrl } from './model'

const Picture = Image.extend({
  addAttributes() {
    return {
      src: { default: null }, alt: { default: '' }, title: { default: null },
      width: { default: 100 }, align: { default: 'center' },
    }
  },
  parseHTML() { return [{ tag: 'img[src]', getAttrs: el => imageUrl(el.getAttribute('src')) ? {} : false }] },
  renderHTML({ node }) {
    const { src, alt, width, align } = node.attrs
    return ['img', { src, alt, style: 'width:' + width + '%', 'data-align': align }]
  },
})
const extensions = [StarterKit.configure({
  heading: { levels: [1, 2, 3] }, code: false, codeBlock: false, horizontalRule: false,
  link: { openOnClick: false, autolink: false, isAllowedUri: webUrl },
}), Picture]

function movePicture(editor, direction) {
  const { selection, tr } = editor.state
  if (!(selection instanceof NodeSelection) || selection.node.type.name !== 'image') return
  const neighbor = direction < 0 ? selection.$from.nodeBefore : selection.$to.nodeAfter
  if (!neighbor) return
  const position = selection.from + direction * neighbor.nodeSize
  tr.deleteSelection().insert(position, selection.node)
  editor.view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, position)))
  editor.view.focus()
}

export default function CustomEditor({ payload, onChange, files, card, disabled, validationError }) {
  const [initial] = useState(() => readDocument(payload, files))
  const [mode, setMode] = useState('edit')
  const [input, setInput] = useState('')
  const [kind, setKind] = useState('')
  const [error, setError] = useState('')
  const picker = useRef(null)
  const editor = useEditor({
    content: initial || undefined, extensions, shouldRerenderOnTransaction: true,
    onUpdate: ({ editor: current }) => onChange(JSON.stringify(current.getJSON())),
    editorProps: { attributes: { 'aria-label': 'Содержимое карточки', role: 'textbox', 'aria-required': 'true', 'aria-invalid': String(Boolean(validationError)), 'aria-describedby': validationError ? 'custom-content-error' : '' } },
  })
  if (!initial) return <p role="alert">Формат сохранённой карточки не поддерживается. Исходные данные сохранены.</p>
  if (!editor) return null
  const button = (label, action, face, active, inactive) => <button key={label} type="button" title={label} aria-label={label}
    aria-pressed={active} disabled={disabled || inactive} onMouseDown={e => e.preventDefault()} onClick={action}>{face || label}</button>
  const tool = (label, command, mark, face) => button(label, () => editor.chain().focus()[command]().run(), face, editor.isActive(mark))
  function insertUrl() {
    if (!webUrl(input.trim())) { setError('Введите полный адрес http:// или https://'); return }
    const url = input.trim()
    const chain = editor.chain().focus()
    if (kind === 'image') chain.setImage({ src: url }).run()
    else if (editor.state.selection.empty && !editor.isActive('link')) chain.insertContent({ type: 'text', text: url, marks: [{ type: 'link', attrs: { href: url } }] }).run()
    else chain.extendMarkRange('link').setLink({ href: url }).run()
    setKind(''); setError('')
  }
  function openInput(type) {
    setKind(type); setInput(type === 'link' ? editor.getAttributes('link').href || '' : ''); setError('')
  }
  function addFile(file) {
    if (!file) return
    if (!['image/jpeg','image/png','image/webp'].includes(file.type) || file.size > 10 * 1024 * 1024) {
      setError('Выберите PNG, JPG или WebP до 10 МБ'); return
    }
    const src = URL.createObjectURL(file)
    files.set(src, { file })
    editor.chain().focus().setImage({ src, alt: file.name }).run()
    setKind(''); setError('')
  }
  const image = editor.isActive('image') && editor.getAttributes('image')
  return <section className={validationError ? "custom-editor custom-editor--invalid" : "custom-editor"}>
    <div className="custom-head"><h2 className="field__label">Содержимое карточки<span className="field__req"> *</span></h2><div className="custom-tabs">
      {button('Редактор', () => setMode('edit'), 'Редактор', mode === 'edit')}
      {button('Десктоп', () => setMode('desktop'), 'Десктоп', mode === 'desktop')}
      {button('Телефон', () => setMode('mobile'), 'Телефон', mode === 'mobile')}
    </div></div>
    {mode !== 'edit' && (
      <div className="preview-fullscreen">
        {mode === 'desktop' && <DesktopPreview card={card} files={files} disabled={disabled} />}
      </div>
    )}
    {mode === 'edit' ? <div className="custom-paper">
      <div className="custom-tools" role="toolbar" aria-label="Форматирование">
        <select aria-label="Стиль абзаца" value={editor.getAttributes('heading').level || 0} onChange={e => {
          const level = Number(e.target.value)
          if (level) editor.chain().focus().setHeading({ level }).run()
          else editor.chain().focus().setParagraph().run()
        }}><option value="0">Абзац</option>{[1,2,3].map(n => <option key={n} value={n}>Заголовок {n}</option>)}</select>
        {tool('Жирный','toggleBold','bold',<b>Ж</b>)}{tool('Курсив','toggleItalic','italic',<i>К</i>)}
        {tool('Подчёркнутый','toggleUnderline','underline',<u>Ч</u>)}{tool('Зачёркнутый','toggleStrike','strike',<s>З</s>)}
        {tool('Маркированный список','toggleBulletList','bulletList','• Список')}{tool('Нумерованный список','toggleOrderedList','orderedList','1. Список')}
        {tool('Цитата','toggleBlockquote','blockquote','❝')}{button('Ссылка',() => openInput('link'))}
        {button('Фото по URL',() => openInput('image'))}<button type="button" onClick={() => picker.current?.click()}>Загрузить фото</button>
        {button('Отменить действие',() => editor.chain().focus().undo().run(),'↶',undefined,!editor.can().undo())}
        {button('Повторить действие',() => editor.chain().focus().redo().run(),'↷',undefined,!editor.can().redo())}
      </div>
      <input hidden ref={picker} type="file" accept="image/png,image/jpeg,image/webp" onChange={e => { addFile(e.target.files[0]); e.target.value = '' }} />
      {kind && <div className="custom-tools"><input aria-label="Адрес" value={input} placeholder="https://…" onChange={e => setInput(e.target.value)}
        onKeyDown={e => { if (e.key === 'Enter') { e.preventDefault(); insertUrl() } }} />
        {button('Вставить',insertUrl)}{button('Закрыть',() => { setKind(''); setError('') })}</div>}
      {image && <div className="custom-tools">
        <label>Ширина <input type="range" min="10" max="100" value={image.width} onChange={e => editor.commands.updateAttributes('image',{width:Number(e.target.value)})} /> {image.width}%</label>
        {Object.entries({left:'Слева',center:'По центру',right:'Справа'}).map(([align,label]) => button(label,() => editor.commands.updateAttributes('image',{align}),label,image.align === align))}
        {button('Выше',() => movePicture(editor,-1))}{button('Ниже',() => movePicture(editor,1))}
      </div>}
      {error && <p role="alert">{error}</p>}
      <EditorContent editor={editor} className="custom-doc custom-input" />
    </div> : <PreviewSheet mobile={mode === 'mobile'} card={card} files={files} />}
    {validationError && <div id="custom-content-error" className="field__error" role="alert">{validationError}</div>}
  </section>
}
