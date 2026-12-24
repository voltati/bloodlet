# Formato `.goccia` v1 · Bloodlet per Android

Un file `.goccia` contiene un singolo oggetto JSON UTF-8 (massimo 65 536 byte). MIME `application/vnd.goccia.theme+json`. Usa virgolette doppie, numeri finiti, chiavi univoche, senza commenti. I quattro campi sono obbligatori. Nome: 1–36 unità UTF-16, senza caratteri di controllo. Esempio:

```json
{
  "version": 1, "name": "Marea",
  "home": {"material":"blood","effect":"rain","accent":"#ff405d","openMs":535,"closeMs":470},
  "floating": {"material":"glass","effect":"prism","accent":"#82ccff","scale":0.9}
}
```

## Superfici

Ogni superficie richiede `material` ed `effect`. Le opzioni sono indipendenti. Ometti le proprietà inutilizzate.

- `material`: `blood` (rubino con riflessi mobili), `metal` (cromo), `glass` (rifrazione), `pixel` (LED), `custom` (disegna tutto con i livelli).
- `effect`: `rain` (gocce), `ripples` (cerchi), `orbit` (satelliti); `mercury` (perle), `magnet` (campo magnetico), `helix` (doppia elica); `prism` (filamenti), `aurora` (luce), `bubbles` (bolle); `matrix`, `comet`, `sparks` (questi ultimi tre solo con `pixel`); `none` (gestisci gli stati nei livelli). L’effetto integrato si disegna sopra i livelli al centro durante l’ascolto. La home propone le tre varianti della famiglia scelta.
- `accent`: `#RRGGBB`. Scegli un colore leggibile su nero. Il sangue conserva il rosso del materiale; il colore cambia gli accenti. `backdrop`: booleano, predefinito `true` salvo `custom`. `curve`: `natural`, `linear`, `smooth` o `fast` per apertura e chiusura.

| Proprietà | Intervallo | Default |
|---|---|---|
| `speed` | 0–3, ritmo dei cicli | 1 |
| `scale` | 0.6–1.05, scala a riposo | 1 |
| `gain` | 0–3, risposta visiva alla voce | 1 |
| `pressDepth` | 0–0.3, compressione | 0.08 |
| `openMs`, `closeMs` | 1–2000 | 475, 390 |
| `showMs`, `hideMs` | 1–2000, finestra flottante | 395, 265 |
| `voiceMs`, `pressMs`, `decodeMs`, `cancelMs` | 1–500, inerzia | 86, 48, 65, 58 |
| `listenInMs`, `listenOutMs` | 1–2000, dissolvenza dell’ascolto | 120, 180 |
| `releaseMs` | 1–2000, durata dell’effetto al rilascio | 320 |
| `idleSpeed`, `listenSpeed` | 0–3, moltiplicatori di `speed` | 1, 1 |

`openCurve`, `closeCurve`, `showCurve`, `hideCurve` sovrascrivono la curva di ciascun passaggio. Scegli `natural`, `linear`, `smooth`, `fast`, `inherit` oppure quattro numeri `[x1,y1,x2,y2]` tra 0 e 1, punti di controllo della Bézier cubica tra (0,0) e (1,1). `inherit` usa `curve` per apertura e chiusura e il movimento standard della finestra per comparsa e scomparsa. Esempio: `"closeMs":540,"closeCurve":[0.5,0,0.28,1]`. Le velocità moltiplicano gli orologi ciclici; le durate in millisecondi restano indipendenti.

## Animazioni per fase dentro il file

Ogni superficie ha un proprio oggetto `animations`, facoltativo. Ogni chiave contiene fino a 32 livelli e accetta tutte le forme, inclusi `mesh`, `path` e `group`. Il motore disegna prima `layers`, poi le sezioni attive nell’ordine seguente. I limiti di costo si applicano alla somma di tutte le sezioni di ciascuna superficie.

| Chiave | Comportamento |
|---|---|
| `idle` | Visibile a riposo, sfuma durante l’apertura. |
| `press` | Segue la compressione prima dell’ascolto. |
| `showing` | Comparsa sopra la tastiera. |
| `opening` | Passaggio dalla goccia alla barra. |
| `listening` | Reagisce all’ingresso e all’uscita dall’ascolto, anche in silenzio. |
| `held` | Solo durante la dettatura con pressione prolungata. |
| `release` | Una volta all’uscita dall’ascolto, anche se segue la trascrizione. |
| `decode` | Durante l’elaborazione del testo. |
| `cancel` | Segue il gesto verso l’alto, reversibile. |
| `closing` | Ritorno dalla barra alla goccia. |
| `hiding` | Ritiro della finestra dopo la chiusura. |

Nella sezione usa `source:"progress"` per interpolare da 0 a 1 secondo quella fase. Nei gruppi viene ereditato. Le transizioni `showing`, `opening`, `release`, `closing`, `hiding` sfumano ai due estremi. Per una forma sempre visibile che cambia sagoma usa `open` dentro `layers`; per un movimento continuo durante l’ascolto usa `listenTime`. Per controllare tutta la scena scegli `material:"custom"` ed `effect:"none"`. Esempio di superficie completa:

```json
{
  "material":"custom","effect":"none","openMs":520,"closeMs":480,
  "layers":[{"shape":"rect","radius":28,"height":56,"color":"#202035","width":{"source":"open","values":[56,258]}}],
  "animations":{
    "idle":[{"shape":"ellipse","width":24,"height":24}],
    "opening":[{"shape":"ellipse","width":{"source":"progress","values":[28,128]},"height":26,"stroke":1}],
    "listening":[{"shape":"ellipse","repeat":5,"stagger":0.2,"x":{"source":"index","values":[-56,56],"smooth":false},"y":{"source":"listenTime","periodMs":1300,"values":[-6,6,-6]},"height":{"source":"voice","values":[6,22]},"width":6}],
    "decode":[{"shape":"glass","width":30,"height":30}],
    "closing":[{"shape":"glow","width":{"source":"progress","values":[138,24]},"height":36}]
  }
}
```

## Livelli animati

`layers`: array disegnato nell’ordine, massimo 32. Se `custom` è obbligatorio almeno un livello in `layers` o `animations.idle`. Ogni livello richiede `shape`: `ellipse`, `rect`, `line`, `glow` (alone), `ruby`, `glass` (piccole lenti con texture), `path`, `group` o `mesh`. `color`: `#RRGGBB`, altrimenti `accent`. I seguenti campi sono numeri, tracce oppure espressioni:

- `x`, `y`: centro in dp rispetto al centro del pulsante, destra e basso positivi. Default 0.
- `width`, `height`: dimensioni totali 0–800 dp, default 16. Una linea unisce gli angoli opposti; per una linea orizzontale usa `height:0`. `rotation`: gradi orari intorno al centro del livello, default 0.
- `opacity`: 0–1, default 1. `stroke`: 0–80 dp, default 0 (riempimento). `radius`: raggio degli angoli del rettangolo, default 0. Tutti i numeri dei livelli devono stare tra -3600 e 3600.
- `scaleX`, `scaleY`: -3…3, default 1; valori negativi specchiano. Ordine: scala locale, rotazione, traslazione.

Esempio di traccia: `"y":{"source":"time","periodMs":2800,"offset":0.25,"smooth":true,"values":[-4,4,-4]}`. Da 2 a 64 valori equidistanti. Con `smooth:true` (default) rallenta a ogni fotogramma chiave. Scegli `false` per rotazioni uniformi. Fai combaciare gli estremi dei cicli.

`source` obbligatoria:

- `time`: ciclo continuo; `session`: ciclo azzerato all’inizio della dettatura. `stageTime` ricomincia a ogni cambio fra riposo, ascolto e trascrizione. `listenTime` e `decodeTime` funzionano solo nella rispettiva fase, altrimenti restituiscono il primo valore. Per i cicli: `periodMs` 100–60000, default 2000, `offset` 0–1, default 0. `releaseTime` percorre i valori una volta in `releaseMs` e torna al primo. `progress` è locale alla sezione di `animations`.
- `open`: 0 a riposo, 1 in barra, torna a 0 alla chiusura. `idle` inverso. `presence` segue la comparsa e il ritiro. Per inversioni fluide usa questi progressi. `opening`, `closing`, `showing`, `hiding` danno il progresso nella rispettiva direzione e zero nell’altra. Usa estremi neutri per gli effetti transitori.
- `voice`: ampiezza smussata; `press`: compressione; `held`: pressione prolungata; `listening`: ascolto attivo; `decode`: trascrizione; `cancel`: gesto di annullamento. Sono valori 0–1. Non usare solo `voice` per segnalare l’ascolto, perché il silenzio è valido.
- `index`: posizione della copia da 0 a 1. `history`: intensità della voce campionata in base all’indice, dal presente a circa 1,25 secondi prima.

## Composizione avanzata

- `shape:"path"` richiede `commands`, array di 2–128 comandi, primo `M`. Sintassi `["M",x,y]`, `["L",x,y]`, `["Q",cx,cy,x,y]`, `["C",c1x,c1y,c2x,c2y,x,y]`, `["Z"]`. Ogni coordinata può essere animata; usa `open` sui punti di controllo per trasformare una sagoma in un’altra. Coordinate locali assolute in dp.
- `shape:"group"` richiede `children`, 1–32 livelli che ereditano trasformazione, opacità, colore e fase. Massimo quattro gruppi annidati. I campi `commands` e `children` sono esclusivi delle rispettive forme.
- `repeat`: intero 1–64; `stagger`: -1…1, frazione di ciclo aggiunta per copia a `time` e `session`. Un livello ripetuto ha il proprio `index`, gli altri ereditano quello del genitore. Ruotare un gruppo ripetuto con 12 copie da 0 a 330 gradi distribuisce i figli in un cerchio, senza sovrapporre gli estremi.
- `blend`: `normal`, `screen` o `add`, per singola figura. `gradient` opzionale sulle figure vettoriali: `{"type":"linear","coords":[-40,0,40,0],"colors":["#36e9ff","#ad7bff"]}`. 2–8 colori equidistanti `#RRGGBB` o `#AARRGGBB`. `linear` usa x1,y1,x2,y2, `radial` centro x,y e raggio positivo, `sweep` centro x,y. Coordinate locali statiche entro ±800.
- Espressioni numeriche: `{"op":"mul","args":[12,{"source":"voice","values":[0.3,1]}]}`. Ogni argomento può essere numero, traccia o espressione. `add`, `mul`, `min`, `max` accettano 2–8 argomenti; `sin`, `cos` (radianti), `abs` uno. Profondità massima 6. Ogni operazione aritmetica satura a ±3600. I valori dentro `values` sono sempre numeri.
- Per superficie: 256 istanze dopo le ripetizioni, 6000 operazioni. Il validatore conta dieci parametri per livello, nodi delle espressioni, comandi e coordinate moltiplicati per le copie. Limita la sovrapposizione di grandi aloni. Esempio: `assets/Corolla.goccia`.

## Modelli 3D incorporati

`shape:"mesh"` richiede un oggetto `model` nel livello. Il formato contiene geometria indicizzata in chiaro; non richiede file esterni. Esempio di tetraedro:

```json
{"shape":"mesh","model":{
  "vertices":[[0,-23,0],[-20,14,12],[20,14,12],[0,14,-22]],
  "faces":[[0,1,2,"#82eaff"],[0,2,3,"#a372ff"],[0,3,1,"#d4b8ff"],[1,2,3,"#805ae6"]],
  "rotateY":{"source":"time","periodMs":7500,"smooth":false,"values":[0,360]},
  "rotateX":{"source":"voice","values":[-10,18]},"camera":160,"gloss":0.7
}}
```

- `vertices`: 3–256 triplette `[x,y,z]` in dp, centro all’origine, +x a destra, +y in basso, +z verso l’osservatore. Ogni coordinata può essere una traccia o un’espressione. Per deformare un vertice con la voce: `[0,{"source":"voice","values":[-18,-26]},0]`.
- `faces`: 1–384 triangoli `[i,j,k]` o `[i,j,k,"#RRGGBB"]`. Indici interi distinti a partire da zero. Colore ereditato dal livello se omesso. Evita triangoli degeneri. Suddividi i poligoni e riduci le geometrie dense prima di inserirle.
- `rotateX`, `rotateY`: gradi, default 0; `rotation` del livello ruota nel piano dello schermo. `camera`: distanza in dp, default 0 (ortografica). Scegli una distanza almeno tripla del raggio per una prospettiva dolce. Usa `scaleX` e `scaleY` per ridimensionare la proiezione. `width` e `height` non ridimensionano la mesh.
- `lightX`, `lightY`, `lightZ`: direzione, default `[-0.45,-0.72,0.65]`. `ambient` 0–1, default 0.25, `gloss` 0–1, default 0.52. Tutti gli otto parametri di `model` accettano tracce ed espressioni. Il livello accetta `stroke` per mostrare gli spigoli, `opacity` e `blend`; `gradient` non è disponibile per `mesh`.
- Illuminazione piatta per faccia, triangoli a due lati ordinati per profondità media. Preferisci volumi convessi e separa le parti che si intersecano. Niente texture esterne, scheletri o shader utente. Costo aggiuntivo: otto parametri, tre tracce per vertice, dieci operazioni per triangolo, moltiplicati per le copie. Esempio completo: `assets/Ametista.goccia`.

## Ingombri

Home: progetta per almeno 320×190 dp, corpo a riposo circa 140 dp, barra aperta fino a 298×68. Flottante: corpo entro 60×60 dp (Pixel fino a 110×30), barra fino a 261×60. Con `custom` usa un rettangolo arrotondato che cambia dimensioni tramite `open`. Con effetto `none` tieni i dettagli della barra entro ±75 dp nella home e ±62 dp nella flottante, per lasciare liberi × e ✓. Durante H2S i comandi spariscono, il dito copre il centro: rendi leggibile il movimento anche ai lati.
