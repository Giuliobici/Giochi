import { ArrowRight, Check } from "lucide-react";
import { useState } from "react";
import { nameOf, withNames, type Command, type LobbySnapshot, type Panel } from "../../lobby/domain/lobby";
import { LocalClip } from "./LocalClip";
import { Result } from "./Result";
import { SecretCard } from "./SecretCard";

/** Every game but Impostore: the server sends a card and the moves one has. */
export function PanelHand({ room, panel, busy, command }: { room: LobbySnapshot; panel: Panel; busy: boolean; command: Command }) {
  const { lobby, players } = room;
  const [answer, setAnswer] = useState("");
  const label = (text: string) => withNames(players, text);
  const play = (value: string) => command("play", { value, token: panel.token });
  const options = Object.entries(panel.options);
  const dj = lobby.mode === "musica" && panel.input === "Titolo segreto";
  const number = panel.input === "number";

  return (
    <>
      <div className="prompt" aria-live="polite">
        <strong>{label(panel.prompt)}</strong>
        {panel.hint ? <span>{label(panel.hint)}</span> : null}
        {panel.source ? <a href={panel.source} rel="noreferrer" target="_blank">Fonte della risposta</a> : null}
      </div>
      {panel.secret ? <SecretCard><strong>{panel.secret}</strong></SecretCard> : null}
      {!panel.finished && Object.keys(panel.lines).length > 0 ? (
        <ul className="answers">
          {Object.entries(panel.lines).map(([id, line]) => <li key={id}><b>{nameOf(players, id)}</b><span>{line}</span></li>)}
        </ul>
      ) : null}
      {panel.finished ? <Result room={room} penalties={panel.penalties} winners={panel.winners} lines={panel.lines} busy={busy} command={command} /> : (
        <>
          {dj ? <LocalClip intensity={lobby.intensity} /> : null}
          {panel.input ? (
            <form noValidate onSubmit={(event) => { event.preventDefault(); void play(answer.trim()); }}>
              <label htmlFor="answer">{number ? "La tua stima" : panel.input}</label>
              <input id="answer" inputMode={number ? "numeric" : "text"} autoComplete="off" maxLength={120} value={answer} onChange={(event) => setAnswer(event.target.value)} />
              <button type="submit" className="wide" disabled={busy}><Check aria-hidden /> {dj ? "Apri le risposte" : "Conferma"}</button>
            </form>
          ) : null}
          {panel.options.pass ? (
            <button type="button" className="pass" disabled={busy} onClick={() => play("pass")}>{label(panel.options.pass)} <ArrowRight aria-hidden /></button>
          ) : options.length > 0 ? (
            <div className="options">
              {options.map(([key, text]) => <button key={key} type="button" className="ghost" disabled={busy} onClick={() => play(key)}>{label(text)}</button>)}
            </div>
          ) : !panel.input ? <p className="hint" role="status">Attendi gli altri giocatori…</p> : null}
        </>
      )}
    </>
  );
}
