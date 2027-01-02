# Chi beve?

Party game in italiano per **3–10 amici**. Si gioca in tempo reale, ciascuno dal proprio telefono.

**Stato del progetto** · Undici giochi multiplayer nella stessa lobby. L’organizzatore ha un account e sceglie subito se giocare con **un solo telefono**, che passa di mano, o **ognuno con il suo**. Con un solo telefono la stanza è chiusa agli ospiti e il server invia la carta dopo la conferma del passaggio. È una modalità di fiducia tra amici: chi tiene il dispositivo può dichiarare di essere il prossimo giocatore. Per Bomba il passaggio è immediato.

## Avvio in locale

Servono Docker con Compose v2 e OpenSSL. Dalla radice del progetto, al primo avvio genera una password locale. Conserva lo stesso file `.env` finché usi il volume di sviluppo.

```sh
if [ ! -e .env ]; then
  (umask 077 && sed "s/^DB_PASSWORD=$/DB_PASSWORD=$(openssl rand -hex 32)/" .env.example > .env)
fi
docker compose up --build
```

Apri [Chi beve?](http://localhost:8080/) e verifica lo [stato del servizio](http://localhost:8080/health). Per il login usa l’indirizzo con `localhost` e la porta configurata in Compose. Il database è accessibile solo dalla rete interna di Compose.

Per arrestare lo stack usa `docker compose down`. Il volume locale conserva i dati. Le migrazioni numerate sono in `db/migrations/` (`NNN_descrizione.sql`): il server le applica all’avvio, in ordine, e le registra in `schema_migrations`. Un database migrato da Flyway (fino alla 0.26) viene riconosciuto al primo avvio e non riceve due volte le stesse migrazioni. Il servizio legge `PORT` e risponde con HTTP 503 se non riesce a raggiungere il database dopo l’avvio.

### Configurazione PostgreSQL

Il backend supporta l'unica variabile `DATABASE_URL` (formati `postgresql://` e `postgres://`):

```sh
DATABASE_URL='postgresql://utente:password@host:5432/nome_db?sslmode=require'
```

La porta predefinita è 5432. I caratteri riservati in username e password vanno codificati in percent-encoding, ad esempio `%40` per `@`. I parametri JDBC nella query, come `sslmode`, vengono mantenuti. Se l'URL è valorizzato ha precedenza su tutti i valori `DB_*`; un URL non valido blocca l'avvio senza ripiegare su altre credenziali. Non salvare mai un URL reale nel repository.

In Compose, se `DATABASE_URL` è assente o vuoto, resta valida la configurazione locale `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` e `DB_PASSWORD`. Le credenziali del container PostgreSQL locale continuano a essere lette da `DB_NAME`, `DB_USER` e `DB_PASSWORD`.

#### Neon

In **Connect** disattiva **Connection pooling** e copia la stringa diretta. L'applicazione usa già HikariCP (massimo 5 connessioni) ed esegue le migrazioni sulla stessa sorgente. [Neon consiglia una connessione diretta per le migrazioni](https://neon.com/docs/connect/connection-pooling). Su Render imposta la chiave `DATABASE_URL` con il solo URI su una riga, senza virgolette o prefisso `DATABASE_URL=`. Il Blueprint incluso usa invece il database interno di Render.

```text
postgresql://utente:password@host.example.org:5432/neondb?sslmode=require&channel_binding=require
```

Il backend traduce `channel_binding` e `connect_timeout` nei rispettivi parametri JDBC `channelBinding` e `connectTimeout`. Usa una sola forma per parametro. Il timeout TCP predefinito è 15 secondi e il limite complessivo per ogni login è 30 secondi, per consentire il risveglio del database. A regime l'attesa per una connessione libera nel pool resta di 2 secondi. Se il timeout persiste, controlla lo stato del compute, il DNS e l'accesso alla porta 5432 dall'ambiente del servizio. Non condividere la stringa nei log.

## Provare un account

1. Apri **Account → Crea account**. Scegli un nome utente univoco di 3–24 caratteri (lettere, numeri, punti, trattini e underscore) e una password di almeno 15 caratteri.
2. La registrazione crea subito l’account e ti autentica: non vengono richiesti indirizzi email o conferme.
3. Nel profilo puoi uscire, cambiare password confermando quella attuale (le altre sessioni vengono revocate) oppure eliminare l’account. Non esiste un recupero password via email; conserva le tue credenziali.
4. In locale puoi eseguire `node e2e/account.mjs` dalla radice con lo stack in funzione. Lo script usa un account temporaneo.

Il server salva le password con scrypt e dei token di accesso solo le impronte. Le password create fino alla 0.26 (Argon2id) restano valide e vengono convertite in scrypt al primo accesso. Le sessioni durano sette giorni. Il cookie `__Host-chibeve` è Secure, HttpOnly e SameSite=Lax. Le richieste di modifica richiedono l’origine prevista e il token CSRF. I limiti dei tentativi sono conservati in PostgreSQL. Il browser non conserva password o token in localStorage.

Il servizio usa `PUBLIC_ORIGIN` oppure `RENDER_EXTERNAL_URL` come origine esatta, senza barra finale. Non sono necessari Mailpit, SMTP, Resend, `MAIL_FROM` o `RESEND_API_KEY`.

La migrazione V6 rinomina il precedente identificatore email in nome utente mantenendo ID, password, sessioni e collegamenti alle lobby. Gli account preesistenti accedono con il loro identificatore originale e la stessa password. I link di verifica/recupero pendenti non sono più utilizzabili.

## Controlli di sviluppo

Usa Java 21, Node.js 24 e Docker per Testcontainers. Gradle arriva con il wrapper (`backend/gradlew`).

```sh
cd backend
./gradlew test      # unità, giochi, architettura: senza infrastruttura
./gradlew apiTest   # il server vero contro un PostgreSQL usa e getta (serve Docker)
cd ..
cd frontend
npm ci
npm run typecheck
npm test
npm run build
```

Per modificare solo l’interfaccia, dopo `npm ci` esegui `npm run dev` nella cartella `frontend`. La build Docker riunisce i file compilati da Vite e il server Ktor nello stesso servizio. I font sono distribuiti con l’app.

Ogni pagina è un file `frontend/*.html` con il suo punto di ingresso in `frontend/src/<contesto>/pages/`. I colori vengono solo dai token in `frontend/src/shared/styles/tokens.css`. Gli stili (Festa è quello di base) sono in `frontend/src/appearance/styles/looks/`. La pagina **Aspetto** sceglie stile e tema e salva la preferenza nel browser. Nomi e regole dei giochi sono in `frontend/src/catalogue/domain/modes.json`. Soluzioni e ruoli restano sul server.

## Come si gioca online

1. L’host accede, crea una stanza e risponde a una domanda per schermata: un telefono o tanti, chi gioca, quali giochi, in che ordine e con che intensità.
2. Con **un solo telefono** i nomi restano sul dispositivo finché non si preme Inizia: parte una sola richiesta (`begin`) con nomi, giochi e avvio. La manche successiva parte subito. Con **più telefoni** gli amici entrano con codice, link o QR, scelgono un nome e si dicono pronti.
3. I giochi si alternano nell’ordine in cui sono stati toccati, oppure **a caso**: mai lo stesso due volte di fila, se ce n’è più di uno. Codice, punti e mazzi restano nella stanza.
4. I giocatori sono disposti intorno a un tavolo. In attesa l’host li trascina dove sono seduti davvero: lasciato su qualcuno, i due si scambiano; lasciato fra due persone, si siede lì. Ognuno può mettere una foto: il telefono la riduce a un quadrato di 192 pixel senza i dati della fotocamera. Con più telefoni la riceve il server, la mostra solo a chi è nella stanza e la cancella con il giocatore o con la stanza. Con un solo telefono resta nel browser. Il browser ricorda la propria foto per la volta dopo. Le frecce indicano il giro e chi tocca è in grande. L’ordine vale per tutti, decide i turni e a chi si passa la Bomba. Chi entra dopo si siede in fondo.
5. Ogni gioco mostra quanti sorsi costa perdere, da 1 a 5: dipende dal gioco e dall’intensità. In Stima e Guess the Age vince chi si avvicina di più e tutti gli altri perdono, anche chi non risponde: un sorso, due se qualcuno è esatto. A fine manche si vedono i vincitori e, per ogni giocatore, i calici da bere. Chi perde riceve sempre un solo punto e vince chi ne ha meno.
6. Per saltare una manche serve la metà più uno di chi è online. Il voto si può ritirare. Con un solo telefono basta un tocco. Una manche saltata non vale punti.
7. In qualsiasi momento l’host può far uscire qualcuno toccando il suo nome, e chiunque può andarsene. La manche in corso si annulla senza punti e gli altri continuano.
8. Ogni 15 manche compare un promemoria per una pausa acqua.

Il link di invito contiene solamente il codice lobby. Il QR è generato sul dispositivo. Ricaricando la pagina o riaprendo il link sullo stesso browser, il cookie HttpOnly permette di recuperare la propria identità. Il codice non costituisce una credenziale per leggere gli snapshot degli altri.

### Protocollo lobby v1

- `GET /api/v1/lobbies/{code}` restituisce lo snapshot personale; `/{code}/events` invia snapshot WebSocket v1 con `{protocolVersion,type,version,data}`. La versione cresce con i cambiamenti di stato; la presenza può cambiare alla stessa versione.
- I comandi sono POST JSON, verificano origine, CSRF e appartenenza e richiedono `Idempotency-Key` UUID. Una ricevuta conferma l'esecuzione; un replay restituisce lo snapshot corrente senza riapplicare l'azione. Il comando di uscita rimuove l'identità dalla lobby: un altro tentativo non produce alcun effetto. La creazione e il primo ingresso senza cookie non hanno ancora una chiave idempotente.
- PostgreSQL serializza i comandi e gli accessi alla stessa lobby. Il server avvisa i socket dopo ogni comando confermato. Ogni socket legge la propria vista una volta e si risveglia alla prossima modifica, alla scadenza della fase o dopo 8 secondi di inattività. Il client usa ping/pong (15 secondi) e scade la presenza dopo 45 secondi. Il client usa un watchdog, backoff fino a 15 secondi e polling REST durante le interruzioni. Il ruolo host passa a un membro online dopo la scadenza della presenza; l'host può rimuovere chiunque in ogni momento.
- Le lobby scadono dopo 12 ore di inattività e vengono ripulite ogni minuto. Il motore salva una macchina a stati per lobby in JSONB, aggiorna i punteggi nella stessa transazione e proietta solo i dati pubblici e quelli personali autorizzati. Un'uscita a partita in corso annulla la manche senza punti.

Il test `node e2e/lobby.mjs` usa uno stack Compose **temporaneo**, cinque connessioni WebSocket, join, trasferimento, ready, una manche completa, duplicati concorrenti e riconnessione. Con `RESTART_APP=1` riavvia anche il container app nel mezzo della partita; non eseguirlo contro servizi o database reali.

L’intensità accorcia la durata casuale di Bomba. Le altre nuove modalità hanno un limite di due minuti per fase. Il server controlla la scadenza a ogni lettura o comando, anche dopo un riavvio.

## Le undici modalità

| Modalità | Come funziona |
| --- | --- |
| **Classico** | Si pescano carte con i nomi dei giocatori, regole valide per più turni e carte create dal gruppo. |
| **Stima** | Ognuno invia un numero in segreto. Perde chi si allontana di più dalla risposta corretta. |
| **Bomba** | Un tocco passa la bomba a un altro telefono. Nessuno sa quando scadrà il tempo. |
| **Impostore** | Tutti tranne una persona conoscono la parola segreta. Si gioca a voce: una parola a testa per due giri, poi si vota sul telefono. L’impostore scoperto dice la parola ad alta voce e uno degli altri segna se è giusta. In caso di parità vince l’impostore. |
| **Chi sta mentendo** | Una persona riceve una domanda diversa. Si risponde a voce, tutti insieme. Poi compare la domanda comune e il gruppo vota. |
| **Storia vera o balla** | Una persona racconta una storia. Gli altri votano per decidere se è vera o inventata. |
| **Chi è più propenso a…?** | Voto segreto, anche per sé. Si rivota tra i più votati e, se serve, si cambia domanda tra i finalisti rimasti. Dopo tre votazioni i primi a pari merito prendono un punto ciascuno. Con intensità Intensa tutti devono scegliere 18+ per la variante piccante. Un rifiuto o il timeout mantiene la domanda normale. |
| **Nota lampo** | Il DJ (host a inizio manche) sceglie un file audio locale o un lettore esterno. Il lettore integrato riproduce i primi 10, 6 o 3 secondi in base all’intensità. Tutti ascoltano nella stanza. Il server riceve solo il titolo e le risposte, confrontati ignorando maiuscole, accenti, spazi e punteggiatura. Un punto per errore o assenza. Se nessuno risponde la manche è annullata. |
| **Bluff** | Le risposte inventate dai giocatori si mescolano a quella corretta. Ognuno prova a riconoscerla. |
| **Fuori copione** | Il giocatore selezionato risponde oppure scopre una penitenza. Passare dopo la pesca vale un punto. |
| **Guess the Age** | Si indovinano gli anni compiuti da una celebrità. Tutti i più lontani prendono un punto, salvo risposta esatta. |

### Mazzi e fonti

I mazzi si trovano in `backend/src/main/resources/decks`. La migrazione V7 mantiene le manche di Impostore già avviate e salva la rotazione e gli indici delle carte utilizzate. Aggiungi le nuove carte in fondo al file per conservare gli indici. La V8 salva le regole e fino a 30 carte personalizzate per stanza. In Classico l’host può scrivere una sfida con `@` per inserire un nome. Le regole attivate mostrano la durata residua e si applicano al tavolo.

Stima usa misure arrotondate dalle schede NASA con il collegamento in ogni riga. Guess the Age usa 673 nomi da [Wikidata](https://www.wikidata.org/wiki/Wikidata:Licensing) (CC0), date P569 con precisione del giorno e ID della fonte. Al momento dell’estrazione sono stati esclusi i profili con data di morte registrata. Il server calcola l’età alla pesca nel fuso Europe/Rome. Durante una partita non interroga servizi esterni. Eventuali correzioni o decessi successivi richiedono un aggiornamento del mazzo.

## Architettura · monolite modulare DDD

- **Frontend** in React e TypeScript, una pagina HTML per schermata, diviso negli stessi contesti del server.
- **Backend** in Kotlin/Ktor, diviso in contesti (`identity`, `lobby`, `game`), ognuno con `domain`, `application`, `infrastructure` e `web`. `platform` contiene la tecnologia condivisa. `ArchitectureTest` controlla che i confini siano rispettati.
  - **Lobby**: l’aggregate `Lobby` decide chi può fare cosa (host, pronti, posti, salto) e produce un cambiamento tipizzato, che la persistenza applica.
  - **Game**: un file per gioco in `game/domain/modes`, più `ImpostorRound`. Ogni giocatore riceve solo la propria vista.
  - Lobby, punti, manche e ricevute cambiano nella stessa transazione, sotto il lock della lobby.
  - `CLAUDE.md` descrive cartelle e vincoli nel dettaglio.
- **PostgreSQL** con migrazioni versionate per account, lobby, giocatori, carte personalizzate e stato delle partite. La partita deve poter riprendere anche dopo una disconnessione o un riavvio del server.
- **Docker** per lo sviluppo locale e il rilascio su Render. Il backend serve anche il frontend sullo stesso dominio.

## Sviluppo e rilasci

Ogni funzionalità ha un branch dedicato e una pull request verso `main`. Il workflow `.github/workflows/tests.yml` esegue build delle pagine, test Kotlin, test delle API, avvio di prova di Docker Compose con gli script `e2e/` e, per ogni PR, il controllo della versione. I rilasci su Render richiedono una conferma separata.

### Versioni

Un solo numero per tutta l’app, nel file `VERSION` alla radice. Ogni merge in `main` lo alza: prima della PR esegui `scripts/bump-version.sh` (`major` per una nuova versione maggiore) e fai il commit del file; la CI rifiuta una PR con una versione non superiore a quella di `main`. Il server la espone su `/api/version` e le pagine la confrontano con la propria per proporre di ricaricare. I tag `v0.N.0` delle PR fino alla 0.26 restano nella storia del repository. Il deploy su Render resta manuale.

Il test multiplayer percorre tutte e undici le modalità con cinque client nella stessa stanza. La CI verifica anche il riavvio durante Impostore.

## Render

Il file `render.yaml` descrive un ambiente di prova a Francoforte, con un web service Docker e un database PostgreSQL 17 raggiungibile sulla rete interna. Il servizio legge `PORT` e `RENDER_EXTERNAL_URL` da Render. Il disco del container non conserva dati applicativi. La variabile `DATABASE_URL` è collegata alla proprietà `connectionString` del database, usando l’URL interno di Render. Il Blueprint non contiene chiavi e non viene applicato dalla CI.

### Scelta del piano

Stima mensile in USD su workspace Hobby, prima di imposte, dominio ed eventuali eccedenze. Verifica del listino del 1 gennaio 2027.

| Configurazione | Costo di base | Limite principale |
| --- | ---: | --- |
| Web e PostgreSQL Free | 0 | Database inaccessibile dopo 30 giorni, nessun backup gestito |
| Web Free e PostgreSQL a pagamento da 1 GB | 6,30 | Il servizio può sospendersi |
| Web da 512 MB a pagamento e PostgreSQL da 1 GB | 13,30 | Misurare il consumo della JVM sotto carico prima di aumentare le risorse |

Il servizio Free si sospende dopo 15 minuti senza traffico in ingresso, inclusi i messaggi WebSocket. Il risveglio richiede circa un minuto. Il workspace ha 750 ore gratuite al mese. Allo scadere dei 30 giorni di PostgreSQL Free ci sono altri 14 giorni per passare a pagamento, poi i dati vengono eliminati. Per conservare i dati senza interruzione, esportali o cambia piano prima della scadenza. Su un piano a pagamento imposta esplicitamente `diskSizeGB` a 1 per rispettare questa stima.

Fonti ufficiali · [Render Free](https://render.com/docs/free) · [Prezzi](https://render.com/pricing) · [PostgreSQL](https://render.com/hosting/postgresql) · [Blueprint](https://render.com/docs/blueprint-spec).

### Procedura di rilascio manuale

1. Prima di ogni rilascio confermare commit, piano, eventuali costi e autorizzazione. Attendere la revisione e il merge delle PR in ordine. Il primo collegamento del Blueprint può creare subito risorse e avviare il servizio.
2. Solo dopo l’autorizzazione, collegare `main` al Blueprint con **Auto Sync** disattivato. `autoDeployTrigger` è già impostato su `off` per il servizio. Non abilitare deploy automatici o preview a consumo.
3. Non occorre configurare un provider email. Se si usa un dominio personalizzato, impostare `PUBLIC_ORIGIN` con l’origine HTTPS esatta e usare quella per tutti gli accessi.
4. Controllare nei log l’esito delle migrazioni (`db.migrate-done`), la risposta 200 di `/health`, la pagina iniziale e l’accesso. Verificare registrazione immediata e login con un account di prova. Prima di migrazioni successive, predisporre un backup e controllare la compatibilità con la versione precedente.

### Più istanze e WebSocket

Il primo ambiente usa una sola istanza. Quando verrà introdotta la lobby, ogni socket avrà una vista personale e il server conserverà lo stato della partita su PostgreSQL. [Render può assegnare la riconnessione a una replica diversa](https://render.com/docs/websocket). Prima di scalare, occorreranno presenza condivisa con scadenza, ripresa dalla versione salvata, comandi idempotenti e un lock per eseguire ciascun timer una volta sola. Per notificare le altre istanze si possono distribuire ID di lobby e versioni con PostgreSQL LISTEN/NOTIFY o Redis. Ogni replica leggerà lo stato aggiornato e produrrà solo le viste dei propri giocatori.
