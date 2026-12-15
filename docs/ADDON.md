# Creare un addon

Quasi tutto quello che c'è nella mod è un file JSON, letto nello stesso modo dalla mod e dagli addon. Per aggiungere
un popolo, una religione, un edificio o un soldato **non serve programmare**. Chi programma ha anche un'API in Java con gli
eventi.

## Partire dall'esempio

[`docs/example-addon`](example-addon) è un addon completo e funzionante, provato insieme alla mod: aggiunge la cultura
**Vulcanica** con i suoi villaggi, la fede dei **Fratelli della Cenere** e le **Terme**.

La cartella contiene due parti:

| Parte | Dove va |
|---|---|
| `data/` | nel datapack: `saves/<mondo>/datapacks/<nome>/` con `pack.mcmeta` |
| `assets/` | nel pacchetto risorse: `resourcepacks/<nome>/` con `pack.mcmeta` (nomi e texture) |

Si può anche mettere la stessa cartella, con un `fabric.mod.json`, dentro un jar: così è una mod sola e chi la scarica non
deve installare niente a mano.

Un mondo legge i file quando si apre: dopo una modifica bisogna uscire e rientrare. I villaggi nuovi nascono solo nel
terreno non ancora esplorato. Se una cultura nomina un blocco che non esiste, il mondo non si apre e il log dice quale.

## Dove vanno i file

Al posto di `example` metti il nome del tuo addon. Da quello nasce l'identificativo, per esempio `example:volcanic`.

| Cosa | File | Nome nel gioco |
|---|---|---|
| Cultura | `data/example/kingdoms/culture/<nome>.json` | `culture.example.<nome>`, `.description`, e `trait.example.<nome>` |
| Fede | `data/example/kingdoms/faith/<nome>.json` | `faith.example.<nome>` |
| Mestiere | `data/example/kingdoms/profession/<nome>.json` | `profession.example.<nome>`, `.plural` |
| Edificio | `data/example/kingdoms/building/<nome>.json` | `building.example.<nome>`, `.description` |
| Unità | `data/example/kingdoms/unit/<nome>.json` | `unit.example.<nome>`, `.plural`, `.description` |
| Tecnologia | `data/example/kingdoms/technology/<nome>.json` | `technology.example.<nome>`, `.description` |
| Evento | `data/example/kingdoms/event/<nome>.json` | `event.example.<nome>`, `.description` |

I file della mod stanno in `src/main/resources/data/kingdoms/kingdoms` e sono i migliori esempi. Un datapack può anche
**cambiare** quelli: basta un file con lo stesso percorso, per esempio `data/kingdoms/kingdoms/unit/knight.json`.

## Una cultura

| Campo | Significato |
|---|---|
| `sort` | posto negli elenchi, dal più basso |
| `trait` | il suo talento. Tutti i campi sono facoltativi (vedi sotto) |
| `yields` | quanto ricava dalla terra: `1.3` è un terzo in più. `food`, `wood`, `stone`, `iron`, `tools` |
| `miners` | `true` se un re pacifico preferisce scavare invece di coltivare |
| `colors` | i colori degli stemmi, con i nomi delle tinture |
| `faith` | in cosa crede quasi tutta la sua gente |
| `names` | pezzi di nome: `start` + a volte `middle` + `end` per le città, `people` e `dynasties` per le persone |
| `materials` | con cosa costruisce. Nelle liste il primo blocco è quello principale, gli altri sono sparsi qua e là |
| `houses` | con cosa sostituire la quercia (`wood`), la pietra (`stone`) e altri blocchi (`swaps`) nelle case vanilla |

In `materials`, `stone` e `wood` sono **famiglie**: `stone_brick` vuol dire che esistono `stone_brick_stairs`, `_slab` e `_wall`.
`roof` è la forma del tetto: `gable`, `steep`, `hip` o `flat`. `castle`, facoltativo e fuori da `materials`, è il modo di costruire di tutto il popolo (castello, mura, case, mercato, meraviglie, statue, lampioni, strade); senza, si usano disegni più semplici. I valori, descritti con il loro castello: `royal` (torri e fossato), `nordic` (sala di legno e palizzata), `desert` (cupole e minareti), `maritime` (porto e faro), `swamp` (palafitte storte), `tropical` (piramide a gradoni), `sylvan` (albero gigante), `tribal` (tetto di paglia e mura di fango) o `mining` (fortezza con ciminiere); senza, il castello è quello semplice. I blocchi di altre mod si scrivono per intero, `altramod:marmo`.

Talenti (`trait`): `infantry` (forza della fanteria), `cavalry_cost` e `cavalry_pace`, `horses` (cavalli in più), `poison`
(secondi di veleno delle frecce), `thrift` (cibo risparmiato in marcia), `patience` (sopportazione delle tasse), `majesty`
(legittimità), `trade`, `voyage` (velocità delle carovane), `growth`, `renewal`, `materials` e `labour` (costo dei cantieri),
`learning` (quanto in fretta si impara un mestiere). Quelli che sono moltiplicatori valgono `1` se non li scrivi, gli altri `0`.

### Darle dei villaggi

Una cultura senza villaggi si può comunque scegliere quando si conquista un regno. Per farla nascere nel mondo servono tre file:

1. `worldgen/structure/<nome>.json`: tipo `kingdoms:village`, con `culture` e i biomi;
2. `worldgen/structure_set/<nome>.json`: ogni quanto compare. Tieni la `exclusion_zone` dai villaggi vanilla, altrimenti
   due regni possono nascere uno sopra l'altro;
3. il tag dei biomi.

## Una fede

Solo `sort` e `color` (`"#6B5B73"`). Chi la segue va d'accordo con chi crede nella stessa cosa, come per le altre.

## Un edificio, un'unità, una tecnologia, un evento

- **Edificio**: ogni voce di `stages` è un livello con costi ed `effects`. `look.shape` sceglie la forma (`hall`, `farm`,
  `market`, `mine`, `tower`, `stables`, `yard`, `harbour`, `cathedral`, `colossus`, `fortress`, `monument`). `"wonder": true`
  ne fa una meraviglia, `"technology"` chiede una tecnologia.
- **Unità**: `role` dice come combatte (`infantry`, `archer`, `cavalry`, `guard`), `gear` cosa porta, `from` da chi si addestra.
- **Tecnologia**: `branch` (`trades`, `building`, `society`, `war`), `cost`, `coins`, `requires`, `effects`.
- **Evento**: `weight` (quanto è probabile), `days`, `when`, cosa succede subito (`mood`, `stock`) e finché dura (`effects`),
  `eased_by` e `remedy`.

Effetti possibili: `housing`, `storage`, `places`, `output`, `garrison`, `comfort`, `growth`, `learning`, `taxes`, `sites`,
`training`, `stables`, `rations`, `harbour`, `trade`, `defence`.

## In Java

Il pacchetto `net.kingdomsmod.api` è l'unica parte che non cambierà da una versione all'altra. Il resto del codice può
cambiare in qualsiasi momento.

```java
// Qualsiasi cosa finisca nelle cronache: guerre, paci, incoronazioni, morti, scoperte, meraviglie.
KingdomsEvents.CHRONICLED.register((server, kind, args) -> {
	if (kind.equals("king_slain")) {
		LOGGER.info("{} di {} è stato ucciso da {}", args.get(0), args.get(1), args.get(2));
	}
});

// Un giorno è passato per tutti i regni.
KingdomsEvents.DAY_PASSED.register((server, day) -> { });

// Un edificio è finito, o è stato migliorato.
KingdomsEvents.BUILDING_FINISHED.register((server, realm, town, building, level) -> { });

// Domande sul mondo, dal thread del server.
KingdomsApi.townAt(server, player.blockPosition()).ifPresent(town ->
		LOGGER.info("{} ha {} abitanti", town.name(), town.population()));
```

`kind` è la fine della chiave di lingua `chronicle.kingdoms.<kind>`: l'elenco completo è in `it_it.json`. I più utili:
`king_slain`, `king_fallen`, `conquest`, `succession`, `election`, `annexation`, `realm_conquered`, `war_declared.<motivo>`,
`peace.<tipo>`, `treaty.<tipo>`, `town_taken`, `outpost_founded`, `town_founded`, `discovery`, `happening`, `wonder_built`,
`wedding`, `coup`.

Le risposte di `KingdomsApi` sono copie: si possono tenere, ma cambiarle non cambia il gioco.
