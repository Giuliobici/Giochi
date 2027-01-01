import { useId, useState, type ComponentProps, type ReactNode } from 'react'
import { Moon, Sun } from 'lucide-react'
import s from './Controls.module.css'

type ButtonProps = ComponentProps<'button'> & { variant?: 'primary' | 'surface' | 'subtle' }

export function Button({ variant = 'primary', type = 'button', className = '', ...props }: ButtonProps) {
  return <button type={type} className={`${s.button} ${s[variant]} ${className}`} {...props} />
}

type FieldProps = ComponentProps<'input'> & { label: string; error?: string }

export function Field({ label, error, id, ...props }: FieldProps) {
  const fieldId = useId()
  const inputId = id ?? fieldId
  return (
    <div className={s.field}>
      <label htmlFor={inputId}>{label}</label>
      <input {...props} id={inputId} aria-invalid={Boolean(error)} aria-describedby={error ? fieldId + '-error' : props['aria-describedby']} />
      {error && <span id={fieldId + '-error'} role="alert">{error}</span>}
    </div>
  )
}

export function Card({ className = '', ...props }: ComponentProps<'div'>) {
  return <div className={`${s.card} ${className}`} {...props} />
}

export function List({ className = '', ...props }: ComponentProps<'ul'>) {
  return <ul className={`${s.list} ${className}`} {...props} />
}

export function readTheme() {
  try {
    return localStorage.getItem('theme') === 'notte' ? 'notte' : 'festa'
  } catch {
    return 'festa'
  }
}

function ThemeSwitch() {
  const [theme, setTheme] = useState(readTheme)
  function changeTheme() {
    const next = theme === 'festa' ? 'notte' : 'festa'
    document.documentElement.dataset.theme = next
    setTheme(next)
    try {
      localStorage.setItem('theme', next)
    } catch {
      // The preference still applies while storage is disabled.
    }
  }

  return (
    <Button variant="subtle" aria-label="Tema scuro" aria-pressed={theme === 'notte'} onClick={changeTheme}>
      {theme === 'festa' ? <Moon aria-hidden size={19} /> : <Sun aria-hidden size={19} />}
      {theme === 'festa' ? 'Scuro' : 'Chiaro'}
    </Button>
  )
}

export function Screen({ actions, children }: { actions?: ReactNode; children: ReactNode }) {
  return (
    <div className={s.screen}>
      <nav className={s.tools} aria-label="Preferenze">{actions}<ThemeSwitch /></nav>
      {children}
    </div>
  )
}
