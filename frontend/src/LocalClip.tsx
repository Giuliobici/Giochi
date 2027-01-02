import { useEffect, useRef, useState } from 'react'
import { Play, Square } from 'lucide-react'
import { Button, Field } from './ui/Controls'
import styles from './Lobby.module.css'

export function LocalClip({ intensity }: { intensity: string }) {
  const seconds = intensity === 'intense' ? 3 : intensity === 'medium' ? 6 : 10
  const audio = useRef<HTMLAudioElement>(null)
  const [file, setFile] = useState<File>()
  const [playing, setPlaying] = useState(false)
  const [error, setError] = useState(false)
  const limit = useRef<number | undefined>(undefined)
  useEffect(() => {
    const player = audio.current
    if (!player || !file) return
    const url = URL.createObjectURL(file)
    player.src = url
    return () => {
      window.clearTimeout(limit.current)
      player.pause()
      player.removeAttribute('src')
      URL.revokeObjectURL(url)
    }
  }, [file])

  function stop() {
    window.clearTimeout(limit.current)
    audio.current?.pause()
    setPlaying(false)
  }

  async function listen() {
    const player = audio.current
    if (!player) return
    if (playing) return stop()
    setError(false)
    setPlaying(true)
    try {
      player.currentTime = 0
      await player.play()
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return
      stop()
      setError(true)
    }
  }

  return <div className={styles.clip}>
    <Field type="file" accept="audio/*" label="Brano dal dispositivo" onChange={event => {
      stop()
      setError(false)
      setFile(event.target.files?.[0])
    }}/>
    <audio ref={audio} preload="metadata" onEnded={stop} onPause={stop}
      onPlaying={event => {
        window.clearTimeout(limit.current)
        limit.current = window.setTimeout(stop, Math.max(0, seconds - event.currentTarget.currentTime) * 1000)
      }}/>
    {file && <Button variant="surface" onClick={() => void listen()}>
      {playing ? <><Square size={18}/> Ferma</> : <><Play size={18}/> Ascolta {seconds} secondi</>}
    </Button>}
    {error && <span role="alert">Non riesco a leggere il file. Prova un MP3 o usa un altro lettore.</span>}
    <small>Il file resta qui. Fai ascoltare il brano nella stanza, anche da un altro lettore. Poi scrivi il titolo e apri le risposte.</small>
  </div>
}
