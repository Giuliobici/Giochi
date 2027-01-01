# Chi beve?

Party game in italiano per **3–10 amici**. Si gioca in tempo reale, ciascuno dal proprio telefono, oppure passandosi un solo dispositivo.

**Stato del progetto** · In fase di progettazione. Questa prima versione del repository contiene solo la presentazione del gioco.

## Come si gioca

1. L’host accede al proprio account, crea una lobby e condivide il codice, il link o il QR.
2. Gli amici entrano anche senza account, scelgono un nome e indicano quando sono pronti.
3. L’host sceglie modalità e intensità. Con almeno tre giocatori può avviare la partita.

Ognuno sceglie se giocare con o senza alcol. Chi sceglie di giocare senza alcol riceve punti e vede solo istruzioni senza inviti a bere. È sempre possibile saltare una manche e il gioco prevede pause per bere acqua.

## Le sette modalità

| Modalità | Come funziona |
| --- | --- |
| **Classico** | Si pescano carte con i nomi dei giocatori, regole valide per più turni e carte create dal gruppo. |
| **Stima** | Ognuno invia un numero in segreto. Perde chi si allontana di più dalla risposta corretta. |
| **Bomba** | Un tocco passa la bomba a un altro telefono. Nessuno sa quando scadrà il tempo. |
| **Impostore** | Tutti tranne una persona conoscono la parola segreta. Il gruppo vota per scoprire l’impostore. |
| **Chi sta mentendo** | Una persona riceve una domanda diversa. Dopo le risposte, il gruppo vota per individuarla. |
| **Storia vera o balla** | Una persona racconta una storia. Gli altri votano per decidere se è vera o inventata. |
| **Bluff** | Le risposte inventate dai giocatori si mescolano a quella corretta. Ognuno prova a riconoscerla. |

## Tecnologia prevista

- **Frontend** in React e TypeScript, con CSS Modules e due temi basati su variabili CSS.
- **Backend** in Kotlin con WebSocket. Il server gestisce ruoli, tempi, voti e punteggi. Ogni telefono riceve solo le informazioni che il giocatore può vedere nella fase corrente.
- **PostgreSQL** con migrazioni versionate per account, lobby, giocatori, carte personalizzate e stato delle partite. La partita deve poter riprendere anche dopo una disconnessione o un riavvio del server.
- **Docker** per lo sviluppo locale e il rilascio su Render. Il backend serve anche il frontend sullo stesso dominio.

## Sviluppo e rilasci

Ogni funzionalità avrà un branch dedicato e una pull request verso `main`. Su ogni pull request, GitHub Actions eseguirà lint, test e build dell’immagine Docker. I rilasci su Render richiederanno una conferma separata.

Il primo traguardo giocabile sarà una partita a **Impostore su cinque telefoni**, dall’ingresso via QR alla votazione finale. I test copriranno anche la riconnessione, il passaggio del ruolo di host, il riavvio del server e la riservatezza delle informazioni di ogni giocatore.
