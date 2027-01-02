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
    id: "2027-01-02-calici",
    date: "2027-01-02",
    version: "0.29",
    title: "Chi vince, chi beve",
    items: [
      "Al tavolo ci sono le facce: tocca la macchina fotografica e metti la tua foto. La vede solo chi è nella stanza, e si cancella con lei.",
      "A fine manche vedi subito chi ha vinto e, accanto a ogni nome, tanti calici quanti sono i sorsi da bere.",
      "Stima e Guess the Age: vince chi si avvicina di più, gli altri bevono un sorso. Con la risposta esatta gli altri ne bevono due.",
      "Sul tavolo le frecce mostrano il giro, e chi tocca è grande e colorato.",
    ],
  },
  {
    id: "2027-01-02-passi",
    date: "2027-01-02",
    version: "0.28",
    title: "Si parte in quattro passi",
    items: [
      "Una domanda alla volta: un telefono o tanti, chi gioca, a cosa, e via. Senza scorrere.",
      "Con un solo telefono aggiungi i nomi uno dietro l’altro, senza attese. La manche successiva parte subito.",
      "Al tavolo lasci un nome su un altro e si scambiano, lo lasci fra due e si siede lì. Gli altri restano fermi.",
      "I giochi possono uscire nell’ordine in cui li scegli oppure a caso.",
      "Anche a partita iniziata l’organizzatore può far uscire qualcuno, e chiunque può andarsene.",
    ],
  },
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
