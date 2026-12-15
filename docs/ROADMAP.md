# Kingdoms of Minecraft: roadmap

Il documento di progetto originale è in [GDD.txt](GDD.txt) e resta la fonte delle regole. Questo file dice
in che ordine vengono costruite. Ogni tappa deve lasciare una mod che si avvia e si gioca.

Versione di riferimento: Minecraft Java 26.2, Fabric, Java 25.

| Tappa | Contenuto | Capitoli GDD | Stato |
|---|---|---|---|
| 1. Villaggi e corone | livelli 0-4, castello, torri, mura, 9 culture, nomi e stemmi, re, corona, trono, conquista, capitale, abdicazione, tesoro, tasse, soddisfazione, legittimità, rivolte, cronaca, registro del regno | 2, 3, 4, 5.1-5.4, 5.7, 8, 10, 14, 17.1, 22 | fatta (0.1.0), provata dall'autore il 2026-12-12 |
| 2. Popolazione al lavoro | professioni, priorità, esperienza, lavoro visibile, magazzini fisici, spedizioni lontane | 6, 7 | fatta (0.2.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 3. Costruire | proposte, autorizzazione del sovrano, cantieri, edifici potenziabili, specializzazioni, crescita | 9 | fatta (0.3.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 4. Esercito | caserme, unità, formazioni, comandanti, pattuglie, mercenari Pillager | 11 | fatta (0.4.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 5. Diplomazia e commercio | trattati, contratti con consegne reali, reputazione, rotte, porti, un tratto per ogni cultura | 12, 16 | fatta (0.5.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 6. Guerra | dichiarazioni, casus belli, assedi, occupazione, pace, guerre civili | 13, 14 | fatta (0.6.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 7. Regni IA completi | decisioni per personalità, espansione, confini e mappa, regni oltre le zone esplorate | 15, 16, 21 | fatta (0.7.0); l'autore ha chiesto di proseguire il 2026-12-13 |
| 8. Corte | dinastie, eredi, matrimoni, nobiltà, colpi di stato, spionaggio, religioni, prigionieri | 5.3-5.6, 18 | fatta (0.8.0); l'autore ha chiesto di proseguire il 2026-12-14 |
| 9. Progresso | ricerca, meraviglie, eventi casuali, nuovi villaggi | 17, 19, 20 | fatta (0.9.0); l'autore ha chiesto di proseguire il 2026-12-14 |
| 10. Rifinitura | bilanciamento, prestazioni, multiplayer, compatibilità, culture e fedi come dati, API per gli addon | 21 | fatta (0.10.0), da provare dall'autore |
| 11. Strutture nuove | castelli, torri, mura, porte, case, edifici, mercati, meraviglie, statue, lampioni e strade rifatti dai riferimenti dell'autore, in una versione diversa per ogni popolo | 3, 4.3 | fatta (uscita con la 0.12.0), da provare dall'autore |
| Ripasso generale | registro con indice e avvisi, opzioni, notizie del mattino, traguardi, nomi, siniscalco | 22 | fatta (0.12.0), da provare dall'autore |

## Regole fisse

Le 40 regole del capitolo 24 non si cambiano senza una decisione esplicita dell'autore. In particolare: niente
consiglieri del re, nessuna espansione senza il sì del sovrano (anche per i regni IA), livello del villaggio e
peso politico restano separati.

## Valori provvisori

Il GDD lascia aperti i numeri (salari, tasse, produzione, soldati per livello, probabilità dei livelli). Quelli usati
ora sono segnaposto per giocare e provare: stanno in `config/kingdoms.json` e in `SettlementLevel`.

## Aperta agli addon (deciso con l'autore il 2026-12-12)

L'autore vuole che altri possano creare addon, come per Create e Cobblemon.

- Dalla tappa 2 in poi mestieri, edifici, unità ed eventi sono file di dati (datapack), dove ha senso, non elenchi
  fissi nel codice. I contenuti della mod usano lo stesso formato degli addon.
- Dalla tappa 10 anche culture e fedi sono dati; API pubblica con eventi in `net.kingdomsmod.api`, guida in
  [ADDON.md](ADDON.md) e addon di esempio in `example-addon/`.
- Licenza decisa dall'autore il 2026-12-15, per la pubblicazione su Modrinth e CurseForge: **LGPL-3.0-only**
  (senza "o successive"), nome, logo e immagini promozionali riservati. Testi in `LICENSE`, `COPYING`, `NOTICE.md`.

## Com'è fatta la tappa 2

- `labour/` contiene le regole pure (chi fa cosa, quanto rende, spedizioni), senza classi di Minecraft e coperte
  dai test; `work/` le collega ai datapack e al mondo.
- I conti in `Workforce` sono la verità. Le persone che si vedono (`WorkerEntity`) li rappresentano e non producono
  nulla da sole: un villaggio lontano rende quanto uno con un giocatore dentro.
- Il magazzino si costruisce da solo, senza il sì del sovrano, perché sostituisce una scorta che c'era già. Dalla
  tappa 3 in poi ogni edificio nuovo passa dall'autorizzazione.

## Com'è fatta la tappa 3

- `build/` contiene le regole pure: `Works` (edifici, cantieri, proposte, specializzazione di un insediamento),
  `Planner` (cosa proporrebbe il popolo), `Council` (come risponde un re IA). `Works.authorise` è l'unico modo di
  aprire un cantiere, per i giocatori e per i re IA.
- Alla firma si pagano gli smeraldi e i materiali passano dal magazzino al cantiere: così non si spendono due volte.
  Quello che manca viene cercato dai lavoratori; il cantiere va avanti fin dove arrivano i materiali.
- Un edificio conta dal giorno in cui finiscono i lavori, anche se nessuno è lì a vederlo. I blocchi (`realm/Sites`)
  seguono i conti quando c'è un giocatore vicino. Ogni blocco viene posato una volta sola: quello che si rompe resta rotto.
- Gli edifici sono 13 file in `data/kingdoms/kingdoms/building`, scritti da `tools/make_data.py`.
- Il popolo non può costruire da solo, ma il sovrano può ordinare dal catalogo senza aspettare una proposta.
- Senza smeraldi per la manutenzione gli edifici perdono i bonus, ma nessuno si lamenta (regola del capitolo 24).

## Rimandato dalla tappa 3

- Mura e fortezze nuove: rifatte alla tappa 11. La tappa 6 aggiunge il torrione e il riparo dato da torri e caserme.
- L'aspetto degli edifici era semplice apposta: rifatto alla tappa 11.
- Con il tempo i regni IA ricchi costruiscono quasi tutto: le differenze di carattere si affinano alla tappa 7.

## Com'è fatta la tappa 4

- `army/` contiene le regole pure: `Army` (soldati, compagnie, contratti di un insediamento), `Formation`, `Offer`,
  `Temper` (il carattere di un comandante). `work/Military` le collega ai datapack, al tesoro e alla mappa.
- Ogni soldato ha un nome, un'unità e un'esperienza nei conti; `SoldierEntity` gli dà solo un corpo. `realm/Garrison`
  assegna i posti in città, `realm/Field` muove le compagnie in marcia.
- Una compagnia lontana marcia sui conti, alla velocità del più lento: la distanza costa tempo anche se nessuno guarda.
  Porta viveri per pochi giorni, si rifornisce nelle città del regno e senza cibo torna a casa da sola.
- Le unità sono 7 file in `data/kingdoms/kingdoms/unit`, scritti da `tools/make_data.py`.
- `Walls` fa passare le compagnie dalle porte e le fa girare intorno alle mura. Chi resta incastrato raggiunge gli altri.
- I re IA addestrano, formano compagnie, pattugliano e ingaggiano mercenari con le stesse regole del giocatore.
- I mercenari non occupano posti di guarnigione. Senza paga la lealtà crolla; a zero saccheggiano e diventano nemici.
- Richiamare spesso l'esercito non scontenta nessuno (regola del capitolo 24).
- Chi salva con una versione precedente ritrova lo stesso numero di soldati, con nomi e unità assegnati al momento.

## Rimandato dalla tappa 4

- Avamposti militari con le province, alla tappa 7. Soldati contro soldati e assedi: fatti alla tappa 6.
- Compagnie solo nell'Overworld: se il sovrano cambia dimensione lo aspettano dove sono.
- Le differenze tra i re IA nel guidare l'esercito si affinano alla tappa 7.

## Com'è fatta la tappa 5

- `rule/Trait` è il tratto unico di ogni cultura: numeri che le altre regole leggono (fanteria, cavalleria, provviste,
  legittimità, commercio...). Le culture diventeranno dati alla tappa 10, e i tratti con loro.
- `diplomacy/` contiene le regole pure. `Ledger` è il libro di tutto quello che i regni si sono promessi: fiducia tra due
  regni, reputazione di ognuno, trattati, offerte, contratti, carovane, strade. `Diplomat` pesa una proposta secondo
  personalità, fiducia, forza, distanza e reputazione; `Broker` giudica i contratti. `work/Diplomacy` e `work/Commerce`
  le collegano al mondo.
- Una proposta viaggia con un messaggero: più il regno è lontano, più ci mette. Davanti al re la risposta è immediata.
- La personalità sposta le decisioni, non le detta: anche un isolazionista firma con chi si è guadagnato fiducia.
- Un trattato si disdice con tre giorni di preavviso, o si tradisce: subito, con bottino, e tutti se lo ricordano.
- Un contratto è fatto di consegne vere: la merce lascia il magazzino, viaggia, viene pagata all'arrivo, e la carovana
  deve tornare a casa con l'incasso. Chi manca paga una penale; dopo tre volte il contratto salta.
- `travel/` trova le vie su celle di 64 blocchi lette dal generatore del mondo (`work/Atlas`), anche dove nessuno è mai
  stato: via terra attorno a mari e montagne, o via mare tra due porti. Le usano carovane, strade e compagnie in marcia.
- `realm/Caravans` muove tutto sui conti; vicino ai giocatori compaiono mercante e lama, o la barca, che non si salvano mai.
- Le strade si pagano all'inizio, avanzano di 400 blocchi al giorno e vengono posate (`realm/Roadworks`) solo nei chunk
  caricati, mai sopra qualcosa di costruito.
- Chi è protetto non può proteggere altri, e ha un solo protettore. Più trattati ha un re IA, meno ne cerca.
- Nei boschi la strada abbatte gli alberi che trova sul percorso, mai le case di tronchi.
- Il porto è l'unico edificio che ha bisogno di una riva (`coastal` nel datapack), con acqua aperta fino al mare.

## Rimandato dalla tappa 5

- Avamposti lungo le rotte con le province, alla tappa 7.
- I soldati attraversano l'acqua a nuoto o sui conti: niente navi da trasporto finché non servono agli assedi.
- Carovane solo nell'Overworld.
- Mai visto nel gioco un contratto via mare dall'inizio alla fine tra due porti costruiti: provati a parte il porto, la
  nave e le regole.

## Com'è fatta la tappa 6

- `war/` contiene le regole pure. `WarBook` è il libro delle guerre: chi combatte chi, motivi di rancore, tregue, assedi,
  occupazioni, stanchezza. `Battle` fa i conti di uno scontro, `Siege` quelli di una porta, `Warlord` pesa per un re IA se
  attaccare, se accorrere, quando trattare e quanto chiedere. `work/Wars` le collega ai regni, `work/Campaign` al campo.
- Si dichiara guerra sempre con un motivo. Più è giusto, meno reputazione si perde. Ogni trattato fra i due cade.
- Gli alleati vengono chiamati. I re IA decidono secondo fiducia, forza, distanza e stanchezza; un giocatore ha due giorni.
  Chi non viene perde alleanza e reputazione.
- Dove c'è un giocatore i soldati combattono davvero; altrove lo stesso scontro si decide sui conti, con gli stessi numeri.
- Una città minacciata chiude le porte. Gli assalitori le abbattono, e per prendere la città devono tenere la piazza per
  venti secondi con forze doppie dei difensori. Un sovrano presente di persona conta per sei soldati.
- Una città presa è occupata, non ancora conquistata: l'occupante ne incassa le tasse, il vecchio sovrano non può darle
  ordini. Solo la pace la fa passare di mano, con edifici e popolo, secondo le regole di cultura della tappa 1.
- La guerra finisce con la pace trattata, la resa, l'esercito distrutto, la capitale tenuta per tre giorni. Porte
  abbattute e città prese spostano l'andamento, che decide quanto l'altro è disposto a concedere. Poi dodici giorni di tregua.
- Perdere non scontenta il popolo: lo scontentano le guerre troppo frequenti (`weariness`).
- Il malcontento si vede prima della rivolta: scioperi, mercanti fermi, disertori, gente che parte.
- Una provincia che si ribella trascina le altre scontente, arma i contadini e apre una guerra civile, se la corona non la
  lascia andare.
- In `config/kingdoms.json`: `aiWars`, `warFrequency`, `peacefulDays` (giorni in cui nessun re IA attacca un giocatore appena
  incoronato).

## Rimandato dalla tappa 6

- Far costruire nuove cerchie di mura alle città che non le hanno: ancora da fare. Solo le città già murate hanno una porta
  da abbattere; nelle altre si combatte per strada.
- Macchine d'assedio e navi da trasporto.
- Prigionieri, riscatti e colpi di stato alla tappa 8, con la corte.
- Confini sulla mappa, province e avamposti alla tappa 7.
- La guerra lascia intatti gli edifici: danni e incendi si valutano con le strutture nuove.

## Com'è fatta la tappa 7

- `land/` contiene le regole pure. `Land` dice di chi è ogni punto del mondo: ogni città tiene la terra intorno a sé, più
  lontano se è grande, popolosa o capitale, e dove due regni arrivano con la stessa forza la terra è contesa. I confini sono
  mossi dal seme del mondo, e client e server li calcolano uguali senza mandarseli.
- `Deposit` sparge le ricchezze (valli fertili, foreste, cave, ferro, oro) secondo il terreno. Nelle terre di una città quei
  mestieri rendono di più, finché la terra non è contesa.
- Un avamposto (`Outpost`) allarga il confine, sfrutta una ricchezza, avvista i nemici e sfama le compagnie di passaggio. Costa
  monete, legno e pietra, poi una moneta al giorno. La gente lo propone, il sovrano decide: vale anche per i re IA.
- In guerra un avamposto cade se i nemici lo tengono per quaranta secondi senza difensori.
- Le province lontane pagano meno tasse (`Control`): contano distanza dalla capitale, strade, nostalgia del vecchio regno,
  avamposti.
- `rule/Statecraft` dà a ogni re IA un'intenzione (`Aim`): riprendersi, prosperare, commerciare, espandersi, armarsi,
  conquistare, difendersi. Nasce da carattere e situazione, dura giorni, e sposta tasse, mestieri, cantieri, esercito, trattati.
- Un regno senza soldi per molti giorni va in crisi. Se è grande, scontento e non ne esce, le città più lontane si ribellano.
- Il regno molto più forte di tutti gli altri è temuto: gli altri si fidano meno di lui.
- La terra contesa guasta i rapporti ed è un motivo di guerra in più. La frequenza delle guerre dei re IA resta quella di prima
  (`warFrequency`): l'autore non li vuole più aggressivi.
- La mappa (`MapScreen`, `MapCanvas`) è disegnata su pergamena in un altro thread. Il terreno arriva a fogli dal server
  (`work/Cartographer`), solo intorno a luoghi conosciuti.

## Rimandato dalla tappa 7

- Negli avamposti non si vede ancora gente: contano sui conti.
- Le carovane non hanno vantaggi a passare da un avamposto.
- Nuovi insediamenti fondati dai regni, scoperte di miniere e carestie: alla tappa 9, con gli eventi.
- I regni che nessuno ha mai avvicinato non esistono ancora nei conti: nascono quando un giocatore passa vicino.

## Com'è fatta la tappa 8

- `court/` contiene le regole pure: famiglia, nobili, congiure, matrimoni, fedi, spie, prigionieri. `work/Courts`, `Weddings`,
  `Prisons` e `Spies` le collegano al mondo. Tutto si salva nel `CourtBook`.
- La famiglia del sovrano cresce: un sovrano sposato ha figli, che dopo dieci giorni sono adulti. L'erede è quello nominato;
  se non c'è, il maggiore dei figli adulti.
- Quando il trono resta vuoto, l'erede sale subito. Senza erede c'è una crisi di successione: si fanno avanti parenti, nobili e
  case straniere imparentate. Chi perde può staccarsi con la sua città o pretendere il trono, e nasce un motivo di guerra.
- Ogni nobile rappresenta una città, ha un titolo (cavaliere, barone, conte, duca) e una lealtà verso il sovrano. La lealtà ha
  motivi che si leggono uno per uno: legittimità, rango, tasse, guerre, umore del popolo, parentela, fede, nobili in cella.
- Un nobile sleale può congiurare, e un ufficiale può preparare un colpo di stato se l'esercito è poco fedele. Le guardie di
  palazzo la scoprono prima; l'arresto la ferma. Se riesce cambia il sovrano, il regno resta. `coups` nella configurazione.
- Le sconfitte, la poca manutenzione e i richiami frequenti non sono mai motivi di malcontento, neppure per i nobili: conta
  solo quanto spesso si va in guerra.
- Un matrimonio lega due casate: più fiducia fra i regni, e uno scandalo se poi si fanno guerra.
- Cinque fedi. Una fede comune avvicina i regni, una fede imposta converte le città più in fretta ma le scontenta.
- Le spie osservano, rubano, bruciano scorte, corrompono, liberano. Se vengono scoperte finiscono in cella e i rapporti peggiorano.
- I prigionieri vengono dalle città cadute, dalle spie e dalle congiure: si liberano, si riscattano o si condannano. La pace li
  rimanda a casa.
- Assedi corretti: chi resta fuori dalla piazza non la difende, e più a lungo gli assalitori la tengono meno superiorità serve
  (da 2 a 1,1 volte in due minuti). Prima un difensore nascosto poteva bloccare tutto per sempre.
- I re IA seguono le stesse regole (`aiSpies` per le loro spie). Le guerre non sono più frequenti di prima.

## Rimandato dalla tappa 8

- I prigionieri e le spie non si vedono nel mondo: stanno nella pagina Corte.
- Non ci sono cerimonie per nozze e incoronazioni, né templi: gli edifici di culto potranno venire con le strutture nuove.

## Com'è fatta la tappa 9

- `progress/` contiene le regole pure: tecnologie, ricerca, eventi. `work/Scholars`, `Wonders`, `Events` e `realm/Raids`,
  `Colonies` le collegano al mondo. Tutto si salva nel `ProgressBook`.
- Tecnologie ed eventi sono file di dati (`technology`, `event`), come mestieri ed edifici. Edifici e unità dicono nel loro file
  quale tecnologia serve (`technology`).
- Il sovrano sceglie cosa studiare e paga una volta sola. Poi contano abitanti, umore e biblioteche. Alleati e soci di commercio
  che sanno già una cosa la rendono meno cara. Le città grandi partono già con qualche conoscenza, e chi ha già un
  edificio sa come si fa.
- Una meraviglia (`wonder` nel file dell'edificio) è unica al mondo: la tiene chi la finisce per primo, agli altri tornano soldi e
  materiali. Un regno ne costruisce una alla volta. I suoi effetti valgono in tutte le città del regno, e chi conquista la città
  conquista anche la meraviglia. Il monumento alla vittoria chiede di aver vinto una guerra.
- Gli eventi dipendono dalla città: livello, abitanti, umore, posto libero. Edifici e conoscenze li rendono più rari e più
  leggeri. Dopo un evento la città sta tranquilla per qualche giorno. Le epidemie viaggiano con il commercio.
- I banditi arrivano davvero se c'è qualcuno a vederli; altrimenti decidono i numeri (soldati, riparo, abitanti).
- Un avamposto pronto può diventare un villaggio, con un sì del sovrano: famiglie, materiali e cibo partono dalla città madre.
- I re IA studiano secondo il carattere, sognano meraviglie se sono ricchi, aiutano le città colpite, fondano villaggi.
- In `config/kingdoms.json`: `events`, `eventFrequency`, `researchSpeed`.

## Rimandato dalla tappa 9

- I villaggi fondati nascono di livello 0 e restano dello stesso livello: nessun insediamento cambia ancora livello.
- Incendi e carestie contano sui conti e si leggono, ma non bruciano case né seccano i campi: da valutare con le strutture nuove.
- Le forme delle meraviglie erano provvisorie: riviste alla tappa 11.

## Com'è fatta la tappa 10

- `rule/Catalogue` tiene le cose che il mondo chiama per nome e i datapack descrivono: c'è un solo oggetto per nome, così si
  confronta con `==` come un enum, e un nome senza più il suo datapack continua a esistere con le usanze reali. `Culture` e
  `Faith` lo usano. I file della mod si leggono subito dal jar, quelli dei datapack all'apertura del mondo (`work/Ways`), sul
  server e su ogni client.
- Le culture della mod hanno esattamente i valori di prima: sono uscite dal codice con uno script.
- `api/` è la sola parte promessa agli addon. Gli eventi delle cronache partono al più un secondo dopo, in ordine.
- `LongScenario` (`-Pscenario=long`) mette in gioco tutti i regni di una zona e fa passare 240 giorni: tempo speso, tesoro,
  umore, popolazione, guerre. Prova anche l'addon di esempio e che nessuno possa dare ordini alle città degli altri.
- Con 71 regni un tick costa circa 7 ms; il passaggio del giorno è sceso da 400 a 120 ms. Il primo giorno dopo
  l'apertura del mondo costa circa un secondo, perché si disegna la mappa delle terre.
- Bilanciamento: meno case per insediamento (3 più una per livello), così un borgo non supera una città; i re IA fondano meno
  villaggi, al massimo il livello della capitale più uno; la legittimità si ferma dove dice l'umore della gente, e solo chi
  è davvero contento dà il 100%.
- Si può costruire nei boschi: gli alberi sul posto vengono abbattuti, anche la chioma che resterebbe sopra il tetto. Le
  case di tronchi dei giocatori non si toccano: contano come alberi solo i tronchi con foglie cresciute da sole.

- Trovato e corretto un difetto della 0.9.0 e delle precedenti: due soldati con le spade incrociate quando la guerra finiva
  facevano cadere il gioco (`SoldierEntity.isEnemy`). Chi chiede a un altro chi ha di mira usi `getTargetUnchecked`.

## Rimandato dalla tappa 10

- Server dedicato mai avviato: chiede di accettare l'EULA di Minecraft, decisione dell'autore. Il codice del client sta in una
  parte separata, che il server non carica, e due sovrani insieme sono provati nello stesso mondo.
- Due giocatori veri collegati insieme non sono mai stati provati.
- La compatibilità è controllata con il registro di gioco dell'autore (una sessantina di mod, nessun errore con la 0.8.0); con
  la 0.10.0 lo dirà la prima partita.
- Il tasto G (chiama le compagnie) è anche quello delle "azioni rapide" vanilla, che nel gioco normale non fanno nulla.

## Com'è fatta la tappa 11

- `CastleDesign` elenca i nove modi di costruire. La cultura dice quale usa (voce `castle`): da lì dipendono castello, mura,
  case, mercato, meraviglie, statue, lampioni e strade. Una cultura di un addon senza modo suo tiene i disegni semplici di prima.
- `CastleArt` e `CastleKit` contengono gli attrezzi: tetti curvi (`drape`, `swept`), cupole, torri tonde, chiome, rampicanti.
  Sopra ci stanno `CastleStyles`, `WallStyles`, `HouseStyles` e `TownStyles`, con una classe per popolo.
- Chi disegna non deve mai usare numeri a caso: lo stesso pezzo viene disegnato da più thread, un chunk alla volta. C'è `roll`.
- Nei muri niente pietra grezza, andesite, granito, diorite, tufo o ardesia profonda: la generazione del mondo ci mette i minerali.
- Le case vanilla dei villaggi nuovi vengono sostituite da `CottagePiece`, con gli stessi letti e mestieri; i lampioni vanilla da
  `OrnamentPiece`. Statue e lampioni in più li mette `VillagePlanner.adorn`, solo su terreno asciutto e libero.
- La fortezza inespugnabile è fatta con gli stessi pezzi delle mura di città (`KingdomPiece.include`).
- Prove: `-Pscenario=castles`, `walls`, `houses`, `wonders`, tutte con `-Ponly=royal,nordic,...`. Entrano davvero negli edifici
  e contano i posti dove si può stare, poi fotografano. `tour` guarda i villaggi in un mondo vero.

## Rimandato dalla tappa 11

- Il mondo già esplorato resta com'era: le forme nuove si vedono nei villaggi generati da qui in poi e negli edifici costruiti
  da qui in poi.
- Fattorie, recinti degli animali e piazze centrali dei villaggi sono ancora quelli vanilla.
- Danni di guerra e incendi sugli edifici, e insediamenti che cambiano livello: mai decisi.

## Ripasso generale (0.12.0)

- Il registro ha un indice laterale. `net/Notice` raccoglie tutto quello che aspetta il sovrano e dice a quale pagina porta: chi
  aggiunge una cosa da decidere aggiunge lì la sua voce, e numeri, elenco e biglietto del mattino la mostrano da soli.
- `net/Herald` manda le notizie del mattino; `Chronicle.linked` rende cliccabili quelle in chat.
- `config/Setting` elenca le regole che si cambiano dal gioco; `ClientOptions` le preferenze di chi gioca.
- `realm/Milestones` assegna i progressi di Minecraft (file da `make_data.py`, testi da `make_lang.py`).
- Siniscalco: `Realm.steward`. Usa gli stessi ragionamenti dei re IA, ma non rifiuta e non cambia specializzazione.
- Nomi: `Government.rename`. Due regni o due città non possono chiamarsi uguale, perché ordini e notizie vanno per nome.
- Prova: `-Pscenario=menu` sfoglia ogni pagina con mouse e tastiera, anche con l'interfaccia ingrandita.

## Rimasto aperto dalla tappa 1

- Non tutte le culture e i livelli sono stati controllati con le foto (`bash tools/game.sh -Pscenario=tour -Pregions=7 -Pphotos=14`).
- Server dedicato e multiplayer mai provati: il server chiede di accettare l'EULA, decisione dell'autore.
- Il jar deve accettare Fabric Loader 0.19.3 e Fabric API 0.161.0, le versioni installate dall'autore.
