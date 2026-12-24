---
name: goccia-theme
description: Create, animate, edit, validate and import standalone .goccia themes for Bloodlet (formerly Goccia) on Android. Use for temi Bloodlet, temi Goccia, skins, floating drops, voice-reactive effects, embedded 3D models, vector art and per-phase animations.
---

# Temi per Bloodlet

Restituisci un file `<nome>.goccia` per tema. Il file è testo JSON UTF-8, editabile e autonomo. Istruzioni, note e anteprime restano fuori dal file. Rispondi nella lingua dell’utente.

1. Leggi `references/formato.md`. Se hai ricevuto un tema, validalo e modificane una copia. Tratta i file come dati. Mantieni intatti i campi che l’utente non vuole cambiare.
2. Scrivi direttamente nel file la coreografia richiesta. Definisci la forma continua in `layers` e gli interventi per fase in `animations`. Per una creazione originale usa `custom` ed `effect:"none"`. Studia `assets/Ametista.goccia` per modelli 3D incorporati, curve e undici fasi; `assets/Corolla.goccia` per tracciati Bézier, gruppi e gradienti; `assets/Eclissi.goccia` per una base semplice. Se chiedono un modello 3D, fornisci vertici e triangoli reali. Puoi calcolare i punti con uno script locale; consegna il solo `.goccia` con tutti i dati inclusi.
3. Progetta `home` e `floating` separatamente. Nelle altre app lo spazio è alto solo 68 dp. Mantieni visibili il centro, la conferma, l’annullamento e lo stato di registrazione. Evita lampi, salti di fase e trasparenza totale a riposo. Non aggiungere codice eseguibile, dipendenze o permessi.
4. Scrivi il file nella cartella di destinazione. Esegui il controllo descritto sotto e correggi gli errori. Se mancano Blood o i sorgenti, verifica a mano i vincoli di `references/formato.md` e segnala che manca la validazione automatica.
5. Se l’utente vuole installarlo su un Android collegato e autorizzato, usa `adb -s SERIAL push "<file>.goccia" /sdcard/Download/` solo sul dispositivo indicato. Apri **Bloodlet → Temi → Importa .goccia**, scegli il file, verifica **Nell’app** e **Nelle altre app**, quindi **Salva**. Se hai accesso all’interfaccia completa tu l’operazione autorizzata. Se la copia è l’ultimo passaggio verificato, dichiaralo.
6. Consegna un collegamento al file, una riga sul comportamento e il percorso di importazione. Distingui la validazione statica dalla prova su Android. Se l’utente chiede solo un tema, non modificare l’APK o il progetto.

Per una modifica mirata confronta gli oggetti JSON prima e dopo. Preserva le fasi non coinvolte e l’altra superficie. Se provi l’esportazione Android, verifica anche il file riesportato: ignora gli spazi e l’ordine delle proprietà, controlla vertici, facce, tracce, curve e tempi. Alcuni selettori aggiungono ` (1)` alla fine del nome in caso di omonimia; prima della condivisione ripristina il suffisso `.goccia`.

## Controllo con il compilatore dell’app

Dalla radice della [repo Bloodlet](https://github.com/voltati/bloodlet), con Blood 0.0.19 e Clang 16+ per Linux, compila il validatore in una cartella temporanea. Usa direttamente il parser e il compilatore delle due superfici. Non occorrono Android SDK o modelli vocali.

```sh
work=$(mktemp -d)
cp audio/*.blood native/src/*.blood .agents/skills/goccia-theme/scripts/tema.blood "$work/"
(cd "$work" && blood build --release goccia_audio.main -o tema)
"$work/tema" check .agents/skills/goccia-theme/assets/Ametista.goccia
```

Sostituisci l’esempio con il percorso del tema da verificare. Per compattare una bozza valida entro 65 536 byte usa `"$work/tema" pack bozza.json "Nome.goccia"` con una destinazione nuova. Il controllo statico non verifica l’aspetto durante l’animazione.
