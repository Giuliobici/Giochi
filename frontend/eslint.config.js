import js from '@eslint/js'
import tseslint from 'typescript-eslint'

export default [
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    files: ['src/**/*.tsx'],
    rules: {
      'no-restricted-syntax': [
        'error',
        { selector: 'JSXAttribute[name.name="style"]', message: 'Usa i CSS Modules.' },
        { selector: 'JSXAttribute[name.name="dangerouslySetInnerHTML"]', message: 'Rendi il testo con React.' },
        { selector: 'Literal[value=/^(#([0-9a-fA-F]{3,8})$|(rgba?|hsla?|oklch|lab|color)\\()/i]', message: 'Definisci il colore nel tema.' },
        { selector: 'JSXAttribute[name.name=/^(fill|stroke|color)$/] > Literal:not([value=/^(none|currentColor|var\\(--[a-z-]+\\))$/])', message: 'Usa currentColor o una variabile del tema.' },
      ],
    },
  },
]
