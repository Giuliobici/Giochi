// What changed, for the people playing: one entry per merge into main, newest
// first. What they can now do, not how it was built; pure plumbing gets none.
// `version` is the VERSION of the pull request (scripts/bump-version.sh).
// `id` is what the browser remembers as seen: never change it once published.

export interface Release {
  id: string;
  /** "2026-09-30": the day it reached main */
  date: string;
  version?: string;
  title: string;
  items: string[];
}

export const CHANGELOG: Release[] = [
  {
    id: "2027-01-02-tavolo",
    date: "2027-01-02",
    version: "0.27",
    title: "Tutti intorno al tavolo",
    items: [
      "La stanza ha una pagina tutta sua, con i giocatori seduti intorno a un tavolo: vedi chi è pronto, chi è offline e i punti di ognuno.",
      "L’host trascina ognuno dove è seduto davvero: la Bomba e i turni seguono l’ordine del tavolo.",
      "Impostore e Chi sta mentendo? si giocano a voce: niente più da scrivere.",
      "Ogni gioco dice quanto costa perdere, da uno a cinque sorsi di quello che vi va.",
      "Per saltare una manche serve la maggioranza di chi è online.",
      "Nella pagina Aspetto scegli fra otto stili e fra tema chiaro, scuro o automatico.",
      "Account, password e link di invito già condivisi restano validi.",
    ],
  },
];
