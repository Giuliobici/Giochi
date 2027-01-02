// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { Account } from './Account'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

function showAccount() {
  const { container } = render(<Account />)
  const sheet = container.querySelector('dialog') as HTMLDialogElement
  sheet.showModal = () => { sheet.open = true }
  sheet.close = () => { sheet.open = false }
  fireEvent.click(screen.getByRole('button', { name: 'Account' }))
}

const response = (body: object, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

it('registers with username and password and opens the authenticated profile immediately', async () => {
  const http = vi.fn()
    .mockResolvedValueOnce(response({ username: '', csrf: 'anonymous-csrf' }))
    .mockResolvedValueOnce(response({ username: 'marco', csrf: 'member-csrf' }, 201))
  vi.stubGlobal('fetch', http)
  showAccount()
  const sheet = await screen.findByRole('dialog')
  fireEvent.click(await within(sheet).findByRole('button', { name: 'Crea account' }))
  expect(within(sheet).queryByLabelText('Email')).toBeNull()
  fireEvent.change(within(sheet).getByLabelText('Nome utente'), { target: { value: 'marco' } })
  fireEvent.change(within(sheet).getByLabelText('Password (almeno 15 caratteri)'), { target: { value: 'a very long password' } })
  fireEvent.click(within(sheet).getByRole('button', { name: 'Crea account' }))
  expect(await within(sheet).findByText('Account creato. Sei già dentro!')).toBeTruthy()
  expect(within(sheet).getByText('marco')).toBeTruthy()
  expect(http.mock.calls[1][0]).toBe('/api/v1/auth/register')
  expect(JSON.parse(http.mock.calls[1][1].body)).toEqual({ username: 'marco', password: 'a very long password' })
  expect(within(sheet).queryByText('Password dimenticata?')).toBeNull()
})

it('allows changing a password only with the current password and updates the session', async () => {
  const http = vi.fn()
    .mockResolvedValueOnce(response({ username: 'marco', csrf: 'old-csrf' }))
    .mockResolvedValueOnce(response({ username: 'marco', csrf: 'new-csrf' }))
  vi.stubGlobal('fetch', http)
  showAccount()
  const sheet = await screen.findByRole('dialog')
  fireEvent.click(await within(sheet).findByRole('button', { name: 'Cambia password' }))
  fireEvent.change(within(sheet).getByLabelText('Password attuale'), { target: { value: 'old strong password' } })
  fireEvent.change(within(sheet).getByLabelText('Nuova password (almeno 15 caratteri)'), { target: { value: 'new strong password' } })
  fireEvent.click(within(sheet).getByRole('button', { name: 'Salva password' }))
  expect(await within(sheet).findByText('Password aggiornata.')).toBeTruthy()
  expect(http.mock.calls[1][0]).toBe('/api/v1/auth/change-password')
  expect(JSON.parse(http.mock.calls[1][1].body)).toEqual({ password: 'old strong password', newPassword: 'new strong password' })
  expect(http.mock.calls[1][1].headers['X-CSRF-Token']).toBe('old-csrf')
})

it('waits for submission, focuses the field rejected by the server and lets the user retry', async () => {
  const hint = 'Scegli una password da 15 a 128 caratteri.'
  const http = vi.fn()
    .mockResolvedValueOnce(response({ username: '', csrf: 'guest' }))
    .mockResolvedValueOnce(response({ field: 'password', error: hint }, 400))
    .mockResolvedValueOnce(response({ username: 'marco', csrf: 'member' }, 201))
  vi.stubGlobal('fetch', http)
  showAccount()
  const sheet = await screen.findByRole('dialog')
  const create = () => within(sheet).getByRole('button', { name: 'Crea account' })
  fireEvent.click(await within(sheet).findByRole('button', { name: 'Crea account' }))
  const name = within(sheet).getByLabelText('Nome utente') as HTMLInputElement
  const password = within(sheet).getByLabelText('Password (almeno 15 caratteri)') as HTMLInputElement
  fireEvent.change(name, { target: { value: 'marco' } })
  fireEvent.change(password, { target: { value: 'short' } })
  expect(http).toHaveBeenCalledTimes(1)
  fireEvent.click(create())
  const message = await within(sheet).findByText(hint)
  expect(password.getAttribute('aria-describedby')).toBe(message.id)
  expect(document.activeElement).toBe(password)
  expect(name.value).toBe('marco')
  fireEvent.change(password, { target: { value: 'a very long password' } })
  fireEvent.click(create())
  expect(await within(sheet).findByText('Account creato. Sei già dentro!')).toBeTruthy()
  expect(within(sheet).queryByText(hint)).toBeNull()
})
