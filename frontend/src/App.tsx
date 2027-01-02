import { Account } from './account/Account'
import { Lobby } from './Lobby'
import { useRef, useState } from 'react'
import {
  Shuffle, Cake, BookOpen, Bomb, ChevronRight, Drama, GalleryVerticalEnd, MessagesSquare,
  Ruler, Speech, UsersRound, VenetianMask, X,
} from 'lucide-react'
import { Button, List, Screen } from './ui/Controls'
import { Glasses } from './Glasses'
import modes from './content/modalita.json'
import styles from './App.module.css'

const icons = {
  copione: Shuffle,
  eta: Cake,
  classico: GalleryVerticalEnd,
  stima: Ruler,
  bomba: Bomb,
  impostore: VenetianMask,
  bugiardo: MessagesSquare,
  storia: Speech,
  bluff: Drama,
}

type Mode = (typeof modes)[number]

export function App() {
  const dialog = useRef<HTMLDialogElement>(null)
  const [selected, setSelected] = useState<Mode | null>(null)

  function showRules(mode: Mode | null) {
    setSelected(mode)
    dialog.current?.showModal()
  }

  return (
    <Screen actions={<Account />}>
      <main className={styles.page}>
        <header className={styles.hero}>
          <h1>Chi beve?</h1>
          <Glasses />
          <p className={styles.players}><UsersRound aria-hidden size={21} /> 3–10 giocatori</p>
          <Button className={styles.guide} onClick={() => showRules(null)}>
            <BookOpen aria-hidden /> Come si gioca
          </Button>
        </header>
        <Lobby />
        <section className={styles.catalog} aria-labelledby="modalita">
          <h2 id="modalita">Le modalità</h2>
          <List className={styles.list}>
            {modes.map(mode => {
              const Icon = icons[mode.id as keyof typeof icons] ?? BookOpen
              return (
                <li key={mode.id}>
                  <Button variant="surface" className={styles.mode} data-mode={mode.id} onClick={() => showRules(mode)}>
                    <Icon aria-hidden size={28} />
                    <span>{mode.title} <small>{mode.subtitle}</small></span>
                    <ChevronRight aria-hidden />
                  </Button>
                </li>
              )
            })}
          </List>
        </section>
        <dialog ref={dialog} className={styles.sheet} data-mode={selected?.id} aria-labelledby="rules-title">
          <button className={styles.close} aria-label="Chiudi" onClick={() => dialog.current?.close()}>
            <X aria-hidden />
          </button>
          <h2 id="rules-title">{selected?.title ?? 'Come si gioca'}</h2>
          {selected ? <p>{selected.rules}</p> : (
            <>
              <p><strong>Riunite da 3 a 10 amici.</strong> Usate un telefono a testa oppure passatevi lo stesso telefono.</p>
              <p><strong>Scegliete le modalità.</strong> Le modalità si alternano in ordine di selezione. Chi gioca a punti vince se ne accumula meno.</p>
              <p><strong>Salta quando vuoi.</strong> Ogni 15 turni c’è una pausa acqua per tutti.</p>
            </>
          )}
        </dialog>
      </main>
    </Screen>
  )
}
