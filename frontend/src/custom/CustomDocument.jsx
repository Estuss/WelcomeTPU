import { createElement } from 'react'
import { readDocument, pictureStyle } from './model'
import './custom.css'

const tags = { paragraph: 'p', blockquote: 'blockquote', bulletList: 'ul', orderedList: 'ol', listItem: 'li', hardBreak: 'br' }
const marks = { bold: 'strong', italic: 'em', underline: 'u', strike: 's' }

function renderNode(node, index) {
  const attrs = node.attrs || {}
  if (node.type === 'text') return (node.marks || []).reduce((text, mark) => mark.type === 'link'
    ? <a key={index} href={mark.attrs.href} target="_blank" rel="noreferrer">{text}</a>
    : createElement(marks[mark.type], { key: index }, text), node.text)
  if (node.type === 'image') return <img key={index} src={attrs.src} alt={attrs.alt || ''} style={pictureStyle(attrs)} />
  const tag = node.type === 'heading' ? 'h' + attrs.level : tags[node.type]
  return createElement(tag, { key: index, start: tag === 'ol' ? attrs.start : undefined }, node.content?.map(renderNode))
}

export default function CustomDocument({ payload, files }) {
  const doc = readDocument(payload, files)
  return <div className="custom-doc">{doc ? doc.content.map(renderNode) : <p>Формат этой карточки пока не поддерживается.</p>}</div>
}
