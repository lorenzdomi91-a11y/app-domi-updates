# app-domi-updates

File pubblici letti dalle app **VENATOR** e **Duello**.

| File | A cosa serve |
|---|---|
| `version.json` | Avviso di aggiornamento in-app |
| `config.json` | Impostazioni modificabili senza aggiornare l'app (vedi sotto) |
| `channels.txt` | Canali Telegram letti dallo scraper |
| `PRIVACY.md` | Privacy policy (link nel menu dell'app) |
| branch `data` → `offerte.json` | Offerte raccolte dallo scraper ogni 15 minuti |
| branch `apk` → `VENATOR.apk` | Ultimo APK per l'aggiornamento in-app |
| `scraper/` | Scraper (copia da VENATOR, `tools/sync-scraper.sh`) |
| `duello/version.json` | Avviso di aggiornamento di Duello |
| branch `duello-apk` → `Duello.apk` | Ultimo APK di Duello per l'aggiornamento in-app |

## config.json

- `realAds`: `false` = annunci di prova; `true` = annunci veri (solo con account AdMob approvato).
- `affiliateTag`: il tuo tag Amazon Associates (es. `nome-21`), vuoto = nessun tag.
- `feedMaxAgeMinutes`: oltre questi minuti il feed è considerato vecchio e l'app legge Telegram da sola (dalla 2.1.7).
- `feedMaxAgeHours`: stessa cosa in ore, per le versioni fino alla 2.1.6 (minimo 1).

## Aggiornamento del feed

Lo scraper parte ogni 5 minuti grazie a cron-job.org, che chiama l'API di GitHub
(`POST /repos/lorenzdomi91-a11y/app-domi-updates/actions/workflows/scraper.yml/dispatches`)
con un token "fine-grained" limitato a questo repository (permesso Actions: Read and write).
La programmazione interna di GitHub (`schedule`) resta come riserva.
- `moderatorPinSha256` / `promoCodesSha256`: impronte SHA-256 di `venator:` + PIN (o codice promo in minuscolo).
  Per calcolarle: `printf 'venator:NUOVOPIN' | sha256sum`.
