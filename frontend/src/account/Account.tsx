import { useRef, useState, type FormEvent } from 'react'
import { UserRound, X } from 'lucide-react'
import { Button, Field } from '../ui/Controls'
import s from './Account.module.css'

const titles = {
  login: 'Accedi',
  register: 'Crea account',
  profile: 'Il tuo account',
  'change-password': 'Cambia password',
  delete: 'Elimina account',
}
type Step = keyof typeof titles
type Session = { username: string; csrf: string }

function errorMessage(status: number, step: Step) {
  switch (status) {
    case 400: return 'Dati non validi. Controlla nome utente e password.'
    case 401: return step === 'login' ? 'Nome utente o password non corretti.' : 'La password attuale non è corretta.'
    case 413: return 'I dati inseriti sono troppo lunghi. Accorcia il testo e riprova.'
    case 403: return 'Sessione scaduta. Chiudi e riapri la finestra.'
    case 409: return step === 'register' ? 'Nome utente già in uso. Scegline un altro.' : 'Sessione già attiva. Riapri la finestra.'
    case 429: return 'Troppi tentativi. Riprova tra 15 minuti.'
    default: return 'Servizio non disponibile. Riprova tra poco.'
  }
}

export function Account() {
  const modal = useRef<HTMLDialogElement>(null)
  const [step, setStep] = useState<Step>('login')
  const [session, setSession] = useState<Session>()
  const [loading, setLoading] = useState(false)
  const [issue, setIssue] = useState<{ field: string; message: string }>()
  const hint = (name: string) => issue?.field === name ? issue.message : undefined
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const pending = useRef(false)

  function switchTo(next: Step, message = '') {
    setStep(next)
    setNotice(message)
    setIssue(undefined)
    setError('')
  }

  async function open() {
    if (pending.current) return
    pending.current = true
    setLoading(true)
    setSession(undefined)
    switchTo('login')
    if (!modal.current?.open) modal.current?.showModal()
    try {
      const result = await fetch('/api/v1/session', { cache: 'no-store' })
      if (!result.ok) return setError(errorMessage(result.status, 'login'))
      const current: Session = await result.json()
      if (!modal.current?.open) return
      setSession(current)
      if (current.username) setStep('profile')
    } catch {
      setError(errorMessage(0, 'login'))
    } finally {
      pending.current = false
      setLoading(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session || pending.current) return
    const action = step === 'profile' ? 'logout' : step
    const form = event.currentTarget
    const fields = Object.fromEntries(new FormData(form))
    setLoading(true)
    pending.current = true
    setIssue(undefined)
    setError('')
    setNotice('')
    try {
      const result = await fetch(action === 'delete' ? '/api/v1/account' : '/api/v1/auth/' + action, {
        method: action === 'delete' ? 'DELETE' : 'POST',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': session.csrf },
        body: JSON.stringify(fields),
      })
      if (!modal.current?.open) return
      if (result.status === 400) {
        const data = await result.json().catch(() => null)
        const input = typeof data?.field === 'string' ? form.elements.namedItem(data.field) : null
        if (input instanceof HTMLInputElement && typeof data.error === 'string') {
          setIssue({ field: input.name, message: data.error })
          input.focus()
          return
        }
      }
      if (!result.ok) return setError(errorMessage(result.status, step))
      if (action === 'login' || action === 'register' || action === 'change-password') {
        setSession(await result.json() as Session)
        switchTo('profile', {
          login: 'Accesso effettuato.',
          register: 'Account creato. Sei già dentro!',
          'change-password': 'Password aggiornata.',
        }[action])
      } else {
        setSession(undefined)
        setNotice(action === 'logout' ? 'Sei uscito.' : 'Account eliminato.')
      }
    } catch {
      setError(errorMessage(0, step))
    } finally {
      pending.current = false
      setLoading(false)
    }
  }

  const registration = step === 'register'
  return (
    <>
      <Button variant="subtle" onClick={() => void open()} disabled={loading}>
        <UserRound aria-hidden size={19} /> Account
      </Button>
      <dialog ref={modal} className={s.sheet} aria-labelledby="account-heading"
        onClose={() => setSession(undefined)}>
        <button className={s.close} aria-label="Chiudi account" onClick={() => modal.current?.close()}><X aria-hidden /></button>
        <h2 id="account-heading">{session ? titles[step] : 'Account'}</h2>
        {notice && <p role="status">{notice}</p>}
        {error && <p role="alert">{error}</p>}
        {loading && !session && <p role="status">Attendi…</p>}
        {session && (
          <form noValidate key={step} onSubmit={submit}>
            {step === 'login' && <p>Per creare una lobby serve un account. Gli ospiti entrano con il nome.</p>}
            {registration && <p>Scegli un nome utente e una password. Non serve un indirizzo email.</p>}
            {step === 'profile' && <p>{session.username}</p>}
            {step === 'delete' && <p>Per eliminare definitivamente l’account e disconnettere tutti i dispositivi, conferma la password.</p>}
            {(step === 'login' || registration) &&
              <Field name="username" error={hint('username')} label="Nome utente" autoComplete="username" autoCapitalize="none" spellCheck={false} />}
            {['login', 'register', 'change-password', 'delete'].includes(step) &&
              <Field name="password" error={hint('password')} label={registration ? 'Password (almeno 15 caratteri)' : step === 'change-password' ? 'Password attuale' : 'Password'}
                type="password" autoComplete={registration ? 'new-password' : 'current-password'} />}
            {step === 'change-password' &&
              <Field name="newPassword" error={hint('newPassword')} label="Nuova password (almeno 15 caratteri)" type="password"
                autoComplete="new-password" />}
            <Button type="submit" disabled={loading}>
              {loading ? 'Attendi…' : step === 'profile' ? 'Esci' : step === 'change-password' ? 'Salva password' : titles[step]}
            </Button>
            {step === 'login' ? (
              <Button variant="surface" disabled={loading} onClick={() => switchTo('register')}>Crea account</Button>
            ) : step === 'profile' ? (
              <>
                <Button variant="surface" disabled={loading} onClick={() => switchTo('change-password')}>Cambia password</Button>
                <button type="button" disabled={loading} onClick={() => switchTo('delete')}>Elimina account</button>
              </>
            ) : (
              <button type="button" disabled={loading} onClick={() => switchTo(registration ? 'login' : 'profile')}>Indietro</button>
            )}
          </form>
        )}
        {!session && !loading && <Button variant="surface" onClick={() => void open()}>Torna all’accesso</Button>}
      </dialog>
    </>
  )
}
