# Plasm

Player de muzică pe bază de extensii. `core/` e logica, `app/` e aplicația Android (Compose + Media3).

- căutare în mai multe surse simultan, piesele identice comasate
- alegerea sursei și fallback automat
- fișierele locale sunt o sursă ca oricare alta
- addonuri HTTP: vezi `ADDONS.md`, exemplu în `addon-example/`

## Build

La fiecare push, GitHub Actions construiește APK-ul (tab-ul Actions, artefactul `plasm-debug-apk`).
Sau deschide proiectul în Android Studio.

## Licențe

APK-ul include decodorul FFmpeg de la Jellyfin (GPL-3.0), deci distribuirea lui trebuie să respecte GPL-3.0.
