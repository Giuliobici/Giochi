import { useEffect, useState, type ReactNode } from 'react'
import { Eye, EyeOff, Fingerprint } from 'lucide-react'
import s from './Lobby.module.css'

export function SecretCard({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false)
  useEffect(() => {
    const cover = () => setOpen(false)
    document.addEventListener('visibilitychange', cover)
    window.addEventListener('blur', cover)
    return () => {
      document.removeEventListener('visibilitychange', cover)
      window.removeEventListener('blur', cover)
    }
  }, [])
  return <button className={s.flip} type="button" aria-expanded={open} onClick={() => setOpen(!open)}>
    <span key={String(open)}>
      {open ? <>{children}<small><EyeOff size={17} /> Copri la carta</small></> :
        <><Fingerprint size={52} /><strong>Solo per te</strong><small><Eye size={17} /> Gira la carta</small></>}
    </span>
  </button>
}
