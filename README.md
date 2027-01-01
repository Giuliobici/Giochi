# Chi beve?

Party game in italiano per **3–10 amici**. Si gioca in tempo reale, ciascuno dal proprio telefono, oppure passandosi un solo dispositivo.

**Stato del progetto** · Sono disponibili la guida alle sette modalità, i due temi e la gestione dell’account. Lobby e partite sono le prossime tappe.

## Avvio in locale

Servono Docker con Compose v2 e OpenSSL. Dalla radice del progetto, al primo avvio genera una password locale. Conserva lo stesso file `.env` finché usi il volume di sviluppo.

```sh
if [ ! -e .env ]; then
  (umask 077 && sed "s/^DB_PASSWORD=$/DB_PASSWORD=$(openssl rand -hex 32)/" .env.example > .env)
fi
docker compose up --build
```

Apri [Chi beve?](http://localhost:8080/) e verifica lo [stato del servizio](http://localhost:8080/health). Le email di verifica e recupero arrivano nella [casella locale Mailpit](http://localhost:8025/). Per il login usa l’indirizzo con `localhost` e la porta configurata in Compose. Il database è accessibile solo dalla rete interna di Compose.

Per arrestare lo stack usa `docker compose down`. Il volume locale conserva i dati. Le migrazioni numerate sono in `backend/src/main/resources/db/migration/` e Flyway le applica all’avvio. Il servizio legge `PORT` e risponde con HTTP 503 se non riesce a raggiungere il database dopo l’avvio.

## Provare un account

1. Apri **Account → Crea account**. Inserisci un indirizzo di prova come `giocatore@example.invalid` e una password di almeno 15 caratteri.
2. Apri Mailpit, segui il link e conferma l’indirizzo nella pagina del gioco. Il link è valido per un’ora e si può usare una volta sola. Per richiedere un altro link, ripeti la registrazione.
3. Accedi e prova il logout. Con **Password dimenticata?** richiedi il link di recupero, valido per 20 minuti. Il cambio password disconnette tutte le sessioni dell’account.
4. Per eliminare l’account occorre confermare la password. In locale puoi anche eseguire `node e2e/account.mjs` dalla radice con lo stack in funzione. Lo script usa un account temporaneo che viene rimosso alla fine del test.

Il server usa Argon2id e salva solo le impronte dei token di accesso e dei link email. Le sessioni durano sette giorni. Il cookie `__Host-chibeve` è Secure, HttpOnly e SameSite=Lax. Le richieste di modifica richiedono l’origine prevista e il token CSRF. I limiti dei tentativi sono conservati in PostgreSQL. Il browser non conserva password o token in localStorage.

In locale Compose imposta `PUBLIC_ORIGIN` e usa SMTP verso Mailpit. In HTTPS il server usa l’API Resend e richiede `MAIL_FROM` e `RESEND_API_KEY` come variabili di ambiente. Il mittente deve appartenere a un dominio verificato. Il servizio usa `PUBLIC_ORIGIN` oppure `RENDER_EXTERNAL_URL` come origine esatta, senza barra finale. Se la consegna fallisce o il processo si arresta durante l’invio, occorre richiedere un nuovo link.

## Controlli di sviluppo

Usa Java 21, Maven 3.9, Node.js 24 e Docker per Testcontainers.

```sh
mvn -B -f backend/pom.xml verify
cd frontend
npm ci
npm run lint
npm test
npm run build
```

Per modificare solo l’interfaccia, dopo `npm ci` esegui `npm run dev` nella cartella `frontend`. La build Docker riunisce i file compilati da Vite e il server Ktor nello stesso servizio. I font sono distribuiti con l’app.

Le regole di Stylelint ed ESLint vietano i colori diretti nei CSS dei componenti e negli attributi SVG. I temi Festa e Notte si trovano in `frontend/src/themes/`. Il selettore aggiorna `data-theme` e salva solo la preferenza grafica nel browser. Per modificare uno stile basta agire sul suo file CSS. Le schede informative sono in `frontend/src/content/modalita.json`. Le soluzioni e i ruoli delle future partite rimangono sul server.

## Come si giocherà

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

## Architettura prevista

- **Frontend** in React e TypeScript, con CSS Modules e due temi basati su variabili CSS.
- **Backend** in Kotlin con WebSocket. Il server gestisce ruoli, tempi, voti e punteggi. Ogni telefono riceve solo le informazioni che il giocatore può vedere nella fase corrente.
- **PostgreSQL** con migrazioni versionate per account, lobby, giocatori, carte personalizzate e stato delle partite. La partita deve poter riprendere anche dopo una disconnessione o un riavvio del server.
- **Docker** per lo sviluppo locale e il rilascio su Render. Il backend serve anche il frontend sullo stesso dominio.

## Sviluppo e rilasci

Ogni funzionalità ha un branch dedicato e una pull request verso `main`. Il workflow `.github/workflows/ci.yml` esegue lint, test, build e avvio di prova di Docker Compose per ogni PR verso `main`. I rilasci su Render richiedono una conferma separata.

Il primo traguardo giocabile sarà una partita a **Impostore su cinque telefoni**, dall’ingresso via QR alla votazione finale. I test copriranno anche la riconnessione, il passaggio del ruolo di host, il riavvio del server e la riservatezza delle informazioni di ogni giocatore.
