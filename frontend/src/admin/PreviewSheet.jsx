import '../custom/custom.css'

export default function PreviewSheet({ mobile, label, title, children }) {
  return (
    <div className="custom-preview">
      <article className={mobile ? 'custom-sheet custom-phone' : 'custom-sheet'}>
        <div className="category-kicker">{label}</div>
        <h2>{title || 'Без заголовка'}</h2>
        {children}
      </article>
    </div>
  )
}
