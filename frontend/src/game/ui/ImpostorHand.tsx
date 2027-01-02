import { Check, MessageCircle, X } from "lucide-react";
import { nameOf, type Command, type GameView, type LobbySnapshot } from "../../lobby/domain/lobby";
import { Result } from "./Result";
import { SecretCard } from "./SecretCard";

const OUTCOME = { skipped: "Manche saltata", group: "Il gruppo ha vinto!", impostor: "L’impostore ha vinto!" };

/** Impostore is played aloud: the phone holds the secret word and counts the votes. */
export function ImpostorHand({ room, game, busy, command }: { room: LobbySnapshot; game: GameView; busy: boolean; command: Command }) {
  const { players, lobby } = room;
  const impostor = game.role === "impostor";

  if (game.phase === "result") {
    const outcome = game.outcome ?? "skipped";
    const losers = outcome === "skipped" ? [] : players.filter((player) => (player.id === game.impostorId) === (outcome === "group"));
    return (
      <>
        <div className="prompt" aria-live="polite">
          <strong>{OUTCOME[outcome]}</strong>
          {outcome !== "skipped" ? <span>L’impostore era <b>{nameOf(players, game.impostorId)}</b>, la parola <b>{game.word}</b>.</span> : null}
        </div>
        <Result room={room} penalties={losers.map((player) => player.id)} busy={busy} command={command} />
      </>
    );
  }

  return (
    <>
      <SecretCard key={game.phase}>
        <strong>{impostor ? "Sei l’impostore!" : game.word}</strong>
        <span>{impostor ? "Ascolta gli indizi e confonditi nel gruppo." : "Non dirla e non mostrarla."}</span>
      </SecretCard>
      {game.phase === "talk" ? (
        <>
          <p className="with-icon"><MessageCircle aria-hidden /> A voce, una parola a testa per due giri. Comincia {nameOf(players, game.starterId)}.</p>
          {game.hasTalked ? null : (
            <button type="button" className="wide" disabled={busy} onClick={() => command("talked")}>
              <Check aria-hidden /> {lobby.shared ? "Ho visto, passo il telefono" : "Abbiamo finito, si vota"}
            </button>
          )}
          <p className="hint" role="status">{game.talkedCount}/{players.length} {lobby.shared ? "hanno visto la carta" : "pronti a votare"}</p>
        </>
      ) : null}
      {game.phase === "vote" ? (
        <>
          <h2>Chi è l’impostore?</h2>
          {game.hasVoted ? null : (
            <div className="options">
              {players.filter((player) => !player.self).map((player) => (
                <button key={player.id} type="button" className="ghost" disabled={busy} onClick={() => command("vote", { playerId: player.id })}>{player.name}</button>
              ))}
            </div>
          )}
          <p className="hint" role="status">{game.votesCast}/{players.length} voti. {game.hasVoted ? "Il tuo è registrato." : "Il tuo è segreto."}</p>
        </>
      ) : null}
      {game.phase === "guess" ? (
        impostor ? <p role="status">Ti hanno scoperto! Di’ ad alta voce qual è la parola, secondo te: se la indovini vinci lo stesso.</p> : (
          <>
            <h2>Scoperto! Ha indovinato la parola?</h2>
            <p className="hint">L’impostore ha un solo tentativo, a voce.</p>
            <div className="options">
              <button type="button" className="ghost" disabled={busy} onClick={() => command("judge", { correct: true })}><Check aria-hidden /> Sì, l’ha detta</button>
              <button type="button" className="ghost" disabled={busy} onClick={() => command("judge", { correct: false })}><X aria-hidden /> No, ha sbagliato</button>
            </div>
          </>
        )
      ) : null}
    </>
  );
}
