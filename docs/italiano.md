# Bloodlet

Dettatura offline per Android 9 o successivo, su telefoni ARM64. [Scarica l’APK](https://github.com/voltati/bloodlet/releases/latest) · [Guarda i temi](media/themes.mp4) · [Importa un modello](media/import.mp4)

<img src="media/settings.png" width="290" alt="Impostazioni di Bloodlet in italiano" align="right">

**Se usavi Goccia:** prima di disinstallarla, esporta i temi e copia le trascrizioni che vuoi conservare. La nuova firma di produzione richiede la disinstallazione della vecchia versione di debug. Android cancellerà i dati locali.

## Prima dettatura

Apri Bloodlet e consenti l’uso del microfono. Tieni premuta la goccia, parla e rilascia per trascrivere. Per annullare, scorri verso l’alto e rilascia quando appare il cestino. Ogni dettatura può durare fino a due minuti.

Per dettare direttamente in un’altra app, attiva **Nelle altre app**, abilita **Bloodlet · Dettatura automatica** in Accessibilità e torna in Bloodlet. Quando scegli un campo di testo compatibile vedrai la goccia. Mantieni attivo quel campo fino al termine della trascrizione.

L’autorizzazione di Accessibilità consente di leggere e modificare il testo del campo attivo. È facoltativa e puoi revocarla nelle impostazioni di Android. Bloodlet esclude i campi contrassegnati come password. Disattiva **Inserimento diretto** per usare solo gli appunti.

## Modelli e lingua

L’APK include Parakeet v3, che riconosce automaticamente 25 lingue, e Whisper Tiny, che segue la lingua dell’app. L’interfaccia è disponibile in italiano e inglese. Da Android 13 puoi scegliere la lingua per la singola app nelle impostazioni del telefono.

In **Impostazioni → Modello**, seleziona **Importa modello ZIP** o trascina un archivio nella schermata. Usa un’esportazione sherpa-onnx affidabile di Whisper o Parakeet TDT. Il file deve contenere encoder, decoder e token; per Parakeet serve anche il joiner. [Nomi e formati accettati](../README.md#bring-your-own-model)

Il nuovo modello viene selezionato dopo la verifica e sostituisce quello importato in precedenza. Puoi tornare ai modelli integrati in qualsiasi momento.

Per il riconoscimento vocale Bloodlet usa esclusivamente la libreria originale di sherpa-onnx. L’[esperimento di riconoscimento offline](../experiments/asr) esplora la decodifica greedy in Blood con ONNX Runtime e resta escluso dalla compilazione dell’app.

## Dati e temi

L’audio è elaborato in memoria sul telefono. **Salva cronologia** conserva le ultime 50 trascrizioni. Per eliminare quelle esistenti usa **Svuota cronologia**. Gli appunti di Android sono separati.

Scorri sulla goccia per cambiare tema. In **Temi → Modifica** puoi personalizzare le due anteprime, una per l’app e una per la goccia flottante, ed esportare il risultato come file `.goccia`.

Per creare un tema con un assistente di programmazione, apri la repo e chiedigli di usare la [skill `goccia-theme`](../.agents/skills/goccia-theme/SKILL.md). Include la [guida al formato](../.agents/skills/goccia-theme/references/formato.md), tre esempi e un validatore in Blood. Ad esempio: «Crea un tema `.goccia` con petali che si aprono mentre parlo e una piccola lente di vetro sopra la tastiera». Importa il file da **Temi → Importa .goccia**.
