# Versioni al momento dell’introduzione dei tag

Ogni numero identifica la PR e il suo commit su main. I link ai commit permettono di consultare anche le revisioni per cui GitHub impedisce la creazione automatica del tag. Per le PR successive consulta il riepilogo di **Versioni delle PR** in Actions.

| Versione | PR | Commit |
| --- | --- | --- |
| v0.21.0 | [#21](https://github.com/Giuliobici/Giochi/pull/21) | [6bc64cc3](https://github.com/Giuliobici/Giochi/commit/6bc64cc3b528e008e4b343b2116e8db5d439379d) |
| v0.20.0 | [#20](https://github.com/Giuliobici/Giochi/pull/20) | [15c1b197](https://github.com/Giuliobici/Giochi/commit/15c1b197612c1dd60ce6a9ea18e420cad7d50245) |
| v0.19.0 | [#19](https://github.com/Giuliobici/Giochi/pull/19) | [320d413d](https://github.com/Giuliobici/Giochi/commit/320d413d53fc084604eb33e7b4efba61c9649cab) |
| v0.18.0 | [#18](https://github.com/Giuliobici/Giochi/pull/18) | [72c2e975](https://github.com/Giuliobici/Giochi/commit/72c2e975699a18b34aecbed47f93bda4d10d7948) |
| v0.17.0 | [#17](https://github.com/Giuliobici/Giochi/pull/17) | [faf7f746](https://github.com/Giuliobici/Giochi/commit/faf7f746dfe194926893c8d4d23575973d3d3f7f) |
| v0.16.0 | [#16](https://github.com/Giuliobici/Giochi/pull/16) | [845f4654](https://github.com/Giuliobici/Giochi/commit/845f46544285ddcb1d006c1012712071e1331d37) |
| v0.15.0 | [#15](https://github.com/Giuliobici/Giochi/pull/15) | [b8241279](https://github.com/Giuliobici/Giochi/commit/b82412795589b638b1f2aac02189ab46b0d9ac59) |
| v0.14.0 | [#14](https://github.com/Giuliobici/Giochi/pull/14) | [5837fbcb](https://github.com/Giuliobici/Giochi/commit/5837fbcbff1317f7e963c608a38a4c03f9334a19) |
| v0.13.0 | [#13](https://github.com/Giuliobici/Giochi/pull/13) | [febc0963](https://github.com/Giuliobici/Giochi/commit/febc096347ccf58c5ba0390d2ec4e49d123614de) |
| v0.12.0 | [#12](https://github.com/Giuliobici/Giochi/pull/12) | [545df961](https://github.com/Giuliobici/Giochi/commit/545df9613d4400f38d04f451868481372b2965a0) |
| v0.11.0 | [#11](https://github.com/Giuliobici/Giochi/pull/11) | [57427d2a](https://github.com/Giuliobici/Giochi/commit/57427d2ab2acf50abaccbc97897ac978392cde56) |
| v0.10.0 | [#10](https://github.com/Giuliobici/Giochi/pull/10) | [7787c9c8](https://github.com/Giuliobici/Giochi/commit/7787c9c8d713205be88c53defa3f30b4d1756e17) |
| v0.9.0 | [#9](https://github.com/Giuliobici/Giochi/pull/9) | [a0f08ced](https://github.com/Giuliobici/Giochi/commit/a0f08ceda99d3dba2c2eef0af97515eb313c35d8) |
| v0.8.0 | [#8](https://github.com/Giuliobici/Giochi/pull/8) | [ee7be97d](https://github.com/Giuliobici/Giochi/commit/ee7be97d4691a02d59fa28678d794b7d1dbbe773) |
| v0.7.0 | [#7](https://github.com/Giuliobici/Giochi/pull/7) | [f05214af](https://github.com/Giuliobici/Giochi/commit/f05214af3e09538f9567c4abedb87327bf331f2d) |
| v0.6.0 | [#6](https://github.com/Giuliobici/Giochi/pull/6) | [3fb42178](https://github.com/Giuliobici/Giochi/commit/3fb42178a1ad27793f2f4a502b18f42d54a3f236) |
| v0.5.0 | [#5](https://github.com/Giuliobici/Giochi/pull/5) | [9147f22e](https://github.com/Giuliobici/Giochi/commit/9147f22eb1980bdc01eb3fb9bd40ea1d2f9c4d38) |
| v0.4.0 | [#4](https://github.com/Giuliobici/Giochi/pull/4) | [52fac049](https://github.com/Giuliobici/Giochi/commit/52fac049b7229c6cf68066234b59add5296b5dea) |
| v0.3.0 | [#3](https://github.com/Giuliobici/Giochi/pull/3) | [50f144f3](https://github.com/Giuliobici/Giochi/commit/50f144f302a6ee55bf80d8275e748327f9141137) |
| v0.2.0 | [#2](https://github.com/Giuliobici/Giochi/pull/2) | [a7798805](https://github.com/Giuliobici/Giochi/commit/a77988051950266f817601f2df910d0cf8e3d71d) |
| v0.1.0 | [#1](https://github.com/Giuliobici/Giochi/pull/1) | [d0fc0c70](https://github.com/Giuliobici/Giochi/commit/d0fc0c7049493daca6f3080fff593bc8bb5d7361) |

## Ripristino dei tag storici

GitHub ha rifiutato la creazione dei tag delle PR 1–5 e 18–20 perché quei commit contengono vecchie revisioni dei workflow. Il token automatico di Actions non ha il permesso richiesto. Il job ordinario separa solo le otto coppie esatte di tag e commit elencate in [historical-tags.json](scripts/historical-tags.json) e segnala nel riepilogo quelle ancora mancanti. I nuovi errori di pubblicazione bloccano il job.

Per completare lo storico usa un clone completo con Node.js 24 e un account Git autorizzato alla pubblicazione di questi tag e alle modifiche dei workflow. Verifica che `origin` punti a Giuliobici/Giochi. Dalla radice del repository con questa versione dello script, esegui l’anteprima.

```sh
git fetch origin main
node scripts/versions.mjs restore
```

Confronta l’elenco con la tabella e pubblica con il comando seguente.

```sh
node scripts/versions.mjs restore --apply
```

Il comando controlla che i commit siano nella storia di `origin/main`, pubblica soltanto i tag mancanti in un unico push atomico senza forzature e verifica il risultato su `origin`. Se un tag esistente indica un altro commit si ferma prima della pubblicazione. Si può ripetere senza duplicati. Non occorre aggiungere segreti ad Actions.
