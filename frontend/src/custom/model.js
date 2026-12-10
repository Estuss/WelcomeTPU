export const emptyPayload = JSON.stringify({ type: 'doc', content: [{ type: 'paragraph' }] })

export function webUrl(value) {
  if (typeof value !== 'string' || !/^https?:\/\//i.test(value)) return false
  try { return Boolean(new URL(value).hostname) } catch { return false }
}

export function imageUrl(src, files) {
  return webUrl(src) || (typeof src === 'string' && /^\/assets\/[\w.-]+$/.test(src)) || Boolean(files?.has(src))
}

const blocks = ['paragraph', 'heading', 'blockquote', 'bulletList', 'orderedList', 'image']
const children = {
  doc: blocks, blockquote: blocks, paragraph: ['text', 'hardBreak'], heading: ['text', 'hardBreak'],
  bulletList: ['listItem'], orderedList: ['listItem'], listItem: blocks,
}
const marks = ['bold', 'italic', 'underline', 'strike', 'link']
export function readDocument(payload, files) {
  try {
    const doc = JSON.parse(payload)
    function valid(node) {
      if (!node || typeof node !== 'object') return false
      const attrs = node.attrs || {}
      if (node.type === 'text') return typeof node.text === 'string' && node.text.length > 0 &&
        (node.marks ?? []).every(mark => marks.includes(mark.type) && (mark.type !== 'link' || webUrl(mark.attrs?.href)))
      if (node.type === 'image') return imageUrl(attrs.src, files) &&
        (attrs.width == null || (Number.isInteger(attrs.width) && attrs.width >= 1 && attrs.width <= 100)) &&
        (attrs.align == null || ['left', 'center', 'right'].includes(attrs.align))
      if (node.type === 'hardBreak') return true
      if (node.type === 'heading' && ![1, 2, 3].includes(attrs.level)) return false
      const allowed = children[node.type]
      const content = node.content ?? []
      if (!Array.isArray(allowed) || !Array.isArray(content)) return false
      if (['doc','blockquote','orderedList','bulletList','listItem'].includes(node.type) && !content.length) return false
      if (node.type === 'listItem' && content[0].type !== 'paragraph') return false
      return content.every(child => allowed.includes(child.type) && valid(child))
    }
    return doc?.type === 'doc' && valid(doc) ? doc : null
  } catch { return null }
}

export function documentText(node) {
  return node?.text ?? (node?.content ?? []).map(documentText).join(node?.type === 'paragraph' ? '' : ' ').trim()
}

export function pictureStyle(attrs) {
  return { width: (attrs.width || 100) + '%', marginLeft: attrs.align === 'left' ? 0 : 'auto',
    marginRight: attrs.align === 'right' ? 0 : 'auto' }
}
