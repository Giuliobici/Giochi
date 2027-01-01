// @vitest-environment jsdom
import { afterEach, expect, it } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { Card, Field, Screen, readTheme } from './Controls'

afterEach(() => {
  cleanup()
  localStorage.clear()
  document.documentElement.dataset.theme = 'festa'
})

it('only restores a known theme and switches without leaving the screen', () => {
  localStorage.setItem('theme', 'unknown')
  expect(readTheme()).toBe('festa')
  render(<Screen><Card>Contenuto</Card></Screen>)
  const toggle = screen.getByRole('button', { name: 'Tema scuro' })
  for (const theme of ['notte', 'festa']) {
    fireEvent.click(toggle)
    expect(document.documentElement.dataset.theme).toBe(theme)
    expect(readTheme()).toBe(theme)
    expect(screen.getByText('Contenuto')).toBeTruthy()
  }
})

it('links each validation error to its field', () => {
  render(<Field label="Nome" error="Inserisci un nome" />)
  const input = screen.getByRole('textbox', { name: 'Nome' })
  expect(input.getAttribute('aria-describedby')).toBe(screen.getByRole('alert').id)
  expect(input.getAttribute('aria-invalid')).toBe('true')
})

