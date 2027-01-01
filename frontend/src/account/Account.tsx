import { useEffect, useRef, useState, type FormEvent } from 'react'
import { UserRound, X } from 'lucide-react'
import { Button, Field } from '../ui/Controls'
import s from './Account.module.css'

const titles = {
  login: 'Accedi',
  register: 'Crea account',
  verify: 'Conferma email',
  forgot: 'Recupera password',
  reset: 'Nuova password',
  profile: 'Il tuo account',
  delete: 'Elimina account',
}
type Step = keyof typeof titles
type Session = { email: string; csrf: string }

function readLink() {
  const match = /^#(verify|reset)=([\w-]{43})$/.exec(window.location.hash)
  return match && { action: match[1] as 'verify' | 'reset', token: match[2] }
}

function errorMessage(status: number) {
  switch (status) {
    case 400: return 'Dati non validi o link scaduto. Controlla i dati o richiedi un nuovo link.'
    case 401: return 'Accesso non riuscito. Controlla le credenziali e la conferma via email.'
    case 403: return 'Sessione scaduta. Chiudi e riapri la finestra.'
    case 429: return 'Troppi tentativi. Riprova tra 15 minuti.'
    default: return 'Servizio non disponibile. Riprova tra poco.'
  }
}

export function Account() {
  const modal = useRef<HTMLDialogElement>(null)
  const [link, setLink] = useState(readLink)
  const [step, setStep] = useState<Step>(link?.action ?? 'login')
  const [session, setSession] = useState<Session>()
  const [loading, setLoading] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const pending = useRef(false)

  function switchTo(next: Step, message = '') {
    setStep(next)
    setNotice(message)
    setError('')
  }

  async function open(initial?: ReturnType<typeof readLink>) {
    if (pending.current) return
    pending.current = true
    setLoading(true)
    setSession(undefined)
    switchTo(initial?.action ?? 'login')
    if (!modal.current?.open) modal.current?.showModal()
    try {
      const result = await fetch('/api/v1/session', { cache: 'no-store' })
      if (!result.ok) return setError(errorMessage(result.status))
      const current: Session = await result.json()
      if (!modal.current?.open) return
      setSession(current)
      if (!initial && current.email) setStep('profile')
    } catch {
      setError(errorMessage(0))
    } finally {
      pending.current = false
      setLoading(false)
    }
  }

  useEffect(() => {
    const followLink = () => setLink(readLink())
    window.addEventListener('hashchange', followLink)
    return () => window.removeEventListener('hashchange', followLink)
  }, [])

  useEffect(() => {
    if (link) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search)
      void open(link)
    }
  }, [link])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session || pending.current) return
    const action = step === 'profile' ? 'logout' : step
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    if (link && action === link.action) fields.token = link.token
    setLoading(true)
    pending.current = true
    setError('')
    setNotice('')
    try {
      const result = await fetch(action === 'delete' ? '/api/v1/account' : '/api/v1/auth/' + action, {
        method: action === 'delete' ? 'DELETE' : 'POST',
        headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': session.csrf },
        body: JSON.stringify(fields),
      })
      if (!modal.current?.open) return
      if (!result.ok) return setError(errorMessage(result.status))
      setLink(null)
      if (action === 'login') {
        setSession(await result.json())
        switchTo('profile', 'Accesso effettuato.')
      } else if (action === 'logout' || action === 'delete' || action === 'reset') {
        setSession(undefined)
        setNotice({ logout: 'Sei uscito.', delete: 'Account eliminato.', reset: 'Password aggiornata. Accedi con la nuova password.' }[action])
      } else {
        switchTo('login', {
          register: 'Se la registrazione è disponibile, riceverai un link per confermare la tua email. Per richiedere un altro link, ripeti la registrazione.',
          forgot: 'Se l’indirizzo è registrato, riceverai un link per scegliere una nuova password.',
          verify: 'Email confermata. Ora puoi accedere.',
        }[action])
      }
    } catch {
      setError(errorMessage(0))
    } finally {
      pending.current = false
      setLoading(false)
    }
  }

  const newPassword = step === 'register' || step === 'reset'
  return (
    <>
      <Button variant="subtle" onClick={() => void open()} disabled={loading}>
        <UserRound aria-hidden size={19} /> Account
      </Button>
      <dialog ref={modal} className={s.sheet} aria-labelledby="account-heading"
        onClose={() => { setSession(undefined); setLink(null) }}>
        <button className={s.close} aria-label="Chiudi account" onClick={() => modal.current?.close()}><X aria-hidden /></button>
        <h2 id="account-heading">{session ? titles[step] : 'Account'}</h2>
        {notice && <p role="status">{notice}</p>}
        {error && <p role="alert">{error}</p>}
        {loading && !session && <p role="status">Attendi…</p>}
        {session && (
          <form key={step} onSubmit={submit}>
            {step === 'login' && <p>Per creare una lobby serve un account. Gli ospiti entrano con il nome.</p>}
            {step === 'profile' && <p>{session.email}</p>}
            {step === 'verify' && <p>Conferma il tuo indirizzo per completare la registrazione.</p>}
            {step === 'delete' && <p>Per eliminare definitivamente l’account e disconnettere tutti i dispositivi, conferma la password.</p>}
            {['login', 'register', 'forgot'].includes(step) &&
              <Field name="email" label="Email" type="email" autoComplete="email" required maxLength={254} />}
            {['login', 'register', 'reset', 'delete'].includes(step) &&
              <Field name="password" label={newPassword ? 'Password (almeno 15 caratteri)' : 'Password'}
                type="password" autoComplete={newPassword ? 'new-password' : 'current-password'}
                minLength={newPassword ? 15 : 1} maxLength={128} required />}
            <Button type="submit" disabled={loading}>
              {loading ? 'Attendi…' : step === 'profile' ? 'Esci' : step === 'reset' ? 'Salva password' : titles[step]}
            </Button>
            {step === 'login' ? (
              <>
                <Button variant="surface" disabled={loading} onClick={() => switchTo('register')}>Crea account</Button>
                <button type="button" disabled={loading} onClick={() => switchTo('forgot')}>Password dimenticata?</button>
              </>
            ) : step === 'profile' ? (
              <button type="button" disabled={loading} onClick={() => switchTo('delete')}>Elimina account</button>
            ) : (
              <button type="button" disabled={loading} onClick={() => switchTo(step === 'delete' ? 'profile' : 'login')}>Indietro</button>
            )}
          </form>
        )}
        {!session && !loading && <Button variant="surface" onClick={() => void open(link)}>Torna all’accesso</Button>}
      </dialog>
    </>
  )
}
