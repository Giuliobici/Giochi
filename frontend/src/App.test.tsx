// @vitest-environment jsdom
import { afterEach, expect, it } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { App } from './App'
import modes from './content/modalita.json'

afterEach(() => {
  cleanup()
})

it('shows a different guide for every mode and closes the dialog', () => {
  const { container } = render(<App />)
  // jsdom does not implement native dialog actions. Only shim this instance.
  const sheet = container.querySelector('main dialog') as HTMLDialogElement
  sheet.showModal = () => { sheet.open = true }
  sheet.close = () => { sheet.open = false }
  expect(new Set(modes.map(mode => mode.id)).size).toBe(10)
  for (const mode of modes) {
    fireEvent.click(screen.getByRole('button', { name: mode.title + ' ' + mode.subtitle }))
    const dialog = screen.getByRole('dialog', { name: mode.title })
    expect(within(dialog).getByText(mode.rules)).toBeTruthy()
    fireEvent.click(within(dialog).getByRole('button', { name: 'Chiudi' }))
    expect(screen.queryByRole('dialog')).toBeNull()
  }
  fireEvent.click(screen.getByRole('button', { name: 'Come si gioca' }))
  expect(screen.getByText('Salta quando vuoi.')).toBeTruthy()
})
