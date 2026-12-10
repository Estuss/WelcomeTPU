import { apiGet } from './client'
import resources from '../assets/logos/resources.png'
import businessSymbol from '../assets/logos/business-symbol.svg'

const logos = import.meta.glob('../assets/logos/*-{symbol,wordmark}.svg', {
  eager: true, query: '?url', import: 'default',
})

// [слово в названии, имя файлов логотипа, сокращение, цвет бейджа, сайт школы]
const KNOWN = [
  ['информационных технологий', 'itr', 'ИШИТР', '#3b7499', 'https://itr.tpu.ru/'],
  ['Бизнес', 'business', 'БШ', '#26b6d0', 'https://business.tpu.ru/'],
  ['неразрушающего', 'ndt', 'ИШНКБ', '#1fc5e8', 'https://sndt.tpu.ru/'],
  ['новых производственных', 'npt', 'ИШНПТ', '#17a595', 'https://newtechnology.tpu.ru/'],
  ['природных ресурсов', 'resources', 'ИШПР', '#8cd21a', 'https://earth.tpu.ru/'],
  ['энергетики', 'energy', 'ИШЭ', '#ffb400', 'https://energy.tpu.ru/'],
  ['ядерных', 'nuclear', 'ИЯТШ', '#2b9bff', 'https://atom.tpu.ru/'],
  ['физики', 'physics', 'ИШФВП', '#ef5350', 'https://rsp.tpu.ru/'],
  ['химических', 'chem', 'ИШХБМТ', '#a468d6', 'https://biomed.tpu.ru/'],
  ['Интеллектуальные энергетические', 'ies', 'ИШИЭС', '#3b7499', 'https://engineers.tpu.ru/'],
  ['общественных', 'social', 'ШОН', '#ff9a2e', 'https://base.tpu.ru/'],
]

function findKnown(name) {
  const lowerName = name.toLowerCase()
  return KNOWN.find(([word]) => lowerName.includes(word.toLowerCase()))
}

function toSchool(dto) {
  const known = findKnown(dto.name)
  const slug = known?.[1]
  const fallbackLogo = slug === 'resources' ? resources : dto.icon?.url ?? null
  const isBusiness = slug === 'business'
  const logo = isBusiness ? businessSymbol : logos[`../assets/logos/${slug}-symbol.svg`] ?? fallbackLogo
  return {
    id: dto.id,
    name: dto.name,
    description: dto.short_description,
    siteUrl: known?.[4] ?? dto.official_site_url,
    logo,
    wordmark: isBusiness ? logos['../assets/logos/business-wordmark.svg'] : logos[`../assets/logos/${slug}-wordmark.svg`] ?? logo,
    logoOnDark: false,
    shortName: known?.[2] ?? 'ИШ',
    color: known?.[3] ?? '#3b7499',
  }
}

// GET /api/v1/schools — список школ для главной
export async function getSchools() {
  const page = await apiGet('/schools', { size: 100, sort: 'name,asc' })
  return page.content.map(toSchool)
}

// GET /api/v1/schools/{id}
export async function getSchool(id) {
  return toSchool(await apiGet(`/schools/${id}`))
}
