import { createHash, randomBytes } from 'node:crypto'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { homedir } from 'node:os'
import { join } from 'node:path'

const directory = join(homedir(), '.codex')
const media = process.argv[2] === '--media'
const purpose = media ? 'media' : 'drafts'
const path = join(directory, `welcome-tpu-${purpose}.token`)
await mkdir(directory, { recursive: true, mode: 0o700 })
if (media) await mkdir(join(directory, 'welcome-tpu-media'), { recursive: true, mode: 0o700 })
try {
  await writeFile(path, `${randomBytes(32).toString('base64url')}\n`, { flag: 'wx', mode: 0o600 })
} catch (error) {
  if (error.code !== 'EEXIST') throw error
}
const token = (await readFile(path, 'utf8')).trim()
if (!/^[A-Za-z0-9_-]{43}$/.test(token)) throw new Error('Проверьте формат существующего файла токена')

const property = media ? 'auth.codex-media-token-sha256' : 'auth.codex-draft-token-sha256'
console.log(`${property}=${createHash('sha256').update(token).digest('hex')}`)
