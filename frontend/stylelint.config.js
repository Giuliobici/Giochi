export default {
  rules: {
    'color-no-invalid-hex': true,
    'declaration-block-no-duplicate-properties': true,
    'block-no-empty': true,
    'property-no-unknown': true,
    'color-no-hex': true,
    'color-named': 'never',
    'function-disallowed-list': ['/^(rgb|rgba|hsl|hsla|hwb|lab|lch|oklab|oklch|color)$/i'],
  },
  overrides: [
    {
      files: ['src/themes/*.css'],
      rules: {
        'color-no-hex': null,
        'color-named': null,
        'function-disallowed-list': null,
      },
    },
  ],
}
