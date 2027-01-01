import { readFileSync } from 'node:fs'
import { expect, it } from 'vitest'
import modes from '../content/modalita.json'

function tokens(theme) {
  const root = readFileSync('src/themes/' + theme + '.css', 'utf8').split('}')[0]
  return Array.from(root.matchAll(/(--[\w-]+):/g), m => m[1]).sort()
}

it('provides all tokens and a color for every mode in both themes', () => {
  const festa = tokens('festa')
  expect(festa).toEqual(tokens('notte'))
  for (const mode of modes) expect(festa).toContain('--mode-' + mode.id)
})
