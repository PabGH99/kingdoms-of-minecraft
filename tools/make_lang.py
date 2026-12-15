"""Single source for all texts: key, Italian, English. Run from the project root: python tools/make_lang.py"""
import json
import os
import re
import sys

TEXTS = """
key.category.kingdoms.kingdoms | Kingdoms of Minecraft | Kingdoms of Minecraft
key.kingdoms.register | Apri il registro reale | Open the royal register
key.kingdoms.rally | Raduna o ferma le compagnie vicine | Rally or halt the companies nearby

item.kingdoms.crown | Corona | Crown
item.kingdoms.crown.of | Corona di %s | Crown of %s
item.kingdoms.crown.bound | Chi la indossa governa il regno | Whoever wears it rules the realm
item.kingdoms.crown.unbound | Non appartiene a nessun regno | Belongs to no realm
block.kingdoms.throne | Trono | Throne
block.kingdoms.warehouse | Banco del magazzino | Warehouse desk
block.kingdoms.goods | Merci del magazzino | Warehouse goods
entity.kingdoms.worker | Lavoratore | Worker
entity.kingdoms.king | Re | King
entity.kingdoms.king.titled | Re %s | King %s
entity.kingdoms.soldier | Soldato | Soldier
entity.kingdoms.captain | Capitano %s | Captain %s
entity.kingdoms.general | Generale %s | General %s
entity.kingdoms.seat | Seduta | Seat

culture.kingdoms.royal | Regale | Royal
culture.kingdoms.royal.description | Pietra chiara, tetti di quercia e grandi campi. Produce più cibo. | Pale stone, oak roofs and wide fields. Produces more food.
culture.kingdoms.nordic | Nordica | Nordic
culture.kingdoms.nordic.description | Sale di legno scuro tra neve e abeti. Produce molto legname e un po' più ferro. | Dark timber halls among snow and spruce. Produces plenty of wood and some extra iron.
culture.kingdoms.desert | Desertica | Desert
culture.kingdoms.desert.description | Mura di arenaria sotto il sole. Ottima pietra, poco legname. | Sandstone walls under the sun. Excellent stone, little wood.
culture.kingdoms.tropical | Tropicale | Tropical
culture.kingdoms.tropical.description | Giungla e bambù. Molto legname e cibo, meno pietra e ferro. | Jungle wood and bamboo. Plenty of wood and food, less stone and iron.
culture.kingdoms.tribal | Tribale | Tribal
culture.kingdoms.tribal.description | Acacia e terracotta della savana. Più cibo e un po' più ferro. | Acacia and terracotta of the savanna. More food and a little more iron.
culture.kingdoms.swamp | Delle paludi | Swamp
culture.kingdoms.swamp.description | Mangrovie e mattoni di fango. Più legname e cibo, meno pietra e ferro. | Mangrove and mud bricks. More wood and food, less stone and iron.
culture.kingdoms.mining | Mineraria | Mining
culture.kingdoms.mining.description | Scavata nella roccia rossa. Moltissimo ferro e pietra, poco cibo e legname. | Carved out of red rock. A great deal of iron and stone, little food and wood.
culture.kingdoms.sylvan | Silvestre | Sylvan
culture.kingdoms.sylvan.description | Betulla e muschio nel cuore del bosco. Tantissimo legname, meno pietra. | Birch and moss in the heart of the woods. A great deal of wood, less stone.
culture.kingdoms.maritime | Marittima | Maritime
culture.kingdoms.maritime.description | Pietra bianca e tetti verde mare. Più cibo dalla pesca, meno pietra. | White stone and sea-green roofs. More food from fishing, less stone.

level.kingdoms.0 | Villaggio | Village
level.kingdoms.1 | Villaggio con torre | Towered village
level.kingdoms.2 | Borgo presidiato | Garrisoned town
level.kingdoms.3 | Città murata | Walled city
level.kingdoms.4 | Superpotenza | Superpower

personality.kingdoms.peaceful | Pacifico | Peaceful
personality.kingdoms.expansionist | Espansionista | Expansionist
personality.kingdoms.mercantile | Commerciale | Mercantile
personality.kingdoms.militarist | Militarista | Militarist
personality.kingdoms.isolationist | Isolazionista | Isolationist
personality.kingdoms.opportunist | Opportunista | Opportunist
personality.kingdoms.ambitious | Ambizioso | Ambitious
personality.kingdoms.defensive | Difensivo | Defensive

tax.kingdoms.none | Nessuna | None
tax.kingdoms.low | Basse | Low
tax.kingdoms.normal | Normali | Normal
tax.kingdoms.high | Alte | High
tax.kingdoms.crushing | Schiaccianti | Crushing

resource.kingdoms.food | Cibo | Food
resource.kingdoms.wood | Legno | Wood
resource.kingdoms.stone | Pietra | Stone
resource.kingdoms.iron | Ferro | Iron
resource.kingdoms.tools | Attrezzi | Tools

priority.kingdoms.very_low | Molto bassa | Very low
priority.kingdoms.normal | Normale | Normal
priority.kingdoms.high | Alta | High
priority.kingdoms.urgent | Urgente | Urgent

grade.kingdoms.novice | Novizio | Novice
grade.kingdoms.apprentice | Apprendista | Apprentice
grade.kingdoms.skilled | Abile | Skilled
grade.kingdoms.expert | Esperto | Expert
grade.kingdoms.master | Maestro | Master

profession.kingdoms.none | Senza mestiere | Without a trade
profession.kingdoms.unknown | Mestiere sconosciuto | Unknown trade
profession.kingdoms.unknown.plural | Mestiere sconosciuto | Unknown trade
profession.kingdoms.farmer | Contadino | Farmer
profession.kingdoms.farmer.plural | Contadini | Farmers
profession.kingdoms.farmer.reaper | Mietitore | Reaper
profession.kingdoms.farmer.ploughman | Aratore | Ploughman
profession.kingdoms.breeder | Allevatore | Breeder
profession.kingdoms.breeder.plural | Allevatori | Breeders
profession.kingdoms.breeder.shepherd | Pastore | Shepherd
profession.kingdoms.breeder.butcher | Norcino | Butcher
profession.kingdoms.fisher | Pescatore | Fisher
profession.kingdoms.fisher.plural | Pescatori | Fishers
profession.kingdoms.fisher.netmaker | Retaio | Netmaker
profession.kingdoms.fisher.sailor | Navigatore | Sailor
profession.kingdoms.lumberjack | Boscaiolo | Lumberjack
profession.kingdoms.lumberjack.plural | Boscaioli | Lumberjacks
profession.kingdoms.lumberjack.feller | Abbattitore | Feller
profession.kingdoms.lumberjack.ranger | Battitore dei boschi | Ranger
profession.kingdoms.miner | Minatore | Miner
profession.kingdoms.miner.plural | Minatori | Miners
profession.kingdoms.miner.ironfinder | Cercatore di ferro | Iron finder
profession.kingdoms.miner.caver | Speleologo | Caver
profession.kingdoms.mason | Muratore | Mason
profession.kingdoms.mason.plural | Muratori | Masons
profession.kingdoms.mason.quarryman | Cavatore | Quarryman
profession.kingdoms.mason.stonecutter | Scalpellino | Stonecutter
profession.kingdoms.smith | Fabbro | Smith
profession.kingdoms.smith.plural | Fabbri | Smiths
profession.kingdoms.smith.armourer | Armaiolo | Armourer
profession.kingdoms.smith.thrifty | Parsimonioso | Thrifty hand
profession.kingdoms.merchant | Mercante | Merchant
profession.kingdoms.merchant.plural | Mercanti | Merchants
profession.kingdoms.merchant.haggler | Contrattatore | Haggler
profession.kingdoms.merchant.shopkeeper | Bottegaio | Shopkeeper
profession.kingdoms.guard | Guardia | Guard
profession.kingdoms.guard.plural | Guardie | Guards
profession.kingdoms.guard.watchman | Vedetta | Watchman
profession.kingdoms.guard.peacekeeper | Paciere | Peacekeeper
profession.kingdoms.builder | Costruttore | Builder
profession.kingdoms.builder.plural | Costruttori | Builders
profession.kingdoms.builder.carpenter | Carpentiere | Carpenter
profession.kingdoms.builder.foreman | Capomastro | Foreman

unit.kingdoms.unknown | Soldato sconosciuto | Unknown soldier
unit.kingdoms.unknown.plural | Soldati sconosciuti | Unknown soldiers
unit.kingdoms.unknown.description | Il suo pacchetto di dati non è più installato | Its data pack is no longer installed
unit.kingdoms.recruit | Recluta | Recruit
unit.kingdoms.recruit.plural | Reclute | Recruits
unit.kingdoms.recruit.description | Gente del posto con una spada di pietra. Da qui partono tutti. | Locals with a stone sword. Everybody starts here.
unit.kingdoms.swordsman | Spadaccino | Swordsman
unit.kingdoms.swordsman.plural | Spadaccini | Swordsmen
unit.kingdoms.swordsman.description | Fanteria in cotta di maglia: tiene la linea davanti agli arcieri. | Infantry in mail: holds the line in front of the archers.
unit.kingdoms.archer | Arciere | Archer
unit.kingdoms.archer.plural | Arcieri | Archers
unit.kingdoms.archer.description | Colpisce da lontano e indietreggia se il nemico si avvicina. | Strikes from afar and falls back when the enemy comes close.
unit.kingdoms.cavalry | Cavaliere | Horseman
unit.kingdoms.cavalry.plural | Cavalleria | Cavalry
unit.kingdoms.cavalry.description | Veloce, insegue lontano e colpisce più forte in carica. Ogni cavallo vuole un posto in scuderia. | Fast, pursues far and hits harder at a charge. Every horse needs a place in the stables.
unit.kingdoms.royal_guard | Guardia reale | Royal guard
unit.kingdoms.royal_guard.plural | Guardie reali | Royal guards
unit.kingdoms.royal_guard.description | Solo nella capitale: sorveglia il trono e scorta il sovrano. | Only in the capital: watches over the throne and escorts the sovereign.
unit.kingdoms.crossbowman | Balestriere mercenario | Mercenary crossbowman
unit.kingdoms.crossbowman.plural | Balestrieri mercenari | Mercenary crossbowmen
unit.kingdoms.crossbowman.description | Pillager che combattono per chi paga, finché paga. | Pillagers who fight for whoever pays, as long as they pay.
unit.kingdoms.marauder | Predone mercenario | Mercenary marauder
unit.kingdoms.marauder.plural | Predoni mercenari | Mercenary marauders
unit.kingdoms.marauder.description | Asce grosse e poche domande. Meglio pagarli puntuali. | Big axes and few questions. Better pay them on time.

experience.kingdoms.green | Inesperto | Green
experience.kingdoms.trained | Addestrato | Trained
experience.kingdoms.seasoned | Navigato | Seasoned
experience.kingdoms.veteran | Veterano | Veteran
experience.kingdoms.elite | Scelto | Elite

temper.kingdoms.bold | Audace | Bold
temper.kingdoms.bold.description | I suoi colpiscono più forte e inseguono più lontano | Their people hit harder and pursue further
temper.kingdoms.steady | Saldo | Steady
temper.kingdoms.steady.description | I suoi resistono di più e non lasciano la formazione | Their people last longer and keep their formation
temper.kingdoms.stern | Severo | Stern
temper.kingdoms.stern.description | I suoi si addestrano più in fretta | Their people train faster
temper.kingdoms.swift | Svelto | Swift
temper.kingdoms.swift.description | I suoi marciano più veloci | Their people march faster
temper.kingdoms.caring | Premuroso | Caring
temper.kingdoms.caring.description | I suoi stanno meglio in salute e fanno durare i viveri | Their people stay healthier and make provisions last

order.kingdoms.garrison | In città | In town
order.kingdoms.garrison.command | Rientrate | Go home
order.kingdoms.garrison.hint | Tornano in città a piedi e riprendono i loro posti di guardia. | They walk back to town and take up their posts again.
order.kingdoms.patrol | Pattuglia | On patrol
order.kingdoms.patrol.command | Pattugliate | Patrol
order.kingdoms.patrol.hint | Girano attorno alle mura: danno sicurezza alla gente e imparano più in fretta. | They walk around the walls: people feel safer and they learn faster.
order.kingdoms.follow | Al seguito | Following
order.kingdoms.follow.command | Seguitemi | Follow me
order.kingdoms.follow.hint | Ti seguono ovunque e attaccano chi attacchi. Tasto rapido: G. | They follow you anywhere and attack whoever you attack. Shortcut: G.
order.kingdoms.hold | Fermi sul posto | Holding
order.kingdoms.hold.command | Qui | Hold here
order.kingdoms.hold.hint | Vanno dove sei adesso e restano lì, rivolti dove guardi tu. | They go where you are now and stay there, facing the way you look.
order.kingdoms.march | In marcia | Marching
order.kingdoms.march.hint | Marciano fino a un altro tuo insediamento. La distanza conta: portano viveri per pochi giorni. | They march to another settlement of yours. Distance matters: they carry food for a few days.

formation.kingdoms.line | Linea | Line
formation.kingdoms.line.description | Fanteria davanti, arcieri dietro, cavalleria ai lati | Infantry in front, archers behind, cavalry on the flanks
formation.kingdoms.column | Colonna | Column
formation.kingdoms.column.description | Due per due: la più comoda per marciare | Two by two: the handiest on the march
formation.kingdoms.wedge | Cuneo | Wedge
formation.kingdoms.wedge.description | A punta, cavalleria in testa: per sfondare | Pointed, cavalry at the head: to break through
formation.kingdoms.ring | Cerchio | Ring
formation.kingdoms.ring.description | Fanteria tutt'intorno, arcieri al centro | Infantry all around, archers in the middle
formation.kingdoms.loose | Sparsi | Loose
formation.kingdoms.loose.description | Lontani tra loro, contro frecce ed esplosioni | Far apart, against arrows and explosions

unrest.kingdoms.calm | Tranquillo | Calm
unrest.kingdoms.grumbling | Malumore | Grumbling
unrest.kingdoms.protests | Proteste | Protests
unrest.kingdoms.revolt | In rivolta | In revolt

gui.kingdoms.register | Registro reale | Royal register
gui.kingdoms.realm_of | Regno di %s | Realm of %s
gui.kingdoms.empire_of | Impero di %s | Empire of %s
gui.kingdoms.ruled_by | Governato da Re %s | Ruled by King %s
gui.kingdoms.ruled_by_player | Governato da %s | Ruled by %s
gui.kingdoms.vacant | Trono vacante: successore tra %s giorni | Empty throne: successor in %s days
gui.kingdoms.no_ruler | trono vacante | empty throne
gui.kingdoms.day | Giorno %s | Day %s
gui.kingdoms.tab.realm | Regno | Realm
gui.kingdoms.tab.settlements | Città | Towns
gui.kingdoms.tab.economy | Economia | Economy
gui.kingdoms.tab.work | Lavoro | Work
gui.kingdoms.tab.build | Edifici | Building
gui.kingdoms.tab.army | Esercito | Army
gui.kingdoms.tab.world | Mondo | World
gui.kingdoms.tab.chronicle | Cronaca | Chronicle
gui.kingdoms.capital | Capitale | Capital
gui.kingdoms.culture | Cultura | Culture
gui.kingdoms.treasury | Tesoro | Treasury
gui.kingdoms.coins | %s smeraldi | %s emeralds
gui.kingdoms.secret | segreto | secret
gui.kingdoms.population | Popolazione | Population
gui.kingdoms.soldiers | Soldati | Soldiers
gui.kingdoms.settlements | Insediamenti | Settlements
gui.kingdoms.temperament | Carattere | Temperament
gui.kingdoms.satisfaction | Soddisfazione del popolo | Popular satisfaction
gui.kingdoms.legitimacy | Legittimità del sovrano | Ruler's legitimacy
gui.kingdoms.need_throne | Per usare il tesoro o riforgiare la corona vai davanti al trono della capitale. | Stand before the throne of your capital to use the treasury or reforge the crown.
gui.kingdoms.visitor | Solo chi governa può leggere i conti del regno. Chi uccide il re e ne indossa la corona prende il suo posto. | Only the ruler may read the realm's books. Whoever slays the king and wears his crown takes his place.
gui.kingdoms.position | X %s  Z %s | X %s  Z %s
gui.kingdoms.make_capital | Rendi capitale | Make capital
gui.kingdoms.reforge | Riforgia corona | Reforge crown
gui.kingdoms.abdicate | Abdica | Abdicate
gui.kingdoms.culture.button | Cultura | Culture
gui.kingdoms.govern | Nomi e siniscalco | Names and steward
gui.kingdoms.govern.hint | Cambia nome al regno e alle città, e scegli cosa lasciar decidere al siniscalco | Rename the realm and its towns, and choose what the steward may decide
gui.kingdoms.govern.name | Nome | Name
gui.kingdoms.govern.rename | Rinomina | Rename
gui.kingdoms.govern.realm | Nome del regno | Name of the realm
gui.kingdoms.govern.town | Nome della città | Name of the town
gui.kingdoms.steward | Il siniscalco pensa a | The steward sees to
gui.kingdoms.steward.build | Autorizzare le costruzioni | Approving buildings
gui.kingdoms.steward.build.hint | Approva le proposte sensate quando il tesoro lo permette. Le altre le lascia a te. | Approves sensible proposals when the treasury allows. The rest he leaves to you.
gui.kingdoms.steward.study | Scegliere cosa studiare | Choosing what to study
gui.kingdoms.steward.study.hint | Quando i dotti sono fermi sceglie lui la prossima ricerca | When the scholars are idle he picks what comes next
gui.kingdoms.steward.note | Decide una volta al giorno, con giudizio. | He decides once a day, with good sense.
message.kingdoms.name.short | Il nome deve avere almeno %s lettere | The name needs at least %s letters
message.kingdoms.name.taken | %s esiste già: scegli un altro nome | %s exists already: choose another name
gui.kingdoms.abdicate.confirm | Sicuro? Abdica | Sure? Abdicate
gui.kingdoms.taxes | Tasse | Taxes
gui.kingdoms.deposit | Versa %s | Deposit %s
gui.kingdoms.withdraw | Preleva %s | Withdraw %s
gui.kingdoms.no_report | Il primo resoconto arriva domani. | The first report arrives tomorrow.
gui.kingdoms.report.food | Cibo ieri | Food yesterday
gui.kingdoms.report.taxes | Tasse incassate | Taxes raised
gui.kingdoms.report.trade | Commercio | Trade
gui.kingdoms.report.wages | Paghe e fondi | Wages and funds
gui.kingdoms.report.upkeep | Manutenzione | Maintenance
gui.kingdoms.report.works | Spesi in cantieri | Spent on building
gui.kingdoms.report.mood_tax | Umore: tasse | Mood: taxes
gui.kingdoms.report.mood_hunger | Umore: fame | Mood: hunger
gui.kingdoms.report.mood_wages | Umore: paghe | Mood: wages
gui.kingdoms.report.mood_order | Umore: guardie | Mood: guards
gui.kingdoms.work.title | %s: %s lavoratori | %s: %s workers
gui.kingdoms.work.trade | Mestiere | Trade
gui.kingdoms.work.wanted | Desiderati | Wanted
gui.kingdoms.work.priority | Priorità | Priority
gui.kingdoms.work.funding | Fondi | Funds
gui.kingdoms.work.expedition | Viaggi | Trips
gui.kingdoms.work.staff | %s su %s | %s of %s
gui.kingdoms.work.away | (%s via) | (%s away)
gui.kingdoms.work.auto | auto | auto
gui.kingdoms.work.wanted.hint | Quanti ne vorresti. È un obiettivo: la gente si sposta un po' alla volta. Clicca sul numero per lasciar decidere al popolo. | How many you would like. It is a goal: people change trade little by little. Click the number to let the people decide.
gui.kingdoms.work.priority.hint | Clicca per cambiare. I mestieri con priorità alta ricevono lavoratori per primi. | Click to change. Trades with high priority are staffed first.
gui.kingdoms.work.funding.hint | Smeraldi spesi ogni giorno dal tesoro per far rendere di più questo mestiere. | Emeralds spent every day from the treasury to make this trade more productive.
gui.kingdoms.work.send | Manda | Send
gui.kingdoms.work.send.hint | Manda subito i migliori %s in spedizione verso una zona ricca lontana. Tornano dopo qualche giorno con il carico. | Send the best %s at once on an expedition to a rich area far away. They return in a few days with their load.
gui.kingdoms.work.warehouse.hint | Apri i conti del magazzino: scorte, obiettivi, depositi e prelievi. | Open the books of the warehouse: stock, goals, deposits and withdrawals.
gui.kingdoms.work.detail.grade | %s: %s | %s: %s
gui.kingdoms.work.detail.made | Raccolto vicino ieri: %s | Gathered nearby yesterday: %s
gui.kingdoms.work.detail.places | Posti di lavoro vicini: %s | Places to work nearby: %s
gui.kingdoms.work.detail.land | Risorse rimaste nei dintorni: %s | Resources left in the surroundings: %s
gui.kingdoms.work.tired | Per oggi basta cambi: gli altri nei prossimi giorni. | Enough changes today: the rest in the coming days.
gui.kingdoms.work.quiet | Il popolo non ha richieste. | The people have no requests.
gui.kingdoms.work.request.hands | Manca %s: più %s? | %s is short: more %s?
gui.kingdoms.work.request.expedition | Manca %s: spedizione di %s? | %s is short: expedition of %s?
gui.kingdoms.work.approve | Approva | Approve
gui.kingdoms.work.approve.hint | Il popolo propone, tu decidi: senza la tua approvazione non succede nulla. | The people propose, you decide: nothing happens without your approval.
gui.kingdoms.work.parties | Spedizioni in corso: %s, persone in viaggio: %s | Expeditions under way: %s, people away: %s
gui.kingdoms.work.party | %s (%s) a X %s Z %s, giorni al ritorno: %s | %s (%s) at X %s Z %s, days until return: %s
gui.kingdoms.build.part.sites | Cantieri | Sites
gui.kingdoms.build.part.buildings | Costruiti | Standing
gui.kingdoms.build.part.offers | Catalogo | Catalogue
gui.kingdoms.build.part.paths | Specializzazione | Specialization
gui.kingdoms.build.leveled | %s, livello %s | %s, level %s
gui.kingdoms.build.count | %s su %s | %s of %s
gui.kingdoms.build.status | %s: %s costruttori, cantieri aperti: %s, proposte: %s | %s: %s builders, open sites: %s, proposals: %s
gui.kingdoms.build.status.buildings | %s: %s edifici, manutenzione %s al giorno | %s: %s buildings, maintenance %s a day
gui.kingdoms.build.status.offers | Ordina tu cosa costruire a %s | Order what to build in %s yourself
gui.kingdoms.build.status.focus | %s, specializzazione: %s | %s, specialization: %s
gui.kingdoms.build.status.shift | %s diventa %s: %s giorni, persone adatte %s su %s | %s is turning %s: %s days, suitable people %s of %s
gui.kingdoms.build.empty.sites | Nessun cantiere e nessuna proposta. Il popolo propone quando gli manca qualcosa; dal Catalogo puoi ordinare tu. | No building sites and no proposals. The people propose when they lack something; you can order from the Catalogue yourself.
gui.kingdoms.build.empty.buildings | Ancora niente di costruito qui, oltre al villaggio di partenza. | Nothing built here yet, besides the original village.
gui.kingdoms.build.approve | Autorizza | Authorise
gui.kingdoms.build.approve.hint | Paga gli smeraldi, mette da parte i materiali e chiama i costruttori. | Pays the emeralds, sets the materials aside and calls the builders.
gui.kingdoms.build.refuse | Rifiuta | Refuse
gui.kingdoms.build.refuse.hint | Non se ne parla più per un po' di giorni. | Nobody brings it up again for some days.
gui.kingdoms.build.order | Costruisci | Build
gui.kingdoms.build.improve | Migliora | Improve
gui.kingdoms.build.cancel | Annulla | Call off
gui.kingdoms.build.cancel.hint | Ferma i lavori. Torna tutto quello che non è ancora stato usato. | Stops the work. Whatever has not been used yet comes back.
gui.kingdoms.build.adopt | Adotta | Adopt
gui.kingdoms.build.current | Attuale | Current
gui.kingdoms.build.state.queued | in attesa del suo turno | waiting for its turn
gui.kingdoms.build.state.nobody | nessun costruttore | no builders
gui.kingdoms.build.state.missing | manca %s | short of %s
gui.kingdoms.build.state.working | al lavoro | under way
gui.kingdoms.build.cost.coins | Smeraldi: %s | Emeralds: %s
gui.kingdoms.build.cost.labour | Lavoro: %s giornate, fino a %s costruttori | Work: %s days, up to %s builders
gui.kingdoms.build.cost.upkeep | Manutenzione: %s smeraldi al giorno | Maintenance: %s emeralds a day
gui.kingdoms.build.cost.days | Servono %s giorni e %s persone nei mestieri adatti | Takes %s days and %s people in suitable trades
gui.kingdoms.build.cost.structure | Serve prima uno di questi edifici: %s | Needs one of these buildings first: %s
gui.kingdoms.build.focus.bonus | Mestieri favoriti: resa +15%%, più richiesti. Edifici adatti: costano il 15%% in meno. | Favoured trades: +15%% output, more sought after. Suitable buildings: 15%% cheaper.
gui.kingdoms.build.position | Si trova a X %s Z %s | It is at X %s Z %s
gui.kingdoms.build.position.none | Il posto si sceglie quando vai a %s | The place is chosen when you visit %s
gui.kingdoms.build.effect.housing | Abitanti ospitati: %s | People housed: %s
gui.kingdoms.build.effect.storage | Spazio in più, %s: %s | Extra room, %s: %s
gui.kingdoms.build.effect.places | Posti di lavoro, %s: +%s | Workplaces, %s: +%s
gui.kingdoms.build.effect.output | Resa, %s: %s | Output, %s: %s
gui.kingdoms.build.effect.garrison | Soldati in più: %s | Extra soldiers: %s
gui.kingdoms.build.effect.comfort | Umore abituale: %s | Usual mood: %s
gui.kingdoms.build.effect.growth | Crescita della popolazione: %s | Population growth: %s
gui.kingdoms.build.effect.learning | Velocità con cui si impara: %s | Learning speed: %s
gui.kingdoms.build.effect.taxes | Tasse: %s | Taxes: %s
gui.kingdoms.build.effect.training | Addestramento dei soldati: %s | Training of soldiers: %s
gui.kingdoms.build.effect.stables | Posti per cavalli da guerra: %s | Room for war horses: %s
gui.kingdoms.build.effect.rations | Giorni di viveri in più per le compagnie: %s | Extra days of food for companies: %s
gui.kingdoms.build.effect.sites | Cantieri insieme: +%s | Sites at once: +%s
gui.kingdoms.build.obstacle.level | L'insediamento è troppo piccolo | The settlement is too small
gui.kingdoms.build.obstacle.limit | Qui ce ne sono già abbastanza | There are enough of these here
gui.kingdoms.build.obstacle.coins | Il tesoro non ha abbastanza smeraldi | Not enough emeralds in the treasury
gui.kingdoms.build.obstacle.materials | Il magazzino non ha abbastanza materiali | Not enough materials in the warehouse
gui.kingdoms.build.obstacle.queue | Troppi cantieri aperti | Too many open sites
gui.kingdoms.build.obstacle.busy | Non si può fare adesso | Not possible right now
gui.kingdoms.build.obstacle.top | Non si può migliorare oltre | Cannot be improved any further
gui.kingdoms.build.obstacle.structure | Manca un edificio adatto | A suitable building is missing
gui.kingdoms.build.reason.homes | le case sono quasi piene | homes are nearly full
gui.kingdoms.build.reason.hunger | il cibo basta appena | food is barely enough
gui.kingdoms.build.reason.stores | il magazzino è quasi pieno | the warehouse is nearly full
gui.kingdoms.build.reason.work | manca posto per chi lavora | workers are short of room
gui.kingdoms.build.reason.shortage | mancano merci | goods are short
gui.kingdoms.build.reason.safety | ci vogliono più soldati | more soldiers are needed
gui.kingdoms.build.reason.mood | la gente è scontenta | people are unhappy
gui.kingdoms.build.reason.knowledge | vogliono imparare | they want to learn
gui.kingdoms.build.reason.order | la città si fa grande | the town is growing
gui.kingdoms.build.reason.focus | va d'accordo con la specializzazione | it goes with the specialization
gui.kingdoms.army.part.soldiers | Soldati | Soldiers
gui.kingdoms.army.part.companies | Compagnie | Companies
gui.kingdoms.army.part.bands | Mercenari | Mercenaries
gui.kingdoms.army.status | %s: %s soldati su %s, cavalli %s su %s | %s: %s soldiers of %s, horses %s of %s
gui.kingdoms.army.quota.hint | Quanti soldati tenere. Con meno soldati si spende meno in paghe. Clicca sul numero per averne quanti ce ne stanno. | How many soldiers to keep. Fewer soldiers cost less in wages. Click the number to have as many as there is room for.
gui.kingdoms.army.train | Addestra | Train
gui.kingdoms.army.train.hint | Manda a lezione il più esperto tra chi può imparare. Usa smeraldi e merci del magazzino. | Sends the most experienced of those who can learn. Uses emeralds and goods from the warehouse.
gui.kingdoms.army.count | %s | %s
gui.kingdoms.army.count.learning | %s, altri %s in addestramento | %s, %s more in training
gui.kingdoms.army.entry | Si arruolano da soli quando c'è posto | They enlist by themselves when there is room
gui.kingdoms.army.days | %s giorni | %s days
gui.kingdoms.army.stats | Salute %s, danno +%s, velocità %s | Health %s, damage +%s, speed %s
gui.kingdoms.army.wage | Paga: %s volte quella di un soldato comune | Pay: %s times that of an ordinary soldier
gui.kingdoms.army.from | Si addestrano: %s | Trained from: %s
gui.kingdoms.army.drill | Addestramento richiesto: %s (qui %s) | Training needed: %s (here %s)
gui.kingdoms.army.horses | Posti in scuderia usati: %s su %s | Places in the stables taken: %s of %s
gui.kingdoms.army.limit | Al massimo %s | At most %s
gui.kingdoms.army.hurdle.level | L'insediamento è troppo piccolo | The settlement is too small
gui.kingdoms.army.hurdle.capital | Solo nella capitale | Only in the capital
gui.kingdoms.army.hurdle.drill | Serve una caserma o un campo di addestramento migliore | Needs a better barracks or training ground
gui.kingdoms.army.hurdle.stables | Non c'è posto nelle scuderie | No room in the stables
gui.kingdoms.army.hurdle.limit | Ce ne sono già abbastanza | There are enough of them already
gui.kingdoms.army.hurdle.people | Nessuno in città è pronto per impararlo | Nobody in town is ready to learn it
gui.kingdoms.army.hurdle.coins | Il tesoro non ha abbastanza smeraldi | Not enough emeralds in the treasury
gui.kingdoms.army.hurdle.materials | Il magazzino non ha abbastanza merci | Not enough goods in the warehouse
gui.kingdoms.army.form | Nuova compagnia | New company
gui.kingdoms.army.form.hint | Riunisce cinque soldati liberi; il più esperto comanda. Compagnie possibili qui: %s. | Brings five free soldiers together; the most experienced leads. Companies possible here: %s.
gui.kingdoms.army.empty | Nessuna compagnia. Riunisci dei soldati per mandarli in pattuglia, portarli con te o spostarli in un'altra città. | No companies. Bring soldiers together to send them on patrol, take them with you or move them to another town.
gui.kingdoms.army.all | Tutte le compagnie | All companies
gui.kingdoms.army.all.hint | Generale: %s | General: %s
gui.kingdoms.army.march | Verso %s | March to %s
gui.kingdoms.army.march.next | Un'altra meta | Another destination
gui.kingdoms.army.formation | Form.: %s | Form.: %s
gui.kingdoms.army.captain | Capitano | Captain
gui.kingdoms.army.captain.hint | Passa il comando al prossimo per esperienza | Hands the command to the next by experience
gui.kingdoms.army.general | Generale | General
gui.kingdoms.army.general.hint | Nomina generale il capitano migliore, purché navigato. Con un generale puoi dare ordini a tutte insieme e avere due compagnie in più. | Makes the best captain a general, if seasoned enough. With a general you can command all of them together and have two more companies.
gui.kingdoms.army.disband | Sciogli | Disband
gui.kingdoms.army.disband.hint | Tornano tutti alla guarnigione | Everybody goes back to the garrison
gui.kingdoms.army.away.hint | Prima deve tornare in città | It has to return to town first
gui.kingdoms.army.spare | Ancora senza compagnia: %s | Still without a company: %s
gui.kingdoms.army.nature | %s, %s | %s, %s
gui.kingdoms.army.state.home | %s, pronta a partire | %s, ready to go
gui.kingdoms.army.state.patrol | %s, X %s Z %s | %s, X %s Z %s
gui.kingdoms.army.state.away | %s, X %s Z %s, viveri: %s giorni | %s, X %s Z %s, food: %s days
gui.kingdoms.army.state.hungry | %s, X %s Z %s, senza cibo da %s giorni | %s, X %s Z %s, without food for %s days
gui.kingdoms.army.bands.offer | %s: una banda cerca lavoro | %s: a band is looking for work
gui.kingdoms.army.bands.none | %s: nessuna banda in cerca di lavoro | %s: no band looking for work
gui.kingdoms.army.bands.empty | Bande di Pillager passano ogni pochi giorni. Non occupano posti di guarnigione, ma vanno pagate ogni giorno: senza soldi si tengono il bottino e diventano nemiche. | Pillager bands come by every few days. They take no garrison places, but must be paid every day: without money they help themselves and turn against you.
gui.kingdoms.army.offer | %s: %s %s | %s: %s %s
gui.kingdoms.army.offer.price | %s smeraldi al giorno per %s giorni, anticipo %s | %s emeralds a day for %s days, %s in advance
gui.kingdoms.army.offer.hint | Firmano un contratto a tempo. La loro lealtà dipende dalla paga. | They sign a contract for a time. Their loyalty depends on their pay.
gui.kingdoms.army.hire | Ingaggia | Hire
gui.kingdoms.army.hire.hint | Paga l'anticipo: arrivano subito in città | Pays the advance: they come to town at once
gui.kingdoms.army.renew | Rinnova | Renew
gui.kingdoms.army.renew.hint | Altri %s giorni, pagando subito %s smeraldi | Another %s days, paying %s emeralds now
gui.kingdoms.army.dismiss | Congeda | Dismiss
gui.kingdoms.army.dismiss.hint | Se ne vanno in pace. L'anticipo non torna indietro. | They leave in peace. The advance does not come back.
gui.kingdoms.army.band | %s: %s | %s: %s
gui.kingdoms.army.band.days | ancora %s giorni, %s al giorno | %s days left, %s a day
gui.kingdoms.army.band.loyalty | Lealtà: %s | Loyalty: %s
gui.kingdoms.army.band.hint | Ogni giorno senza paga la lealtà crolla; a zero ti tradiscono. Dai loro ordini dalla pagina Compagnie. | Loyalty collapses with every day without pay; at zero they betray you. Command them from the Companies page.
gui.kingdoms.warehouse | Magazzino | Warehouse
gui.kingdoms.warehouse.of | Magazzino di %s | Warehouse of %s
gui.kingdoms.warehouse.capacity | Capienza: %s | Room: %s
gui.kingdoms.warehouse.reserved | Messi da parte per i cantieri: %s | Set aside for building sites: %s
gui.kingdoms.warehouse.wanted | Ancora da procurare per i cantieri: %s | Still to be found for building sites: %s
gui.kingdoms.warehouse.details | Passa sulle merci per i dettagli | Hover over the goods for details
gui.kingdoms.warehouse.goal | Obiettivo | Goal
gui.kingdoms.warehouse.goal.hint | Scorta da tenere. Finché manca, il popolo manda più gente a procurarla. | Stock to keep. While it is short, the people send more hands to get it.
gui.kingdoms.warehouse.goal.auto | Obiettivo scelto dal popolo | Goal chosen by the people
gui.kingdoms.warehouse.goal.reset | Obiettivo scelto da te. Clicca per lasciarlo decidere al popolo. | Goal chosen by you. Click to leave it to the people.
gui.kingdoms.warehouse.deposit | Versa | Hand in
gui.kingdoms.warehouse.deposit.hint | Versa oggetti dal tuo inventario | Hand in items from your inventory
gui.kingdoms.warehouse.withdraw | Preleva | Take
gui.kingdoms.warehouse.withdraw.hint | Preleva oggetti dal magazzino | Take items from the warehouse
gui.kingdoms.warehouse.all | tutto | all
gui.kingdoms.warehouse.far | Devi essere davanti al banco del magazzino | You must stand at the warehouse desk
gui.kingdoms.warehouse.visitor | Solo il sovrano può toccare queste merci. | Only the ruler may touch these goods.
gui.kingdoms.world.numbers | %s ab., %s sold. | %s pop., %s sold.
gui.kingdoms.chronicle.empty | Nessun evento degno di nota, per ora. | Nothing worth recording yet.
gui.kingdoms.arrival | Regno di %s, %s | Realm of %s, %s
gui.kingdoms.arrival.own | Il tuo regno di %s | Your realm of %s
gui.kingdoms.arrival.detail | %s, cultura %s | %s, %s culture
gui.kingdoms.culture.title | Scegli la cultura | Choose the culture
gui.kingdoms.culture.question | %s è il tuo primo insediamento: quale identità avrà? | %s is your first settlement: what will it become?
gui.kingdoms.culture.confirm | Proclama | Proclaim

specialization.kingdoms.none | Nessuna | None
specialization.kingdoms.agricultural | Agricola | Agricultural
specialization.kingdoms.mining | Mineraria | Mining
specialization.kingdoms.commercial | Commerciale | Commercial
specialization.kingdoms.military | Militare | Military
specialization.kingdoms.none.description | Un po' di tutto, senza vantaggi | A bit of everything, without advantages
specialization.kingdoms.agricultural.description | Contadini, allevatori e pescatori | Farmers, breeders and fishers
specialization.kingdoms.mining.description | Minatori, muratori e fabbri | Miners, masons and smiths
specialization.kingdoms.commercial.description | Mercanti | Merchants
specialization.kingdoms.military.description | Fabbri e guardie | Smiths and guards

building.kingdoms.unknown | Edificio sconosciuto | Unknown building
building.kingdoms.unknown.description | Il suo pacchetto di dati non è più installato | Its data pack is no longer installed
building.kingdoms.house | Casa | House
building.kingdoms.house.description | Un tetto per nuove famiglie: senza case libere la popolazione non cresce. | A roof for new families: without free homes the population cannot grow.
building.kingdoms.farm | Fattoria | Farm
building.kingdoms.farm.description | Campi irrigati per altri contadini e allevatori. | Irrigated fields for more farmers and breeders.
building.kingdoms.granary | Granaio | Granary
building.kingdoms.granary.description | Magazzino agricolo: molto più spazio per il cibo. | Agricultural store: far more room for food.
building.kingdoms.ore_depot | Deposito minerario | Ore depot
building.kingdoms.ore_depot.description | Magazzino minerario: più spazio per pietra e ferro. | Mining store: more room for stone and iron.
building.kingdoms.craft_depot | Deposito artigiano | Craft depot
building.kingdoms.craft_depot.description | Magazzino artigianale: più spazio per legno e attrezzi. | Craft store: more room for wood and tools.
building.kingdoms.forge | Fucina | Forge
building.kingdoms.forge.description | Forni e incudini: più fabbri, e attrezzi fatti meglio. | Furnaces and anvils: more smiths, and better output.
building.kingdoms.mine | Miniera | Mine
building.kingdoms.mine.description | Gallerie puntellate: minatori e muratori rendono di più e c'è posto per altri. | Propped galleries: miners and masons yield more and there is room for others.
building.kingdoms.market | Mercato | Market
building.kingdoms.market.description | Banchi per i mercanti: più affari, più smeraldi. | Stalls for merchants: more business, more emeralds.
building.kingdoms.barracks | Caserma | Barracks
building.kingdoms.barracks.description | Letti e armi per una guarnigione più numerosa e meglio addestrata. | Beds and weapons for a larger and better trained garrison.
building.kingdoms.training_ground | Campo di addestramento | Training ground
building.kingdoms.training_ground.description | Fantocci e bersagli: i soldati imparano più in fretta. | Dummies and targets: soldiers learn faster.
building.kingdoms.stables | Scuderie | Stables
building.kingdoms.stables.description | Posto per i cavalli della cavalleria. | Room for the horses of the cavalry.
building.kingdoms.armoury | Magazzino militare | Military store
building.kingdoms.armoury.description | Viveri e armi: le compagnie stanno via più a lungo. | Food and weapons: companies can stay away longer.
building.kingdoms.tower | Torre | Tower
building.kingdoms.tower.description | Una torre di vedetta con i suoi arcieri. | A watchtower with its own archers.
building.kingdoms.library | Biblioteca | Library
building.kingdoms.library.description | Chi lavora impara più in fretta e diventa esperto prima. | Workers learn faster and become experts sooner.
building.kingdoms.hospital | Ospedale | Hospital
building.kingdoms.hospital.description | Gente più serena e famiglie più numerose. | Happier people and larger families.
building.kingdoms.town_hall | Municipio | Town hall
building.kingdoms.town_hall.description | Più cantieri insieme e tasse raccolte meglio. | More building sites at once and better collected taxes.

message.kingdoms.throne.not_ruler | Solo il sovrano può sedere su questo trono | Only the ruler may sit on this throne
message.kingdoms.crown.obsolete | Questa corona non governa più %s | This crown no longer rules %s
message.kingdoms.culture_chosen | %s adotta la cultura: %s | %s adopts the culture: %s
message.kingdoms.no_emeralds | Non hai smeraldi da versare | You have no emeralds to deposit
message.kingdoms.reforge_too_poor | Servono %s smeraldi nel tesoro per riforgiare la corona | Reforging the crown takes %s emeralds from the treasury
message.kingdoms.reforged | È stata forgiata una nuova corona di %s. Quella vecchia non vale più nulla. | A new crown of %s has been forged. The old one is worthless now.
message.kingdoms.register.nowhere | Non governi nessun regno e non sei in un insediamento | You rule no realm and are not inside a settlement
message.kingdoms.soldier.salute | %s, %s (%s): "Agli ordini!" | %s, %s (%s): "At your command!"
message.kingdoms.soldier.halt | Soldato: "Comportati bene a %s, straniero." | Soldier: "Behave yourself in %s, stranger."
message.kingdoms.band.hired | Contratto firmato: %s (%s persone) al servizio di %s per %s giorni | Contract signed: %s (%s people) serving %s for %s days
message.kingdoms.band.over | Contratto finito: %s lascia %s | Contract over: %s leaves %s
message.kingdoms.army.trained | %s, addestramento finito: %s %s | %s, training finished: %s %s
message.kingdoms.army.starving | La compagnia di %s non ha più viveri e torna a casa | The company of %s has run out of food and is going home
message.kingdoms.army.captain_fallen | Il capitano %s di %s è caduto | Captain %s of %s has fallen
message.kingdoms.rally.nobody | Nessuna compagnia qui vicino. Formane una nel registro, pagina Esercito. | No company nearby. Form one in the register, Army page.
message.kingdoms.rally.halt | Alt! Compagnie ferme sul posto: %s | Halt! Companies holding here: %s
message.kingdoms.rally.follow | Con me! Compagnie al seguito: %s | With me! Companies following: %s
message.kingdoms.rally.no_realm | Non governi nessun regno | You rule no realm
message.kingdoms.king.speech | <%s> %s | <%s> %s
message.kingdoms.king.greeting.peaceful | Benvenuto. Qui nessuno ti farà del male, se farai altrettanto. | Welcome. Nobody here will harm you, if you do the same.
message.kingdoms.king.greeting.expansionist | Guarda bene queste terre: presto saranno molto più grandi. | Look at these lands well: they will soon be much larger.
message.kingdoms.king.greeting.mercantile | Ogni uomo ha un prezzo, e ogni merce anche. Di cosa hai bisogno? | Every man has his price, and so does every ware. What do you need?
message.kingdoms.king.greeting.militarist | I miei soldati ti osservano da quando hai passato il confine. | My soldiers have watched you since you crossed the border.
message.kingdoms.king.greeting.isolationist | Non amiamo i forestieri. Di' quello che devi e va' per la tua strada. | We are not fond of strangers. Say your piece and be on your way.
message.kingdoms.king.greeting.opportunist | Forse possiamo esserci utili a vicenda. Forse. | Perhaps we can be useful to each other. Perhaps.
message.kingdoms.king.greeting.ambitious | Un giorno racconterai di avermi incontrato. | One day you will tell people you met me.
message.kingdoms.king.greeting.defensive | Queste mura hanno retto a ben peggio di te. | These walls have withstood far worse than you.

message.kingdoms.worker | %s, %s (%s) | %s, %s (%s)
message.kingdoms.worker.special | %s, %s (%s, %s) | %s, %s (%s, %s)
message.kingdoms.warehouse.unused | Questo banco non appartiene a nessun magazzino | This desk belongs to no warehouse
message.kingdoms.warehouse.full | Il magazzino è pieno: %s | The warehouse is full: %s
message.kingdoms.warehouse.nothing | Non hai nulla da versare: %s | You have nothing to hand in: %s
message.kingdoms.warehouse.thief | Al ladro! Le guardie di %s ti hanno visto! | Thief! The guards of %s have seen you!
message.kingdoms.build.proposal | %s propone: %s, perché %s. Decidi tu nel registro, pagina Edifici. | %s proposes: %s, because %s. You decide in the register, Building page.
message.kingdoms.build.proposal.upgrade | %s propone di migliorare: %s, perché %s. Decidi tu nel registro, pagina Edifici. | %s proposes an improvement: %s, because %s. You decide in the register, Building page.
message.kingdoms.build.finished | %s: costruzione finita, %s | %s: building finished, %s
message.kingdoms.build.improved | %s: %s è ora al livello %s | %s: %s is now level %s
message.kingdoms.build.specialized | %s ha una nuova specializzazione: %s | %s has a new specialization: %s
message.kingdoms.expedition.departed | Spedizione partita: %s di %s verso X %s Z %s, ritorno tra %s giorni | Expedition under way: %s of %s toward X %s Z %s, back in %s days
message.kingdoms.expedition.returned | Spedizione tornata: %s di %s con %s | Expedition returned: %s of %s with %s
message.kingdoms.expedition.impossible | Nessuna spedizione possibile per i %s di %s: nessuno libero o nessuna zona ricca raggiungibile | No expedition possible for the %s of %s: nobody free or no rich area within reach

chronicle.kingdoms.expert_lost | %s è morto: %s perde uno dei suoi lavoratori migliori. | %s has died: %s loses one of its best workers.
chronicle.kingdoms.band_betrayal | I mercenari %s, non pagati, saccheggiano %s e se ne vanno! | The unpaid mercenaries %s loot %s and leave!
chronicle.kingdoms.band_hired | Il regno di %s ha ingaggiato i mercenari %s. | The realm of %s has hired the mercenaries %s.
chronicle.kingdoms.general_fallen | Il generale %s di %s è caduto. | General %s of %s has fallen.
chronicle.kingdoms.prefix | [Cronaca] | [Chronicle]
chronicle.kingdoms.king_slain | Re %s di %s è stato ucciso da %s! La sua corona attende un nuovo padrone. | King %s of %s has been slain by %s! His crown awaits a new master.
chronicle.kingdoms.king_fallen | Re %s di %s è morto. | King %s of %s has died.
chronicle.kingdoms.conquest | %s si è incoronato sovrano di %s. | %s has taken the crown of %s.
chronicle.kingdoms.realm_renamed | Il regno di %s si chiama ora %s. | The realm of %s is now called %s.
chronicle.kingdoms.town_renamed | La città di %s si chiama ora %s. | The town of %s is now called %s.
chronicle.kingdoms.crown_given | La corona è passata da %s a %s, che ora governa %s. | The crown has passed from %s to %s, who now rules %s.
chronicle.kingdoms.annexation | %s è stato annesso al regno di %s, governato da %s. | %s has been annexed by the realm of %s, ruled by %s.
chronicle.kingdoms.succession | %s eredita il trono di %s. Viene forgiata una nuova corona. | %s inherits the throne of %s. A new crown is forged.
chronicle.kingdoms.election | Il popolo acclama re %s a %s. Viene forgiata una nuova corona. | The people acclaim %s king of %s. A new crown is forged.
chronicle.kingdoms.natural_succession | Re %s si è spento serenamente. Gli succede %s sul trono di %s. | King %s has passed away peacefully. %s succeeds him on the throne of %s.
chronicle.kingdoms.abdication | %s ha abdicato al trono di %s. | %s has abdicated the throne of %s.
chronicle.kingdoms.capital_moved | Il regno di %s ha una nuova capitale: %s. | The realm of %s has a new capital: %s.
chronicle.kingdoms.protests | Proteste nelle strade di %s. | Protests in the streets of %s.
chronicle.kingdoms.revolt_looming | %s è sull'orlo della rivolta! | %s is on the brink of revolt!
chronicle.kingdoms.revolt_capital | Rivolta a %s! %s è stato deposto dal trono di %s. | Revolt in %s! %s has been deposed from the throne of %s.
chronicle.kingdoms.revolt_secession | %s insorge e si separa dal regno di %s. | %s rises up and breaks away from the realm of %s.

commands.kingdoms.none | Nessun insediamento conosciuto di questo tipo: esplora il mondo o usa /locate village <livello> | No such settlement known yet: explore the world or use /locate village <level>
commands.kingdoms.no_realm | Solo il sovrano può farlo | Only the ruler can do that
commands.kingdoms.unknown | Nessun insediamento conosciuto si chiama "%s" | No known settlement is called "%s"
commands.kingdoms.overworld | I villaggi si trovano solo nell'Overworld | Villages are only found in the Overworld
commands.kingdoms.culture.unknown | Cultura sconosciuta: %s | Unknown culture: %s
commands.kingdoms.locate.found | Il villaggio di livello %s (%s) più vicino è a %s (a %s blocchi) | The nearest village of level %s (%s) is at %s (%s blocks away)
commands.kingdoms.locate.known | %s, livello %s (%s), è a %s (a %s blocchi) | %s, level %s (%s), is at %s (%s blocks away)
commands.kingdoms.locate.none | Nessun villaggio di livello %s (%s) trovato a una distanza ragionevole | No village of level %s (%s) found within reasonable distance
commands.kingdoms.more | ...e altri %s | ...and %s more
commands.kingdoms.stock | %s: tesoro %s, abitanti %s, soldati %s, umore %s | %s: treasury %s, people %s, soldiers %s, mood %s
commands.kingdoms.stock.line |   %s: %s su %s (ieri %s) |   %s: %s of %s (yesterday %s)
commands.kingdoms.tax | Tasse del regno di %s: %s | Taxes of the realm of %s: %s
commands.kingdoms.army.town | %s: %s soldati su %s, mercenari: %s | %s: %s soldiers of %s, mercenaries: %s
commands.kingdoms.army.company |   %s. Capitano %s, %s persone, %s: %s |   %s. Captain %s, %s people, %s: %s
commands.kingdoms.army.none | Nessuna compagnia con questo numero | No company with that number
commands.kingdoms.army.no_general | Per comandare tutte le compagnie insieme serve un generale | Commanding all companies together takes a general
commands.kingdoms.army.refused | La compagnia non può eseguire quest'ordine | The company cannot carry out this order
commands.kingdoms.army.ordered | Ordine a %s compagnie: %s | Order to %s companies: %s
commands.kingdoms.tp | Arrivo a %s | Arrived at %s
commands.kingdoms.finish | Lavori finiti: %s a %s | Building work finished: %s in %s
commands.kingdoms.soldiers | %s reclute in più a %s | %s more recruits in %s
commands.kingdoms.mood | Umore di %s: %s%% | Mood of %s: %s%%
commands.kingdoms.treasury | Tesoro di %s: %s smeraldi | Treasury of %s: %s emeralds
commands.kingdoms.stores | %s, %s in magazzino: %s | %s, %s in the warehouse: %s
commands.kingdoms.help | Comandi di Kingdoms (clicca per scriverli): | Kingdoms commands (click to type them):
commands.kingdoms.help.operators | Per gli operatori: | For operators:
commands.kingdoms.help.hint | Clicca per scriverlo in chat | Click to put it in the chat
commands.kingdoms.help.locate | il villaggio di un certo livello più vicino, anche mai visto | the nearest village of a level, explored or not
commands.kingdoms.help.register | apre il registro reale | opens the royal register
commands.kingdoms.help.info | l'insediamento più vicino, o quello che scrivi | the nearest settlement, or the one you name
commands.kingdoms.help.list | tutti gli insediamenti conosciuti, dal più vicino | all known settlements, nearest first
commands.kingdoms.help.list_level_3 | solo quelli di un livello, da 0 a 4 | only those of a level, from 0 to 4
commands.kingdoms.help.list_mine | solo i tuoi | only yours
commands.kingdoms.help.find | cerca per nome, anche solo un pezzo | looks for a name, even part of it
commands.kingdoms.help.near | il più vicino tra quelli conosciuti | the nearest one known
commands.kingdoms.help.near_3 | il più vicino di un livello tra quelli conosciuti | the nearest known one of a level
commands.kingdoms.help.home | dov'è la tua capitale | where your capital is
commands.kingdoms.help.stock | scorte e conti, senza aprire il registro | stock and accounts, without the register
commands.kingdoms.help.tax_normal | cambia le tasse | changes the taxes
commands.kingdoms.help.army | le tue compagnie, con i loro numeri | your companies, with their numbers
commands.kingdoms.help.army_all_follow | ordine a tutte: follow, hold, patrol, garrison, march <città> | an order to all: follow, hold, patrol, garrison, march <town>
commands.kingdoms.help.army_1_patrol | ordine a una sola | an order to one
commands.kingdoms.help.name | <nome> | <name>
commands.kingdoms.help.tp | teletrasporto a un insediamento | teleports to a settlement
commands.kingdoms.help.day_1 | fa passare dei giorni nei regni | lets days pass in the realms
commands.kingdoms.help.crown | la corona del regno più vicino | the crown of the nearest realm
commands.kingdoms.help.finish | finisce subito i cantieri | finishes all building work
commands.kingdoms.help.soldiers_5 | aggiunge reclute | adds recruits
commands.kingdoms.help.treasury_add_100 | cambia il tesoro (add, set) | changes the treasury (add, set)
commands.kingdoms.help.stores_add_wood_100 | cambia le scorte (add, set) | changes the stock (add, set)
commands.kingdoms.help.mood_80 | cambia l'umore della gente | changes the mood of the people
commands.kingdoms.entry | %s (livello %s, cultura %s) - regno di %s, sovrano: %s - %s, a %s blocchi | %s (level %s, %s culture) - realm of %s, ruler: %s - %s, %s blocks away
commands.kingdoms.day | Trascorsi %s giorni nei regni | %s days have passed in the realms
commands.kingdoms.crown | Ricevuta la corona di %s | Received the crown of %s

entity.kingdoms.guide | Mercante | Merchant
trait.kingdoms.royal | Tratto: Corona antica. Il popolo crede nel re: la legittimità sale più in fretta e le tasse pesano meno sull'umore. | Trait: Old crown. People believe in their king: legitimacy grows faster and taxes weigh less on their mood.
trait.kingdoms.nordic | Tratto: Muro di scudi. La fanteria ha il 15%% in più di vita e di danno. | Trait: Shield wall. Infantry has 15%% more health and damage.
trait.kingdoms.desert | Tratto: Gente di carovana. I soldati in marcia consumano meno provviste e le carovane viaggiano più veloci. | Trait: Caravan people. Soldiers on the march need fewer provisions and caravans travel faster.
trait.kingdoms.tropical | Tratto: Terra generosa. La popolazione cresce più in fretta e boschi e campi si rinnovano in metà tempo. | Trait: Generous land. The population grows faster, and woods and fields recover in half the time.
trait.kingdoms.tribal | Tratto: Popolo a cavallo. La cavalleria costa il 40%% in meno, è più veloce e trova qualche cavallo anche senza stalle. | Trait: Horse people. Cavalry costs 40%% less, is faster and finds a few horses even without stables.
trait.kingdoms.swamp | Tratto: Frecce avvelenate. Gli arcieri avvelenano chi colpiscono. | Trait: Poisoned arrows. Archers poison whoever they hit.
trait.kingdoms.mining | Tratto: Maestri costruttori. Edifici e migliorie richiedono il 20%% in meno di materiali e di lavoro. | Trait: Master builders. Buildings and improvements need 20%% less material and labour.
trait.kingdoms.sylvan | Tratto: Sapere antico. Lavoratori e soldati imparano molto più in fretta. | Trait: Old lore. Workers and soldiers learn much faster.
trait.kingdoms.maritime | Tratto: Mercanti del mare. Il commercio rende di più e carovane e navi sono più veloci. | Trait: Merchants of the sea. Trade earns more, and caravans and ships are faster.

treaty.kingdoms.trade | Commercio | Trade
treaty.kingdoms.trade.description | Niente dazi sulle carovane tra i due regni, e mercanti che guadagnano di più in entrambi. | No duties on caravans between the two realms, and better earnings for the merchants of both.
treaty.kingdoms.non_aggression | Non aggressione | Non-aggression
treaty.kingdoms.non_aggression.description | Nessuno dei due minaccia l'altro. La fiducia cresce col tempo. | Neither threatens the other. Trust grows over time.
treaty.kingdoms.access | Accesso | Passage
treaty.kingdoms.access.description | Compagnie e carovane possono attraversare le terre dell'altro e riposare nelle sue città. | Companies and caravans may cross the other's land and rest in its towns.
treaty.kingdoms.tribute | Tributo | Tribute
treaty.kingdoms.tribute.description | Uno paga l'altro ogni giorno per essere lasciato in pace. Solo chi si sente più debole accetta. | One pays the other every day to be left alone. Only those who feel weaker accept.
treaty.kingdoms.protection | Protezione | Protection
treaty.kingdoms.protection.description | Un regno forte risponde della sicurezza di uno debole, che lo paga ogni giorno. Il popolo protetto si sente più sicuro. | A strong realm answers for the safety of a weak one, which pays it every day. Protected people feel safer.
treaty.kingdoms.alliance | Alleanza | Alliance
treaty.kingdoms.alliance.description | Amici anche in armi: terre aperte ai soldati dell'altro, che vi mangiano gratis. Chi ha alleati è più temuto. | Friends in arms: the land is open to the other's soldiers, who eat there for free. Those with allies are more feared.
treaty.kingdoms.union | Alleanza completa | Full alliance
treaty.kingdoms.union.description | Tutto quello che c'è negli altri trattati, e aiuti in cibo quando un amico ha fame. | Everything in the other treaties, and food sent to a friend in need.

relation.kingdoms.hostile | Ostile | Hostile
relation.kingdoms.cold | Freddo | Cold
relation.kingdoms.neutral | Neutrale | Neutral
relation.kingdoms.cordial | Cordiale | Cordial
relation.kingdoms.friendly | Amico | Friendly

gui.kingdoms.tab.diplomacy | Diplomazia | Diplomacy
gui.kingdoms.diplomacy.part.realms | Regni | Realms
gui.kingdoms.diplomacy.part.offers | Offerte | Offers
gui.kingdoms.diplomacy.part.trade | Contratti | Contracts
gui.kingdoms.diplomacy.part.travel | Strade e carovane | Roads and caravans
gui.kingdoms.diplomacy.alone | Nessun altro regno è ancora noto. Esplora il mondo per trovarne. | No other realm is known yet. Explore the world to find some.
gui.kingdoms.diplomacy.ruler | %s, %s | %s, %s
gui.kingdoms.diplomacy.reputation | Reputazione %s | Reputation %s
gui.kingdoms.diplomacy.reputation.outcast | Isolato, reputazione %s | Outcast, reputation %s
gui.kingdoms.diplomacy.trust.hint | La barra è la fiducia tra i vostri regni. La reputazione è ciò che tutti pensano di lui; la tua è %s. | The bar is the trust between your realms. Reputation is what everybody thinks of them; yours is %s.
gui.kingdoms.diplomacy.distance | A %s blocchi dalla tua capitale | %s blocks from your capital
gui.kingdoms.diplomacy.distance.ties | A %s blocchi. Legami: %s | %s blocks away. Ties: %s
gui.kingdoms.diplomacy.tie | %s (%s) | %s (%s)
gui.kingdoms.diplomacy.signed | In vigore. | In force.
gui.kingdoms.diplomacy.signed.get | In vigore: ricevi %s monete al giorno. | In force: you get %s coins a day.
gui.kingdoms.diplomacy.signed.pay | In vigore: paghi %s monete al giorno. | In force: you pay %s coins a day.
gui.kingdoms.diplomacy.signed.notice | Finisce tra %s giorni. | Ends in %s days.
gui.kingdoms.diplomacy.prospect.yes | Accetterebbe | Would accept
gui.kingdoms.diplomacy.prospect.haggle | Vorrà trattare | Would haggle
gui.kingdoms.diplomacy.prospect.no | Rifiuterebbe | Would refuse
gui.kingdoms.diplomacy.prospect.player | Decide il giocatore | Up to the player
gui.kingdoms.diplomacy.prospect.nobody | Nessuno sul trono | Nobody on the throne
gui.kingdoms.diplomacy.prospect.pointless | Non si può firmare ora | Cannot be signed now
gui.kingdoms.diplomacy.prospect.clash | Prima disdici: %s | Renounce first: %s
gui.kingdoms.diplomacy.prospect.shielded | Uno dei due ha già un protettore | One of you already has a protector
gui.kingdoms.diplomacy.renounce | Disdici | Renounce
gui.kingdoms.diplomacy.renounce.hint | Il trattato finisce dopo tre giorni di preavviso. Nessuno si offende troppo. | The treaty ends after three days' notice. Nobody is too offended.
gui.kingdoms.diplomacy.betray | Tradisci | Betray
gui.kingdoms.diplomacy.betray.confirm | Sei sicuro? | Are you sure?
gui.kingdoms.diplomacy.betray.hint | Rompe il trattato subito e prende le merci in viaggio tra voi. La tua reputazione crolla, e chi era suo amico non lo dimentica. | Breaks the treaty at once and seizes the goods on the road between you. Your reputation plummets, and their friends will not forget.
gui.kingdoms.diplomacy.propose | Manda la proposta | Send the proposal
gui.kingdoms.diplomacy.propose.hint | Parte un messaggero: più il regno è lontano, più ci mette. Se sei davanti al re, risponde subito. | A messenger leaves: the further the realm, the longer it takes. If you stand before the king he answers at once.
gui.kingdoms.diplomacy.gift | Dona %s | Give %s
gui.kingdoms.diplomacy.gift.hint | Monete dal tuo tesoro. Conta di più per un regno povero, e doni ripetuti valgono sempre meno. | Coins from your treasury. Worth more to a poor realm, and repeated gifts count less and less.
gui.kingdoms.diplomacy.side.hint | Scegli chi dei due paga. | Choose which of the two pays.
gui.kingdoms.diplomacy.side.tribute.first | Paga lui | They pay
gui.kingdoms.diplomacy.side.tribute.second | Pago io | I pay
gui.kingdoms.diplomacy.side.protection.first | Lo proteggo io | I protect them
gui.kingdoms.diplomacy.side.protection.second | Mi protegge lui | They protect me
gui.kingdoms.diplomacy.fee | %s al giorno | %s a day
gui.kingdoms.diplomacy.signature.none | Nessuna moneta alla firma | No coins for the signature
gui.kingdoms.diplomacy.signature.give | Offri %s monete alla firma | Offer %s coins for the signature
gui.kingdoms.diplomacy.signature.ask | Chiedi %s monete alla firma | Ask %s coins for the signature
gui.kingdoms.diplomacy.accept | Accetta | Accept
gui.kingdoms.diplomacy.decline | Rifiuta | Decline
gui.kingdoms.diplomacy.offers | Offerte in sospeso: %s | Pending offers: %s
gui.kingdoms.diplomacy.offers.none | Nessuna offerta in sospeso. | No pending offers.
gui.kingdoms.diplomacy.offer.from | %s propone: %s | %s proposes: %s
gui.kingdoms.diplomacy.offer.to | A %s, in attesa: %s | To %s, waiting: %s
gui.kingdoms.diplomacy.offer.days | Vale ancora %s giorni. | Stands for %s more days.
gui.kingdoms.diplomacy.terms.pay | paghi %s monete al giorno | you pay %s coins a day
gui.kingdoms.diplomacy.terms.get | ricevi %s monete al giorno | you get %s coins a day
gui.kingdoms.diplomacy.terms.price | paghi %s monete alla firma | you pay %s coins on signing
gui.kingdoms.diplomacy.terms.gift | ricevi %s monete alla firma | you get %s coins on signing
gui.kingdoms.diplomacy.terms.none | senza pagamenti | no payments

gui.kingdoms.trade.contract | contratto di scambio | trade contract
gui.kingdoms.trade.contracts | Contratti in corso: %s | Running contracts: %s
gui.kingdoms.trade.none | Nessun contratto in corso. | No running contracts.
gui.kingdoms.trade.empty.hint | Un contratto è una serie di consegne vere: la merce lascia un magazzino, viaggia con una carovana o una nave e viene pagata all'arrivo. Puoi anche rifornire una tua città da un'altra. | A contract is a series of real deliveries: goods leave a warehouse, travel with a caravan or a ship and are paid for on arrival. You can also supply one of your towns from another.
gui.kingdoms.trade.new | Nuovo contratto | New contract
gui.kingdoms.trade.cancel | Annulla | Cancel
gui.kingdoms.trade.cancel.hint | Chi annulla paga la penale di %s monete. | Whoever cancels pays the fine of %s coins.
gui.kingdoms.trade.cancel.hint.own | Ferma i rifornimenti tra le tue città. | Stops the supplies between your towns.
gui.kingdoms.trade.summary | %s %s ogni %s gg per %s volte, da %s a %s: %s | %s %s every %s d, %s times, from %s to %s: %s
gui.kingdoms.trade.coins | %s monete | %s coins
gui.kingdoms.trade.free | gratis | for free
gui.kingdoms.trade.empty | nessun carico | nothing
gui.kingdoms.trade.state | Ne mancano %s, giorni alla prossima: %s. | %s to go, days to the next: %s.
gui.kingdoms.trade.state.last | L'ultima consegna è in viaggio. | The last delivery is on its way.
gui.kingdoms.trade.state.missed | Mancate: %s. | Missed: %s.
gui.kingdoms.trade.town | %s (%s) | %s (%s)
gui.kingdoms.trade.sell | vende a | sells to
gui.kingdoms.trade.buy | compra da | buys from
gui.kingdoms.trade.side.hint | Premi per scambiare venditore e compratore. | Press to swap seller and buyer.
gui.kingdoms.trade.good | Merce: %s | Goods: %s
gui.kingdoms.trade.good.hint | Premi per cambiare merce. | Press for other goods.
gui.kingdoms.trade.amount | %s a consegna | %s per delivery
gui.kingdoms.trade.every | Ogni %s giorni | Every %s days
gui.kingdoms.trade.times | %s consegne | %s deliveries
gui.kingdoms.trade.price | %s monete | %s coins
gui.kingdoms.trade.barter | più %s | plus %s
gui.kingdoms.trade.barter.none | nessuna merce in cambio | no goods in exchange
gui.kingdoms.trade.barter.hint | Premi per scegliere una merce da dare in cambio, al posto delle monete o in aggiunta. | Press to choose goods to give in exchange, instead of coins or on top of them.
gui.kingdoms.trade.market | %s offre: %s. Cerca: %s | %s has: %s. Wants: %s
gui.kingdoms.trade.way.land | %s blocchi via terra. | %s blocks by land.
gui.kingdoms.trade.way.sea | %s blocchi, anche via mare. | %s blocks, also by sea.
gui.kingdoms.trade.duty | Con i dazi: senza trattato commerciale un quinto del valore va al compratore. | Duties: without a trade treaty a fifth of the value goes to the buyer.
gui.kingdoms.trade.duty.none | Niente dazi. | No duties.
gui.kingdoms.trade.duty.own | Nel tuo regno. | Within your realm.
gui.kingdoms.trade.internal | Tra le tue città non si paga niente. | Nothing is paid between your own towns.
gui.kingdoms.trade.usual | Valore usuale a consegna: %s. Penale per chi manca. | Usual value a delivery: %s. A fine for missing one.
gui.kingdoms.trade.back | Indietro | Back
gui.kingdoms.trade.order | Ordina i rifornimenti | Order the supplies
gui.kingdoms.trade.send | Manda la proposta | Send the proposal

gui.kingdoms.road.build | Costruisci | Build
gui.kingdoms.road.hint | Una strada rende carovane e marce più veloci di un terzo. Verso un altro regno serve un trattato di commercio o di accesso. | A road makes caravans and marches a third faster. To another realm it takes a trade or passage treaty.
gui.kingdoms.road.cost | Strada di %s blocchi: circa %s monete e %s pietra dalla prima città. | A road of %s blocks: about %s coins and %s stone from the first town.
gui.kingdoms.travel.empty | Nessuna carovana in viaggio e nessuna strada. Le carovane partono con i contratti; le strade le ordini qui sopra. | No caravans on the road and no roads. Caravans leave with the contracts; roads are ordered above.
gui.kingdoms.travel.caravan | Da %s a %s: %s | From %s to %s: %s
gui.kingdoms.travel.progress | ancora %s giorni, ora a %s, %s | %s days to go, now at %s, %s
gui.kingdoms.travel.road | Strada da %s a %s | Road from %s to %s
gui.kingdoms.travel.road.done | finita, %s blocchi | finished, %s blocks
gui.kingdoms.travel.road.building | in costruzione, %s blocchi | being built, %s blocks

gui.kingdoms.build.obstacle.coast | Serve una riva vicina | Needs a shore nearby
gui.kingdoms.build.reason.trade | per il commercio | for trade
gui.kingdoms.build.effect.harbour | Porto: navi per il commercio, livello %s | Harbour: ships for trade, level %s
gui.kingdoms.build.effect.trade | Guadagno dei mercanti: %s | Earnings of merchants: %s
building.kingdoms.harbour | Porto | Harbour
building.kingdoms.harbour.description | Un molo da cui le navi portano le merci ai porti degli altri, più in fretta che via terra. | A pier from which ships take goods to the harbours of others, faster than by land.

message.kingdoms.messenger.left | Un messaggero è partito per %s. | A messenger has left for %s.
message.kingdoms.messenger.yes | %s accetta. | %s accepts.
message.kingdoms.messenger.haggle | %s vuole altre condizioni: guarda le offerte. | %s wants other terms: see the offers.
message.kingdoms.messenger.refused | %s rifiuta. | %s refuses.
message.kingdoms.messenger.no | Non puoi mandare questa proposta a %s: è troppo lontano, o non hai le monete promesse. | You cannot send this proposal to %s: it is too far, or you do not have the coins you promise.
message.kingdoms.offer | Un messaggero di %s propone un trattato: %s (%s). | A messenger from %s proposes a treaty: %s (%s).
message.kingdoms.offer.counter | %s risponde con altre condizioni. %s: %s. | %s answers with other terms. %s: %s.
message.kingdoms.offer.demand | %s pretende un trattato: %s (%s). Un rifiuto non gli piacerà. | %s demands a treaty: %s (%s). They will not like a refusal.
message.kingdoms.offer.deal | Un mercante di %s propone un contratto: %s. | A merchant from %s proposes a contract: %s.
message.kingdoms.offer.deal.counter | %s accetterebbe il contratto così: %s. | %s would take the contract like this: %s.
message.kingdoms.offer.refused | %s ha rifiutato il trattato: %s. | %s has refused the treaty: %s.
message.kingdoms.offer.impossible | Non si può più firmare: mancano le monete, o la strada, o qualcosa è cambiato. | It can no longer be signed: the coins or the way are missing, or something has changed.
message.kingdoms.gift | %s ti manda in dono %s monete. | %s sends you a gift of %s coins.
message.kingdoms.gift.sent | %s ha gradito il dono: fiducia +%s. | %s was pleased with the gift: trust +%s.
message.kingdoms.gift.no | Non hai abbastanza monete nel tesoro. | There are not enough coins in your treasury.
message.kingdoms.deal.sent | L'ordine è partito. | The order has been sent.
message.kingdoms.deal.impossible | Questo contratto non si può fare: manca una via tra le due città, o nessuno siede su quel trono. | This contract is not possible: there is no way between the two towns, or nobody sits on that throne.
message.kingdoms.deal.signed | Contratto firmato: %s. | Contract signed: %s.
message.kingdoms.deal.completed | Contratto concluso: %s. | Contract completed: %s.
message.kingdoms.deal.cancelled | %s ha annullato il contratto: %s. | %s has cancelled the contract: %s.
message.kingdoms.deal.refused | %s ha rifiutato il contratto. | %s has refused the contract.
message.kingdoms.deal.refused.goods | %s non ha abbastanza merce per questo contratto. | %s does not have enough goods for this contract.
message.kingdoms.deal.refused.room | %s non ha posto nel magazzino per questa merce. | %s has no room in the warehouse for these goods.
message.kingdoms.deal.refused.coins | %s non può permettersi questo contratto. | %s cannot afford this contract.
message.kingdoms.deal.refused.price | %s non accetta questo prezzo. | %s does not accept this price.
message.kingdoms.deal.distrust | %s non fa affari con te: non si fida. | %s does no business with you: there is no trust.
message.kingdoms.deal.no_way | Non c'è modo di portare merci da %s a %s. | There is no way to take goods from %s to %s.
message.kingdoms.deal.short | %s non ha %s %s da mandare a %s: la consegna salta. | %s does not have %s %s to send to %s: no delivery this time.
message.kingdoms.deal.breach.goods | %s non ha mandato la merce promessa (%s). Penale ricevuta: %s monete. | %s has not sent the promised goods (%s). Fine received: %s coins.
message.kingdoms.deal.breach.goods.own | Non hai mandato la merce promessa (%s). Penale pagata: %s monete. | You have not sent the promised goods (%s). Fine paid: %s coins.
message.kingdoms.deal.breach.pay | %s non ha pagato la consegna (%s). Penale ricevuta: %s monete. | %s has not paid for the delivery (%s). Fine received: %s coins.
message.kingdoms.deal.breach.pay.own | Non hai potuto pagare la consegna (%s). Penale pagata: %s monete. | You could not pay for the delivery (%s). Fine paid: %s coins.
message.kingdoms.caravan.left | Una carovana è partita da %s per %s con %s %s. | A caravan has left %s for %s with %s %s.
message.kingdoms.caravan.arrived | A %s è arrivata una carovana da %s: %s. | A caravan has reached %s from %s: %s.
message.kingdoms.caravan.home | La carovana è tornata a %s con %s. | The caravan is back in %s with %s.
message.kingdoms.caravan.lost | La carovana da %s a %s è stata depredata. Perduti: %s. | The caravan from %s to %s has been robbed. Lost: %s.
message.kingdoms.caravan.guide | Da %s a %s con %s. | From %s to %s with %s.
message.kingdoms.caravan.guide.back | Torno da %s a %s con %s. | On my way back from %s to %s with %s.
message.kingdoms.caravan.empty | niente | nothing
message.kingdoms.treaty.notice | %s disdice il trattato: %s. Finisce tra %s giorni. | %s renounces the treaty: %s. It ends in %s days.
message.kingdoms.treaty.notice.own | Hai disdetto il trattato con %s: %s. Finisce tra %s giorni. | You have renounced the treaty with %s: %s. It ends in %s days.
message.kingdoms.treaty.unpaid | %s: %s oggi non ha pagato. | %s: %s has not paid today.
message.kingdoms.treaty.unpaid.own | %s: oggi non hai potuto pagare %s. | %s: you could not pay %s today.
message.kingdoms.betrayal.loot | I tuoi hanno preso merci per %s monete. | Your people have seized goods worth %s coins.
message.kingdoms.trespass | Soldati di %s sono entrati senza permesso nelle terre di %s. | Soldiers of %s have entered the land of %s without leave.
message.kingdoms.trespass.own | I tuoi soldati sono nelle terre di %s senza permesso: %s non la prende bene. | Your soldiers are on the land of %s without leave: %s does not take it well.
message.kingdoms.road.begun | Sono iniziati i lavori per la strada da %s a %s: circa %s giorni. | Work has begun on the road from %s to %s: about %s days.
message.kingdoms.road.obstruction.none | Non è stato possibile iniziare la strada. | The road could not be started.
message.kingdoms.road.obstruction.done | Tra %s e %s una strada c'è già. | There is already a road between %s and %s.
message.kingdoms.road.obstruction.leave | Per costruire una strada da %s a %s serve un trattato di commercio o di accesso. | Building a road from %s to %s takes a trade or passage treaty.
message.kingdoms.road.obstruction.sea | Non c'è una via di terra tra %s e %s. | There is no way by land between %s and %s.
message.kingdoms.road.obstruction.coins | Per la strada da %1$s a %2$s servono %3$s monete nel tesoro e %4$s pietra a %1$s. | The road from %1$s to %2$s takes %3$s coins in the treasury and %4$s stone in %1$s.
message.kingdoms.road.obstruction.stone | Per la strada da %1$s a %2$s servono %4$s pietra nel magazzino di %1$s, oltre a %3$s monete. | The road from %1$s to %2$s takes %4$s stone in the warehouse of %1$s, besides %3$s coins.
message.kingdoms.king.mood.hostile | Hai del coraggio a presentarti qui. Parla in fretta. | You have some nerve to show your face here. Speak quickly.
message.kingdoms.king.mood.cold | Tra i nostri regni non corre buon sangue. Cosa vuoi? | There is no love lost between our realms. What do you want?
message.kingdoms.king.mood.cordial | È un piacere rivederti. Di cosa parliamo oggi? | Good to see you again. What shall we talk about today?
message.kingdoms.king.mood.friendly | Amico mio! La mia casa è la tua casa. | My friend! My house is your house.

chronicle.kingdoms.treaty.trade | %s e %s firmano un trattato commerciale. | %s and %s sign a trade treaty.
chronicle.kingdoms.treaty.non_aggression | %s e %s giurano di non aggredirsi. | %s and %s swear not to attack each other.
chronicle.kingdoms.treaty.access | %s e %s aprono i confini l'uno all'altro. | %s and %s open their borders to each other.
chronicle.kingdoms.treaty.tribute | %s riceverà un tributo da %s. | %s will receive tribute from %s.
chronicle.kingdoms.treaty.protection | %s prende %s sotto la sua protezione. | %s takes %s under its protection.
chronicle.kingdoms.treaty.alliance | %s e %s stringono un'alleanza militare. | %s and %s form a military alliance.
chronicle.kingdoms.treaty.union | %s e %s si giurano alleanza completa. | %s and %s swear each other a full alliance.
chronicle.kingdoms.treaty_over | Un trattato tra %s e %s è finito. | A treaty between %s and %s has ended.
chronicle.kingdoms.treaty_unpaid | %s rompe un trattato con %s, che da giorni non paga. | %s ends a treaty with %s, which has not paid for days.
chronicle.kingdoms.protection_failed | %s non è più in grado di proteggere %s. | %s is no longer able to protect %s.
chronicle.kingdoms.tribute_refused | %s rifiuta il tributo preteso da %s. | %s refuses the tribute demanded by %s.
chronicle.kingdoms.betrayal | %s tradisce %s! | %s betrays %s!
chronicle.kingdoms.bloc | È nato un blocco di alleati: %s. | A bloc of allies is born: %s.
chronicle.kingdoms.outcast | Nessuno si fida più di %s: il regno è isolato. | Nobody trusts %s any more: the realm is an outcast.
chronicle.kingdoms.welcome_back | %s torna a essere ben visto dagli altri regni. | %s is welcome among the other realms again.
chronicle.kingdoms.contract | %s e %s firmano un contratto di scambio. | %s and %s sign a trade contract.
chronicle.kingdoms.contract_broken | %s non mantiene i patti: salta il contratto con %s. | %s does not keep its word: the contract with %s is off.
chronicle.kingdoms.road | È finita la strada da %s a %s. | The road from %s to %s is finished.
chronicle.kingdoms.aid | %s manda cibo a %s, che ha fame. | %s sends food to %s, which is starving.

commands.kingdoms.relations | %s, reputazione %s. I vicini: | %s, reputation %s. The neighbours:
commands.kingdoms.relations.line | %s: %s (fiducia %s), a %s blocchi | %s: %s (trust %s), %s blocks away
commands.kingdoms.treaties.line | %s con %s | %s with %s
commands.kingdoms.treaties.line.get | %s con %s: ricevi %s monete al giorno | %s with %s: you get %s coins a day
commands.kingdoms.treaties.line.pay | %s con %s: paghi %s monete al giorno | %s with %s: you pay %s coins a day
commands.kingdoms.treaties.none | Nessun trattato in vigore. | No treaties in force.
commands.kingdoms.declined | Offerta rifiutata. | Offer declined.
commands.kingdoms.caravans.line | Da %s a %s con %s, ora a %s | From %s to %s with %s, now at %s
commands.kingdoms.caravans.none | Nessuna carovana in viaggio. | No caravans on the road.
commands.kingdoms.trust | La fiducia di %s verso di te ora è %s | The trust of %s in you is now %s
commands.kingdoms.help.relations | cosa pensano di te gli altri regni | what the other realms think of you
commands.kingdoms.help.treaties | i tuoi trattati | your treaties
commands.kingdoms.help.offers | le offerte che aspettano una risposta | offers waiting for an answer
commands.kingdoms.help.accept_1 | accetta la prima offerta (o "decline 1") | accept the first offer (or "decline 1")
commands.kingdoms.help.trade | i tuoi contratti | your contracts
commands.kingdoms.help.caravans | dove sono le tue carovane | where your caravans are
commands.kingdoms.help.trust_60 | fiducia del regno straniero più vicino verso di te | trust of the nearest foreign realm in you

building.kingdoms.keep | Torrione | Keep
building.kingdoms.keep.description | L'ultimo rifugio: muri spessi, viveri e armi per resistere a un assedio. | The last refuge: thick walls, food and weapons to sit out a siege.
gui.kingdoms.build.effect.defence | Riparo durante gli assedi: %s | Cover in a siege: %s

cause.kingdoms.reconquest | Riconquista | Reconquest
cause.kingdoms.reconquest.description | Tengono una città che era tua. | They hold a town that used to be yours.
cause.kingdoms.broken_word | Parola tradita | Broken word
cause.kingdoms.broken_word.description | Hanno tradito un trattato firmato con te. | They have betrayed a treaty signed with you.
cause.kingdoms.regicide | Regicidio | Regicide
cause.kingdoms.regicide.description | Hanno ucciso il sovrano del tuo regno. | They have killed the ruler of your realm.
cause.kingdoms.refused_tribute | Tributo negato | Refused tribute
cause.kingdoms.refused_tribute.description | Hanno respinto la tua richiesta di tributo. | They have turned down your demand for tribute.
cause.kingdoms.outcast | Regno reietto | Outcast realm
cause.kingdoms.outcast.description | Nessuno si fida più di loro: pochi li difenderanno. | Nobody trusts them any more: few will stand up for them.
cause.kingdoms.border | Disputa di confine | Border dispute
cause.kingdoms.border.description | Una loro città è troppo vicina alle tue. | One of their towns is too close to yours.
cause.kingdoms.rebellion | Guerra civile | Civil war
cause.kingdoms.rebellion.description | Una parte del regno si è sollevata. | Part of the realm has risen up.
cause.kingdoms.ambition | Ambizione | Ambition
cause.kingdoms.ambition.description | Nessun motivo, solo voglia di terre. Tutti se ne accorgeranno. | No reason but hunger for land. Everybody will notice.

chronicle.kingdoms.war_declared.reconquest | GUERRA! %s attacca %s per riprendersi una città perduta. | WAR! %s attacks %s to win back a lost town.
chronicle.kingdoms.war_declared.broken_word | GUERRA! %s attacca %s, che ha tradito la parola data. | WAR! %s attacks %s for breaking its word.
chronicle.kingdoms.war_declared.regicide | GUERRA! %s attacca %s per vendicare il suo sovrano. | WAR! %s attacks %s to avenge its ruler.
chronicle.kingdoms.war_declared.refused_tribute | GUERRA! %s attacca %s per un tributo negato. | WAR! %s attacks %s over a refused tribute.
chronicle.kingdoms.war_declared.outcast | GUERRA! %s attacca %s, di cui nessuno si fida più. | WAR! %s attacks %s, which nobody trusts any more.
chronicle.kingdoms.war_declared.border | GUERRA! %s attacca %s per una disputa di confine. | WAR! %s attacks %s over a border dispute.
chronicle.kingdoms.war_declared.rebellion | GUERRA! %s e %s si contendono il regno. | WAR! %s and %s fight over the realm.
chronicle.kingdoms.war_declared.ambition | GUERRA! %s attacca %s senza altro motivo che l'ambizione. | WAR! %s attacks %s for no reason but ambition.
chronicle.kingdoms.ally_joins | %s scende in guerra al fianco di %s contro %s. | %s joins the war on the side of %s against %s.
chronicle.kingdoms.ally_refuses | %s abbandona %s nel momento del bisogno. | %s leaves %s alone in its hour of need.
chronicle.kingdoms.rebels_join | Anche %s passa con i ribelli di %s! | %s joins the rebels of %s too!
chronicle.kingdoms.independence | %s è indipendente da %s. | %s is independent of %s.
chronicle.kingdoms.civil_war | GUERRA CIVILE! %s manda i soldati contro i ribelli di %s. | CIVIL WAR! %s sends its soldiers against the rebels of %s.
chronicle.kingdoms.civil_war_won | La rivolta di %s è finita: comanda di nuovo %s. | The revolt of %s is over: %s is in command again.
chronicle.kingdoms.realm_conquered | Il regno di %s non esiste più: è tutto di %s. | The realm of %s is no more: all of it belongs to %s.
chronicle.kingdoms.peace.white | PACE fra %s e %s: tutto torna com'era. | PEACE between %s and %s: everything goes back to what it was.
chronicle.kingdoms.peace.coins | PACE: %s ottiene da %s %s monete. | PEACE: %s gets from %s %s coins.
chronicle.kingdoms.peace.cession | PACE: %s ottiene da %s: %s. | PEACE: %s gets from %s: %s.
chronicle.kingdoms.peace.tribute | PACE: a %s andrà un tributo da %s. | PEACE: %s will get a tribute from %s.
chronicle.kingdoms.gate_broken | La porta di %s cede sotto i colpi di %s! | The gate of %s gives way to the blows of %s!
chronicle.kingdoms.town_freed | %s è libera: i soldati di %s hanno cacciato %s. | %s is free: the soldiers of %s have driven out %s.
chronicle.kingdoms.town_taken | %s è caduta: i soldati di %s la tolgono a %s. | %s has fallen: the soldiers of %s take it from %s.

message.kingdoms.war.call | %s ti chiama in guerra contro %s. Hai %s giorni per rispondere (pagina Diplomazia, Guerra). | %s calls you to war against %s. You have %s days to answer (Diplomacy page, War).
message.kingdoms.war.routed | La compagnia di %s è in fuga: restano in %s. | The company of %s is on the run: %s are left.
message.kingdoms.war.realm_lost | Il tuo regno di %s è caduto nelle mani di %s. | Your realm of %s has fallen to %s.
message.kingdoms.war.impossible | Non puoi dichiarare guerra a %s: c'è una tregua, siete già in guerra o mancano le monete per mobilitare. | You cannot declare war on %s: there is a truce, you are at war already, or you lack the coins to mobilise.
message.kingdoms.war.occupied | A %s comandano i soldati di %s: nessuno ti ascolta finché non la liberi. | In %s the soldiers of %s give the orders: nobody listens to you until you free it.
message.kingdoms.war.held | %s è occupata da %s | %s is held by %s
message.kingdoms.peace.offer | %s propone la pace (pagina Diplomazia, Guerra). | %s offers peace (Diplomacy page, War).
message.kingdoms.peace.sent | Proposta di pace mandata a %s. | Peace offer sent to %s.
message.kingdoms.peace.signed | Pace fatta con %s. | Peace has been made with %s.
message.kingdoms.peace.refused | %s rifiuta queste condizioni. | %s refuses these terms.
message.kingdoms.peace.impossible | Queste condizioni non si possono proporre a %s. | These terms cannot be offered to %s.
message.kingdoms.strike | Sciopero a %s: la gente lavora a metà finché l'umore non migliora. | Strike in %s: people do half the work until the mood improves.
message.kingdoms.desertion | %s ha disertato da %s. | %s has deserted from %s.
message.kingdoms.flight | Gente scontenta lascia %s. | Unhappy people are leaving %s.
message.kingdoms.flight.to | Gente scontenta lascia %s e si trasferisce a %s. | Unhappy people are leaving %s and moving to %s.

gui.kingdoms.diplomacy.part.war | Guerra | War
gui.kingdoms.army.attack | Attacca %s | Attack %s
gui.kingdoms.army.attack.hint | Marciano contro la città nemica: sfondano la porta, se c'è, e per prenderla devono tenere la piazza. | They march against the enemy town: they break the gate, if there is one, and have to hold the square to take it.
gui.kingdoms.war.occupied | Occupata da %s | Held by %s
gui.kingdoms.war.peace | Nessuna guerra con %s | No war with %s
gui.kingdoms.war.strength | Forza: tu %s, loro %s | Strength: you %s, they %s
gui.kingdoms.war.friends | Li aiuterebbero: %s | They would be helped by %s
gui.kingdoms.war.friends.none | Nessuno è tenuto ad aiutarli. | Nobody is bound to help them.
gui.kingdoms.war.cause | Motivo: %s | Cause: %s
gui.kingdoms.war.right.good | Un buon motivo: gli altri regni capiranno. | A good reason: the other realms will understand.
gui.kingdoms.war.right.fair | Un motivo discutibile: perderai un po' di reputazione. | A doubtful reason: you will lose some reputation.
gui.kingdoms.war.right.bad | Un pretesto: perderai molta reputazione. | A pretext: you will lose a lot of reputation.
gui.kingdoms.war.cost | Mobilitare: %s monete. Stanchezza: %s%% | Mobilising: %s coins. Weariness: %s%%
gui.kingdoms.war.truce | Tregua per altri %s giorni. | Truce for another %s days.
gui.kingdoms.war.treaties | I trattati fra voi cadranno. | The treaties between you will end.
gui.kingdoms.war.declare | Dichiara guerra | Declare war
gui.kingdoms.war.declare.confirm | Sicuro? Clicca di nuovo | Sure? Click again
gui.kingdoms.war.declare.hint | I tuoi alleati saranno chiamati, e anche i loro. Guerre troppo frequenti stancano il popolo. | Your allies will be called, and theirs too. Wars too often wear the people out.
gui.kingdoms.war.called | %s ti chiama contro %s | %s calls you against %s
gui.kingdoms.war.called.hint | Se vai, sei in guerra anche tu. Se rifiuti, l'alleanza con %s finisce e la tua reputazione ne soffre. | If you go, you are at war too. If you refuse, the alliance with %s ends and your reputation suffers.
gui.kingdoms.war.join | Scendi in guerra | Join the war
gui.kingdoms.war.join.hint | Combatti al fianco del tuo alleato fino alla pace. | Fight beside your ally until there is peace.
gui.kingdoms.war.refuse | Rifiuta | Refuse
gui.kingdoms.war.refuse.hint | Un alleato che non si presenta non è un alleato. | An ally who does not turn up is no ally.
gui.kingdoms.war.title | Guerra con %s: %s | War with %s: %s
gui.kingdoms.war.state | %s, giorno %s, caduti %s a %s | %s, day %s, fallen %s to %s
gui.kingdoms.war.score.hint | La barra dice chi sta vincendo. La spostano le città prese, le porte sfondate e i caduti. | The bar shows who is winning. Towns taken, gates broken and the fallen move it.
gui.kingdoms.war.sides | Da una parte %s, dall'altra %s | On one side %s, on the other %s
gui.kingdoms.war.fronts.none | Nessuna città sotto assedio. | No town under siege.
gui.kingdoms.war.front.held | %s: occupata da %s | %s: held by %s
gui.kingdoms.war.front.open | %s: assediata | %s: besieged
gui.kingdoms.war.front.gate | %s: porta al %s%% | %s: gate at %s%%
gui.kingdoms.war.talk | Qui si tratta con chi guida la guerra: scegli %s nella lista. | Peace is made with whoever leads the war: pick %s from the list.
gui.kingdoms.war.helper | Combatti per %s, che tratterà la pace anche per te. | You fight for %s, who will make peace for you as well.
gui.kingdoms.war.offer | %s propone la pace. %s. Scade fra %s giorni. | %s offers peace. %s. It expires in %s days.
gui.kingdoms.war.want | Chiedo | I want
gui.kingdoms.war.give | Offro | I offer
gui.kingdoms.war.side.hint | Cambia chi dei due paga per la pace. | Changes which of the two pays for peace.
gui.kingdoms.war.town.hint | Aggiungi o togli questa città dalle condizioni. | Adds this town to the terms, or takes it out.
gui.kingdoms.war.terms.white | Pace bianca: tutto torna com'era | White peace: all goes back to what it was
gui.kingdoms.war.terms.towns | città: %s | towns: %s
gui.kingdoms.war.terms.tribute | %s al giorno | %s a day
gui.kingdoms.war.terms.get | Ottieni %s | You get %s
gui.kingdoms.war.terms.give | Cedi %s | You give %s
gui.kingdoms.war.prospect.yes | Accetterebbero | They would accept
gui.kingdoms.war.prospect.no | Rifiuterebbero | They would refuse
gui.kingdoms.war.propose | Proponi la pace | Offer peace
gui.kingdoms.war.propose.hint | Più la guerra va male per loro, più sono disposti a concedere. | The worse the war goes for them, the more they will grant.
gui.kingdoms.war.surrender | Arrenditi | Surrender
gui.kingdoms.war.surrender.confirm | Sicuro? | Sure?
gui.kingdoms.war.surrender.hint | La guerra finisce subito, ma le condizioni le detta il nemico. | The war ends at once, but the enemy dictates the terms.

commands.kingdoms.wars.line | %s contro %s (%s), giorno %s, andamento %s, caduti %s a %s | %s against %s (%s), day %s, score %s, fallen %s to %s
commands.kingdoms.wars.none | Il mondo è in pace. | The world is at peace.
commands.kingdoms.war.none | Non c'è nessuna guerra di cui parlare con %s | There is no war to talk about with %s
commands.kingdoms.war.between | %s e %s sono in guerra | %s and %s are at war
commands.kingdoms.help.wars | tutte le guerre in corso | all the wars going on
commands.kingdoms.help.war_declare | dichiara guerra a un regno, col motivo migliore che hai | declare war on a realm, for the best reason you have
commands.kingdoms.help.war_peace | proponi di tornare a com'era prima | offer to go back to what it was
commands.kingdoms.help.war_surrender | arrenditi a un regno | surrender to a realm
commands.kingdoms.help.war_join | scendi in guerra per un alleato che ti chiama | go to war for an ally who calls you
commands.kingdoms.help.war_refuse | non rispondere alla chiamata di un alleato | do not follow the call of an ally
commands.kingdoms.help.war_between | fa scoppiare una guerra fra due regni (nomi fra virgolette) | starts a war between two realms (names in quotes)

key.kingdoms.map | Apri la mappa dei regni | Open the map of the realms

riches.kingdoms.fertile | Valle fertile | Fertile valley
riches.kingdoms.timber | Grande foresta | Great forest
riches.kingdoms.quarry | Cava di pietra | Stone quarry
riches.kingdoms.iron | Giacimento di ferro | Iron deposit
riches.kingdoms.gold | Vena d'oro | Vein of gold

aim.kingdoms.recover | rimettersi in piedi | getting back on his feet
aim.kingdoms.prosper | far prosperare la sua gente | making his people prosper
aim.kingdoms.commerce | arricchirsi col commercio | growing rich by trade
aim.kingdoms.expand | allargare i confini | widening his borders
aim.kingdoms.arm | rafforzare l'esercito | a stronger army
aim.kingdoms.conquer | conquistare | conquest
aim.kingdoms.defend | difendersi dai vicini | defending himself from his neighbours

chronicle.kingdoms.outpost_founded | Nasce l'avamposto di %s, fondato da gente di %s (%s). | The outpost of %s is founded by people of %s (%s).
chronicle.kingdoms.outpost_built | L'avamposto di %s è pronto: i confini di %s si allargano. | The outpost of %s is ready: the borders of %s grow.
chronicle.kingdoms.outpost_abandoned | L'avamposto di %s è stato abbandonato da %s. | The outpost of %s has been abandoned by %s.
chronicle.kingdoms.outpost_taken | L'avamposto di %s è caduto: %s lo ha preso a %s. | The outpost of %s has fallen: %s has taken it from %s.
chronicle.kingdoms.outpost_burnt | L'avamposto di %s è stato dato alle fiamme da %s. Era di %s. | The outpost of %s has been burnt down by %s. It belonged to %s.
chronicle.kingdoms.crisis | %s è in crisi: da giorni non ci sono monete per pagare la gente. | %s is in crisis: for days there have been no coins to pay its people.
chronicle.kingdoms.crisis_over | %s è uscito dalla crisi. | %s has come out of its crisis.
chronicle.kingdoms.collapse | Il regno di %s cade a pezzi! | The realm of %s is falling apart!
chronicle.kingdoms.hegemon | %s è ormai la prima potenza del mondo: i vicini cominciano a temerlo. | %s is now the first power of the world: its neighbours begin to fear it.
chronicle.kingdoms.hegemon_over | %s non è più la prima potenza del mondo. | %s is no longer the first power of the world.

message.kingdoms.land.nobody | Terra di nessuno | No man's land
message.kingdoms.land.realm | Terre di %s | Land of %s
message.kingdoms.land.province | Terre di %s, provincia di %s | Land of %s, province of %s
message.kingdoms.land.contested | Terra contesa tra %s e %s | Land contested by %s and %s
message.kingdoms.outpost.proposal.riches | La gente di %s vorrebbe un avamposto a %s, %s: %s. Guarda la mappa (M). | The people of %s would like an outpost at %s, %s: %s. See the map (M).
message.kingdoms.outpost.proposal.border | La gente di %s vorrebbe un avamposto di confine a %s, %s%s. Guarda la mappa (M). | The people of %s would like an outpost on the border at %s, %s%s. See the map (M).
message.kingdoms.outpost.sighted | Dall'avamposto di %s si vedono soldati di %s: sono %s! | From the outpost of %s soldiers of %s are in sight: %s of them!
message.kingdoms.outpost.unpaid | Non ci sono monete per l'avamposto di %s: lì nessuno lavora più. | There are no coins for the outpost of %s: nobody works there any more.

gui.kingdoms.map | Mappa dei regni | Map of the realms
gui.kingdoms.map.open | Mappa | Map
gui.kingdoms.map.home | Qui | Here
gui.kingdoms.map.help | Trascina per spostarti, rotella per lo zoom, clic per scegliere. | Drag to move, wheel to zoom, click to choose.
gui.kingdoms.map.powers | Le potenze del mondo | The powers of the world
gui.kingdoms.map.rank | Potenza n. %s di %s | Power no. %s of %s
gui.kingdoms.map.people | %s abitanti, %s soldati | %s people, %s soldiers
gui.kingdoms.map.no_ruler | Trono vuoto | Empty throne
gui.kingdoms.map.hegemon | Prima potenza del mondo: tutti la temono | First power of the world, feared by all
gui.kingdoms.map.crisis | In crisi: le paghe non arrivano | In crisis: people are not paid
gui.kingdoms.map.aim | Re %s. Si dice che pensi a: %s | King: %s. They say he has in mind: %s
gui.kingdoms.map.bond.own | Il tuo regno | Your realm
gui.kingdoms.map.bond.stranger | Nessun trattato con te | No treaty with you
gui.kingdoms.map.bond.enemy | In guerra con te | At war with you
gui.kingdoms.map.bond.ally | Tuo alleato | Your ally
gui.kingdoms.map.bond.protected | Legato a te da protezione | Bound to you by protection
gui.kingdoms.map.bond.tribute | Legato a te da un tributo | Bound to you by a tribute
gui.kingdoms.map.bond.partner | Commercia con te | Trades with you
gui.kingdoms.map.bond.truce | Patto di non aggressione con te | Non-aggression pact with you
gui.kingdoms.map.capital |  , capitale | , capital
gui.kingdoms.map.province | Provincia: %s riquadri di terra | Province: %s squares of land
gui.kingdoms.map.province.of | Provincia di %s | Province of %s
gui.kingdoms.map.province.contested | di cui %s contesi | %s of them contested
gui.kingdoms.map.mood | Umore %s%% | Mood %s%%
gui.kingdoms.map.control | Paga il %s%% delle tasse | Pays %s%% of its taxes
gui.kingdoms.map.outposts | Avamposti %s di %s | Outposts %s of %s
gui.kingdoms.map.companies | Compagnie in città: %s. Tasto destro sulla mappa per mandarne una. | Companies in town: %s. Right click on the map to send one.
gui.kingdoms.map.plan | Proposta: un avamposto | Proposal: an outpost
gui.kingdoms.map.plan.riches | La gente di %s ha trovato un posto ricco. | The people of %s have found a rich place.
gui.kingdoms.map.plan.border | La gente di %s vuole mettere fine alle liti sul confine. | The people of %s want to put an end to the quarrels on the border.
gui.kingdoms.map.deposit | Ricchezza | Riches
gui.kingdoms.map.yield | Manda in città %s al giorno: %s | Sends home every day %s: %s
gui.kingdoms.map.yield.coins | Porta al tesoro %s monete al giorno | Brings the treasury %s coins a day
gui.kingdoms.map.boost | Nelle terre di una città quei mestieri rendono il 10%% in più. Con un avamposto ancora di più. | On the land of a town those trades yield 10%% more. With an outpost even more.
gui.kingdoms.map.cost | Costa %s monete, %s legno, %s pietra e 1 moneta al giorno | Costs %s coins, %s wood, %s stone and 1 coin a day
gui.kingdoms.map.contested.hint | Finché è contesa non rende a nessuno e guasta i rapporti. | While contested it is of use to nobody and spoils relations.
gui.kingdoms.map.founder | Partirebbe gente di %s | People of %s would go
gui.kingdoms.map.post.of | Avamposto di %s (%s) | Outpost of %s (%s)
gui.kingdoms.map.post.building | In costruzione: %s%% | Under construction: %s%%
gui.kingdoms.map.post.unpaid | Nessuno lo paga | Nobody pays for it
gui.kingdoms.map.post.use | Allarga il confine, avvista i nemici e sfama le compagnie di passaggio. | Widens the border, spots enemies and feeds companies that pass by.
gui.kingdoms.map.company | Compagnia di %s | Company of %s
gui.kingdoms.map.company.people | %s soldati | %s soldiers
gui.kingdoms.map.company.hint | Tasto destro sulla mappa per mandarla dove vuoi. | Right click on the map to send it wherever you like.
gui.kingdoms.map.enemy | Soldati di %s | Soldiers of %s
gui.kingdoms.map.caravan | Carovana di %s | Caravan of %s
gui.kingdoms.map.ship | Nave di %s | Ship of %s
gui.kingdoms.map.found | Fonda un avamposto | Found an outpost
gui.kingdoms.map.approve | Approva | Approve
gui.kingdoms.map.refuse | Rifiuta | Refuse
gui.kingdoms.map.abandon | Abbandona | Abandon
gui.kingdoms.map.abandon.confirm | Sicuro? | Sure?
gui.kingdoms.map.register | Apri il registro | Open the register
gui.kingdoms.map.recall | Torna a casa | Come home
gui.kingdoms.map.sent | L'ordine è partito | The order is on its way
gui.kingdoms.map.not_sent | Lì non possono andare | They cannot go there
gui.kingdoms.map.tip.town | %s (%s) | %s (%s)
gui.kingdoms.map.tip.post | Avamposto di %s | Outpost of %s
gui.kingdoms.map.tip.enemy | Nemici di %s | Enemies from %s
gui.kingdoms.map.hurdle.none | Gente di %s è partita per fondare l'avamposto | People of %s have left to found the outpost
gui.kingdoms.map.hurdle.town | Troppo vicino a una città | Too close to a town
gui.kingdoms.map.hurdle.outpost | Troppo vicino a un altro avamposto | Too close to another outpost
gui.kingdoms.map.hurdle.far | Troppo lontano da %s, la tua città più vicina | Too far from %s, the nearest of your towns
gui.kingdoms.map.hurdle.sea | Qui c'è il mare | This is the sea
gui.kingdoms.map.hurdle.foreign | È terra di un altro regno | This is the land of another realm
gui.kingdoms.map.hurdle.limit | %5$s avamposti sono il massimo per %1$s | %5$s outposts are the most for %1$s
gui.kingdoms.map.hurdle.coins | Servono %2$s monete nel tesoro | It takes %2$s coins in the treasury
gui.kingdoms.map.hurdle.materials | A %1$s servono %3$s legno e %4$s pietra | %1$s needs %3$s wood and %4$s stone

commands.kingdoms.land.province | Provincia di %s: %s riquadri, %s contesi, paga il %s%% delle tasse | Province of %s: %s squares, %s contested, pays %s%% of its taxes
commands.kingdoms.land.riches | - %s a %s, %s (%s blocchi) | - %s at %s, %s (%s blocks)
commands.kingdoms.borders.on | Ora vedi i confini vicino a te. Ripeti il comando per nasconderli. | You see the borders near you now. Repeat the command to hide them.
commands.kingdoms.borders.off | Confini nascosti | Borders hidden
commands.kingdoms.outposts.line | %s (%s), a %s, %s | %s (%s), at %s, %s
commands.kingdoms.outposts.building | %s (%s), a %s, %s: in costruzione, %s%% | %s (%s), at %s, %s: under construction, %s%%
commands.kingdoms.outposts.none | Non hai avamposti. Aprendo la mappa (M) puoi fondarne. | You have no outposts. Open the map (M) to found some.
commands.kingdoms.powers.line | %s. %s: potenza %s, città %s, soldati %s | %s. %s: power %s, towns %s, soldiers %s
commands.kingdoms.help.map | la mappa dei regni (tasto M) | the map of the realms (key M)
commands.kingdoms.help.land | di chi è la terra dove sei | whose land you are on
commands.kingdoms.help.borders | mostra o nasconde i confini intorno a te | shows or hides the borders around you
commands.kingdoms.help.outposts | i tuoi avamposti | your outposts
commands.kingdoms.help.powers | i regni più potenti | the most powerful realms

gui.kingdoms.tab.court | Corte | Court
entity.kingdoms.courtier | Nobile | Noble
entity.kingdoms.courtier.titled | %s %s | %s %s

faith.kingdoms.sun | Fede del Sole | Faith of the Sun
faith.kingdoms.moon | Culto della Luna | Cult of the Moon
faith.kingdoms.root | Via della Radice | Way of the Root
faith.kingdoms.tide | Voce delle Maree | Voice of the Tides
faith.kingdoms.ember | Custodi della Brace | Keepers of the Ember

title.kingdoms.knight | Cavaliere | Knight
title.kingdoms.baron | Barone | Baron
title.kingdoms.count | Conte | Count
title.kingdoms.duke | Duca | Duke

captive.kingdoms.captain | Ufficiale | Officer
captive.kingdoms.spy | Spia | Spy
captive.kingdoms.noble | Nobile | Noble
captive.kingdoms.royal | Famiglia reale | Royal family
captive.kingdoms.traitor | Traditore | Traitor

mission.kingdoms.watch | Osserva | Watch
mission.kingdoms.steal | Ruba dal tesoro | Rob the treasury
mission.kingdoms.burn | Brucia le scorte | Burn the stores
mission.kingdoms.bribe | Corrompi un nobile | Bribe a noble
mission.kingdoms.free | Libera i tuoi | Free your people

motive.kingdoms.right | Legittimità | Legitimacy
motive.kingdoms.title | Rango | Rank
motive.kingdoms.taxes | Tasse | Taxes
motive.kingdoms.wars | Guerre | Wars
motive.kingdoms.people | Il popolo | The people
motive.kingdoms.marriage | Parentela | Kinship
motive.kingdoms.faith | Fede | Faith
motive.kingdoms.prisoners | Nobili in cella | Nobles in cells

gui.kingdoms.court.family | Famiglia | Family
gui.kingdoms.court.nobles | Nobili | Nobles
gui.kingdoms.court.spies | Spie | Spies
gui.kingdoms.court.prisoners | Prigionieri | Prisoners
gui.kingdoms.court.faith | Fede | Faith
gui.kingdoms.court.sure | Sicuro? | Sure?
gui.kingdoms.court.you | Il sovrano | The sovereign
gui.kingdoms.court.child | Discendente, %s giorni | Child, %s days old
gui.kingdoms.court.minor | Minorenne, %s giorni | Little one, %s days old
gui.kingdoms.court.relative | Parente, %s giorni | Relative, %s days old
gui.kingdoms.court.captive | In una cella | In a cell
gui.kingdoms.court.nature | Carattere: %s | Temper: %s
gui.kingdoms.court.heir | Erede: %s | Heir: %s
gui.kingdoms.court.heir.none | Nessun erede! | No heir!
gui.kingdoms.court.heir.name | Nomina erede | Name as heir
gui.kingdoms.court.heir.undo | Togli da erede | No longer heir
gui.kingdoms.court.alone | Sposati per avere dei figli, o nomina erede un nobile. | Marry to have children, or name a noble as your heir.
gui.kingdoms.court.married | Nozze con %s | Married to %s
gui.kingdoms.court.too_young | Troppo giovane per sposarsi | Too young to marry
gui.kingdoms.court.nobody | Nessuno da sposare, per ora | Nobody to marry for now
gui.kingdoms.court.of_realm | Nobile del tuo regno | Noble of your realm
gui.kingdoms.court.gladly | Accetterebbero volentieri | They would gladly accept
gui.kingdoms.court.perhaps | Potrebbero accettare | They might accept
gui.kingdoms.court.hardly | Difficile: serve una dote | Unlikely: offer a dowry
gui.kingdoms.court.never | Non accetteranno | They will not accept
gui.kingdoms.court.dowry | Dote: %s monete | Dowry: %s coins
gui.kingdoms.court.dowry.label | Dote in monete | Dowry in coins
gui.kingdoms.court.propose | Chiedi la mano | Ask for the hand
gui.kingdoms.court.asks | Proposta da %s | Proposal from %s
gui.kingdoms.court.asked | In attesa di %s | Waiting for %s
gui.kingdoms.court.proposal.in | %s di %s chiede la mano di %s. | %s of %s asks for the hand of %s.
gui.kingdoms.court.proposal.out | Hai chiesto la mano di %s di %s per %s. | You have asked for the hand of %s of %s for %s.
gui.kingdoms.court.waits | Attende ancora %s giorni | Waits for %s more days
gui.kingdoms.court.accept | Accetta | Accept
gui.kingdoms.court.refuse | Rifiuta | Refuse
gui.kingdoms.court.rumour | Si mormora di una congiura... | There are whispers of a plot...
gui.kingdoms.court.rumour.army | L'esercito mormora... | The army is muttering...
gui.kingdoms.court.plot | Trama: %s | Plot: %s
gui.kingdoms.court.arrest.plotter | Arresta! | Arrest!
gui.kingdoms.court.nobles.none | Non c'è nessun nobile a corte, per ora. | There are no nobles at court for now.
gui.kingdoms.court.noble | %s, di %s | %s, of %s
gui.kingdoms.court.loyalty | Lealtà %s, %s | Loyalty %s, %s
gui.kingdoms.court.army | Fedeltà dell'esercito | Fidelity of the army
gui.kingdoms.court.army.town | %s: %s su 100 | %s: %s out of 100
gui.kingdoms.court.army.hint | Paghe, umore e legittimità la tengono alta | Wages, mood and legitimacy keep it high
gui.kingdoms.court.gift | Dono: %s monete | Gift: %s coins
gui.kingdoms.court.promote | Fai %s: %s monete | Make %s: %s coins
gui.kingdoms.court.promote.highest | Rango più alto | Highest rank
gui.kingdoms.court.arrest | Arresta | Arrest
gui.kingdoms.court.watch | Guardie: -%s | Guards: -%s
gui.kingdoms.court.watch.hint | Le guardie di palazzo scoprono congiure e spie. | Palace guards uncover plots and spies.
gui.kingdoms.court.watch.price | Ogni livello costa %s monete al giorno. | Every level costs %s coins a day.
gui.kingdoms.court.spies.none | Non conosci nessun altro regno. | You know of no other realm.
gui.kingdoms.court.known | Rapporto recente | Recent report
gui.kingdoms.court.unknown | Manda qualcuno a osservare per conoscerne i segreti. | Send somebody to watch and learn their secrets.
gui.kingdoms.court.trip | Spia: %s g. | Spy: %s d.
gui.kingdoms.court.figures | %s soldati, %s monete | %s soldiers, %s coins
gui.kingdoms.court.aim | Vuole %s | Wants: %s
gui.kingdoms.court.mission | %s: %s monete, riesce al %s%% | %s: %s coins, works %s%%
gui.kingdoms.court.prisoners.none | Le celle sono vuote, e nessuno dei tuoi è prigioniero. Chi comanda una città che cade, chi congiura e le spie scoperte finiscono qui. | The cells are empty, and none of your people is held. Whoever commands a town that falls, plotters and spies who are caught end up here.
gui.kingdoms.court.held | Di %s | From %s
gui.kingdoms.court.lost | In mano a %s | Held by %s
gui.kingdoms.court.prisoner | %s, in cella da %s giorni | %s, %s days in a cell
gui.kingdoms.court.traitor | Ha congiurato contro di te. Con la grazia tornerà a corte; con la condanna gli altri nobili avranno paura, e memoria. | Plotted against you. If pardoned he returns to court; if executed the other nobles will be afraid, and remember.
gui.kingdoms.court.asked_coins | Hai chiesto %s monete | You have asked for %s coins
gui.kingdoms.court.fair | Un riscatto giusto: %s monete | A fair ransom: %s coins
gui.kingdoms.court.ransom | Chiedi riscatto | Ask for a ransom
gui.kingdoms.court.free | Libera | Set free
gui.kingdoms.court.pardon | Grazia | Pardon
gui.kingdoms.court.execute | Condanna | Execute
gui.kingdoms.court.pay | Paga il riscatto: %s | Pay the ransom: %s
gui.kingdoms.court.they_ask | %s chiede %s monete di riscatto. | %s asks for a ransom of %s coins.
gui.kingdoms.court.they_wait | %s non ha ancora chiesto un riscatto. Una spia potrebbe liberarlo, o la pace. | %s has not asked for a ransom yet. A spy might free him, or peace.
gui.kingdoms.court.converting | %s, si converte: %s%% | %s, converting: %s%%
gui.kingdoms.court.faith.yours | La tua fede | Your faith
gui.kingdoms.court.faith.tolerant | Ognuno prega come vuole | Everybody prays as they like
gui.kingdoms.court.faith.strict | Una sola fede per tutti | One faith for everybody
gui.kingdoms.court.faith.impose | Imponi la tua fede | Impose your faith
gui.kingdoms.court.faith.allow | Lascia libertà di fede | Grant freedom of faith

message.kingdoms.courtier.loyal | Al vostro servizio, sempre. | At your service, always.
message.kingdoms.courtier.cool | Spero che ricordiate i vostri amici, sire. | I hope you remember your friends, sire.
message.kingdoms.courtier.cold | Sire. | Sire.
message.kingdoms.courtier.stranger | Non abbiamo niente da dirci, straniero. | We have nothing to say to each other, stranger.
message.kingdoms.courtier.child | Un giorno la corona sarà mia! | One day the crown will be mine!
message.kingdoms.courtier.kin | Il nostro casato è antico quanto queste mura. | Our house is as old as these walls.
message.kingdoms.court.grown | %s è ormai adulto: può sposarsi e salire al trono. | %s has grown up: old enough to marry and to take the throne.
message.kingdoms.court.born | È nato %s, della tua casata! | %s of your house has been born!
message.kingdoms.court.new_house | %s di %s entra nella nobiltà del regno. | %s of %s joins the nobility of the realm.
message.kingdoms.court.watch_unpaid | Non ci sono monete per le guardie di palazzo: sono meno di prima. | There are no coins for the palace guards: there are fewer of them now.
message.kingdoms.plot.rumour | A corte si mormora: qualche nobile vuole la tua corona. | There are whispers at court: some noble wants your crown.
message.kingdoms.plot.rumour.army | Nelle caserme si mormora contro di te. | There is muttering against you in the barracks.
message.kingdoms.plot.exposed | Scoperto! È %s a guidare la congiura contro di te. Arrestalo dalla pagina Corte. | Unmasked! %s leads the plot against you. Arrest him from the Court page.
message.kingdoms.plot.exposed.army | Scoperto! È l'ufficiale %s a preparare il colpo di stato. Arrestalo dalla pagina Corte. | Unmasked! The officer %s is preparing the coup. Arrest him from the Court page.
message.kingdoms.plot.over | I congiurati si sono dispersi: la corona è salva. | The plotters have scattered: the crown is safe.
message.kingdoms.plot.guessed | Avevi ragione: %s stava congiurando contro di te. | You were right: %s was plotting against you.
message.kingdoms.wedding.impossible | Questo matrimonio non si può fare. | This wedding cannot take place.
message.kingdoms.wedding.poor | Non hai abbastanza monete per la dote. | You do not have enough coins for the dowry.
message.kingdoms.wedding.refused | %s non accetta il matrimonio. | %s does not accept the marriage.
message.kingdoms.wedding.done | Le nozze sono state celebrate! | The wedding has been celebrated!
message.kingdoms.wedding.sent | La proposta è partita per %s: risponderanno domani. | The proposal is on its way to %s: they will answer tomorrow.
message.kingdoms.wedding.proposal | %s di %s chiede la mano di %s, con una dote di %s monete. Rispondi dalla pagina Corte. | %s of %s asks for the hand of %s, with a dowry of %s coins. Answer from the Court page.
message.kingdoms.wedding.over | Lutto a corte: le nozze fra %s e %s di %s sono finite. | Mourning at court: the marriage of %s and %s of %s has come to an end.
message.kingdoms.ransom.asked | %s chiede %s monete per liberare %s. | %s asks %s coins to free %s.
message.kingdoms.spy.busy | Hai già %s spie in viaggio: aspetta che tornino. | You already have %s spies on the road: wait until they are back.
message.kingdoms.spy.poor | Servono %s monete per questa missione. | This mission takes %s coins.
message.kingdoms.spy.nobody | %s non tiene prigioniero nessuno dei tuoi. | %s holds none of your people.
message.kingdoms.spy.left | %s è in viaggio per %s: agirà fra %s giorni. | %s is on the way to %s: ready to act in %s days.
message.kingdoms.spy.failed | %s non ha concluso niente a %s, ma è tornato sano e salvo. | %s achieved nothing in %s, but came back safe and sound.
message.kingdoms.spy.watch | %s riferisce da %s: %s soldati, %s monete; il re pensa a questo: %s. | %s reports from %s: %s soldiers, %s coins; what the king has in mind: %s.
message.kingdoms.spy.steal | %s è tornato con %s monete del tesoro di %s. | %s is back with %s coins from the treasury of %s.
message.kingdoms.spy.robbed | Qualcuno ha rubato %s monete dal tesoro! | Somebody has stolen %s coins from the treasury!
message.kingdoms.spy.burn | %s ha dato fuoco al magazzino di %s: in fumo %s di %s. | %s has set fire to the warehouse of %s: %s of %s up in smoke.
message.kingdoms.spy.burnt | Incendio nel magazzino di %s! Perduti %s di %s. | Fire in the warehouse of %s! Lost: %s of %s.
message.kingdoms.spy.bribe | %s di %s ha preso le monete: ora guarda il suo re con altri occhi. | %s of %s has taken the coins, and sees his king with different eyes now.

cause.kingdoms.inheritance | Eredità contesa | Disputed inheritance
cause.kingdoms.inheritance.description | Quel trono spettava a un tuo parente. | That throne should have gone to a relative of yours.

chronicle.kingdoms.war_declared.inheritance | GUERRA! %s attacca %s: quel trono spetta alla sua casata. | WAR! %s attacks %s: that throne belongs to its house.
chronicle.kingdoms.war_of_relatives | Scandalo: %s e %s erano legati da un matrimonio. | A scandal: %s and %s were bound by marriage.
chronicle.kingdoms.claimant | Dopo giorni di liti %s prende il trono di %s. Viene forgiata una nuova corona. | After days of quarrels %s takes the throne of %s. A new crown is forged.
chronicle.kingdoms.pretender | %s non riconosce il nuovo re: %s si stacca da %s. | %s does not recognise the new king: %s breaks away from %s.
chronicle.kingdoms.ruler_died | Re %s di %s si è spento senza eredi. | King %s of %s has died without an heir.
chronicle.kingdoms.succession_crisis | Crisi di successione a %s: nessuno sa di chi sia il trono. | Succession crisis in %s: nobody knows whose throne it is.
chronicle.kingdoms.inheritance | Il re di %s ritiene che il trono di %s spetti alla sua casata. | The ruler of %s believes that the throne of %s belongs to his house.
chronicle.kingdoms.coup | CONGIURA! %s rovescia %s e si prende il trono di %s. | CONSPIRACY! %s overthrows %s and takes the throne of %s.
chronicle.kingdoms.coup_army | COLPO DI STATO! L'ufficiale %s rovescia %s e si prende il trono di %s. | COUP! The officer %s overthrows %s and takes the throne of %s.
chronicle.kingdoms.coup_failed | Congiura fallita: %s voleva rovesciare %s, sovrano di %s, ed è in catene. | Conspiracy foiled: %s wanted to overthrow %s, ruler of %s, and is in chains.
chronicle.kingdoms.coup_army_failed | Colpo di stato fallito: l'ufficiale %s voleva rovesciare %s, sovrano di %s, ed è in catene. | Coup foiled: the officer %s wanted to overthrow %s, ruler of %s, and is in chains.
chronicle.kingdoms.plotter_arrested | %s congiurava contro il sovrano di %s: ora è in catene. | %s was plotting against the ruler of %s, and is in chains now.
chronicle.kingdoms.noble_arrested | %s è stato arrestato per ordine del sovrano di %s. | %s has been arrested by order of the ruler of %s.
chronicle.kingdoms.noble_promoted | %s riceve il titolo di %s a %s. | %s receives the title of %s in %s.
chronicle.kingdoms.heir_named | %s è l'erede al trono di %s. | %s is the heir to the throne of %s.
chronicle.kingdoms.wedding | Nozze reali! %s di %s sposa %s di %s. | Royal wedding! %s of %s marries %s of %s.
chronicle.kingdoms.wedding_noble | Nozze a corte: %s di %s sposa %s di %s. | Wedding at court: %s of %s marries %s of %s.
chronicle.kingdoms.conversion | %s abbraccia una nuova fede: %s. | %s embraces a new faith: %s.
chronicle.kingdoms.town_converted | %s si converte: %s. | %s converts: %s.
chronicle.kingdoms.courtier_died | %s, della corte di %s, è morto.%s | %s of the court of %s has died.%s
chronicle.kingdoms.courtier_killed | %s, della corte di %s, è stato ucciso da %s! | %s of the court of %s has been killed by %s!
chronicle.kingdoms.captured | %s di %s è prigioniero di %s. | %s of %s is a prisoner of %s.
chronicle.kingdoms.freed | %s di %s è stato liberato da %s. | %s of %s has been set free by %s.
chronicle.kingdoms.pardoned | %s ottiene la grazia dal sovrano di %s. | %s is pardoned by the ruler of %s.
chronicle.kingdoms.ransomed | %s di %s torna a casa da %s: pagato un riscatto di %s monete. | %s of %s comes home from %s: a ransom of %s coins has been paid.
chronicle.kingdoms.executed | %s è stato messo a morte per ordine del sovrano di %s. | %s has been put to death by order of the ruler of %s.
chronicle.kingdoms.prisoners_home | Con la pace fra %s e %s tornano a casa i prigionieri: %s in tutto. | With peace between %s and %s the prisoners come home: %s in all.
chronicle.kingdoms.escaped | %s di %s è evaso dalle celle di %s! | %s of %s has escaped from the cells of %s!
chronicle.kingdoms.spy_caught | %s, spia di %s, è stato scoperto a %s. | %s, a spy of %s, has been caught in %s.

commands.kingdoms.court.heir | Erede al trono di %s: %s | Heir to the throne of %s: %s
commands.kingdoms.court.no_heir | %s non ha un erede! | %s has no heir!
commands.kingdoms.court.child | %s, discendente del sovrano, %s giorni | %s, child of the ruler, %s days old
commands.kingdoms.court.relative | %s, parente del sovrano, %s giorni | %s, relative of the ruler, %s days old
commands.kingdoms.court.noble | %s %s, di %s: lealtà %s | %s %s, of %s: loyalty %s
commands.kingdoms.faith.line | %s: %s | %s: %s
commands.kingdoms.faith.strict | %s: %s, imposta a tutti | %s: %s, imposed on everybody
commands.kingdoms.prisoners.line | %s (%s) di %s, prigioniero di %s da %s giorni | %s (%s) of %s, held by %s for %s days
commands.kingdoms.prisoners.none | Nessuno è prigioniero di nessuno. | Nobody is anybody's prisoner.
commands.kingdoms.spy.unknown | Nessun regno si chiama %s. | No realm is called %s.
commands.kingdoms.plot | %s congiura contro il sovrano di %s. | %s is plotting against the ruler of %s.
commands.kingdoms.plot.nobody | A %s non c'è nessuno che possa congiurare. | There is nobody to plot in %s.
commands.kingdoms.help.court | la tua casata e i tuoi nobili | your house and your nobles
commands.kingdoms.help.faith | in cosa crede ogni regno | what every realm believes in
commands.kingdoms.help.spy_watch | manda una spia in un regno (anche steal, burn, bribe, free) | sends a spy to a realm (also steal, burn, bribe, free)
commands.kingdoms.help.plot | fa nascere una congiura nel regno più vicino ("plot strike" per farla riuscire) | stages a conspiracy in the nearest realm ("plot strike" to make it work)
commands.kingdoms.help.prisoners | chi è prigioniero di chi | who holds whom

gui.kingdoms.build.effect.output.all | Resa di tutti i mestieri: %s | Output of every trade: %s
gui.kingdoms.build.obstacle.technology | Nel regno nessuno sa come si fa: serve una ricerca | Nobody in the realm knows how: research it first
gui.kingdoms.build.obstacle.taken | Nel mondo ce n'è già una | There is one in the world already
gui.kingdoms.build.obstacle.wonder | Il regno lavora già a una meraviglia | The realm is already working on a wonder
gui.kingdoms.build.obstacle.triumph | Bisogna prima vincere una guerra | A war has to be won first
gui.kingdoms.army.hurdle.technology | Nel regno nessuno sa addestrarli: serve una ricerca | Nobody in the realm knows how to train them: research it first

gui.kingdoms.index.hint | %s (tasto %s) | %s (key %s)
gui.kingdoms.notices | Aspettano una tua decisione: %s | Waiting for your decision: %s
gui.kingdoms.notices.none | Tutto tranquillo: niente aspetta una tua decisione. | All quiet: nothing waits for your decision.
gui.kingdoms.notices.more | da %s a %s, gira la rotella | %s to %s, turn the wheel
gui.kingdoms.notice.hunger | %s: manca il cibo! | %s: there is no food!
gui.kingdoms.notice.food | %s: cibo ancora per %s giorni | %s: food for %s more days
gui.kingdoms.notice.wages | %s: paghe non versate | %s: wages not paid
gui.kingdoms.notice.unrest | %s: la gente è scontenta (umore %s%%) | %s: the people are unhappy (mood %s%%)
gui.kingdoms.notice.proposal | %s: una costruzione da approvare | %s: a building to approve
gui.kingdoms.notice.proposals | %s: %s costruzioni da approvare | %s: %s buildings to approve
gui.kingdoms.notice.stuck | %s: un cantiere è fermo | %s: a building site stands still
gui.kingdoms.notice.work | %s: la gente chiede braccia o una spedizione | %s: the people ask for hands or an expedition
gui.kingdoms.notice.occupied | %s è in mano al nemico | %s is in enemy hands
gui.kingdoms.notice.threatened | %s è minacciata dal nemico | %s is threatened by the enemy
gui.kingdoms.notice.war | Guerra: una risposta da dare | War: an answer to give
gui.kingdoms.notice.war.many | Guerra: %s risposte da dare | War: %s answers to give
gui.kingdoms.notice.offers | Un'offerta da un altro regno | An offer from another realm
gui.kingdoms.notice.offers.many | %s offerte da altri regni | %s offers from other realms
gui.kingdoms.notice.wedding | Una proposta di matrimonio | A marriage proposal
gui.kingdoms.notice.wedding.many | %s proposte di matrimonio | %s marriage proposals
gui.kingdoms.notice.plot | Qualcuno congiura contro di te | Somebody plots against you
gui.kingdoms.notice.prisoners | Un riscatto da pagare per uno dei tuoi | A ransom to pay for one of yours
gui.kingdoms.notice.prisoners.many | %s riscatti da pagare per i tuoi | %s ransoms to pay for your people
gui.kingdoms.notice.research | Gli studiosi aspettano una ricerca | The scholars wait for something to study
gui.kingdoms.notice.events | Un evento a cui puoi rimediare | An event you can do something about
gui.kingdoms.notice.events.many | %s eventi a cui puoi rimediare | %s events you can do something about
gui.kingdoms.income | Bilancio di ieri | Yesterday's balance
gui.kingdoms.footer.treasury | Monete nel tesoro, e quante ne sono entrate o uscite ieri | Coins in the treasury, and how many came or went yesterday
gui.kingdoms.footer.food | Cibo in tutti i magazzini, e quanto ne è avanzato o mancato ieri | Food in all warehouses, and how much was left over or missing yesterday
gui.kingdoms.footer.people | Abitanti e posti letto in tutto il regno | People and beds in the whole realm
gui.kingdoms.footer.soldiers | Soldati in tutto il regno | Soldiers in the whole realm
gui.kingdoms.reforge.hint | Forgia una corona nuova: quella vecchia, ovunque sia, non varrà più nulla | Forge a new crown: the old one, wherever it is, will be worth nothing
gui.kingdoms.deposit.all | Versa tutto | Deposit all
gui.kingdoms.withdraw.all | Preleva tutto | Take all
gui.kingdoms.town.map | Vedi sulla mappa | Show on the map
gui.kingdoms.town.previous | Città precedente (freccia sinistra) | Previous town (left arrow)
gui.kingdoms.town.next | Città successiva (freccia destra) | Next town (right arrow)
tax.kingdoms.none.hint | Nessuna entrata, ma la gente è contenta | No income, but happy people
tax.kingdoms.low.hint | Poche entrate, umore un po' migliore | Little income, slightly better mood
tax.kingdoms.normal.hint | Entrate normali, umore stabile | Normal income, steady mood
tax.kingdoms.high.hint | Più entrate, ma l'umore scende ogni giorno | More income, but the mood falls every day
tax.kingdoms.crushing.hint | Il massimo delle entrate: l'umore crolla e si rischia la rivolta | The most income: the mood collapses and a revolt may follow
gui.kingdoms.world.search | Cerca regno, re o cultura | Search realm, ruler or culture
gui.kingdoms.world.order.distance | Ordine: più vicini | Order: nearest
gui.kingdoms.world.order.population | Ordine: più abitanti | Order: most people
gui.kingdoms.world.order.soldiers | Ordine: più soldati | Order: most soldiers
gui.kingdoms.world.order.name | Ordine: nome | Order: name
gui.kingdoms.world.order.hint | Clicca per cambiare l'ordine | Click to change the order
gui.kingdoms.world.none | Nessun regno con questo nome | No realm by that name
gui.kingdoms.world.distance | a %s blocchi | %s blocks away
gui.kingdoms.world.war | in guerra | at war
gui.kingdoms.world.click | Clicca per trattare con questo regno | Click to deal with this realm
gui.kingdoms.world.click.map | Clicca per vederlo sulla mappa | Click to see it on the map
gui.kingdoms.chronicle.all | Mostra: tutto il mondo | Show: the whole world
gui.kingdoms.chronicle.own | Mostra: solo il tuo regno | Show: only your realm
gui.kingdoms.chronicle.filter.hint | Clicca per cambiare cosa si legge | Click to change what you read
gui.kingdoms.chronicle.empty.own | Non c'è ancora niente di scritto sul tuo regno. | Nothing has been written about your realm yet.
gui.kingdoms.build.approve_all | Approva tutto | Approve all
gui.kingdoms.build.approve_all.hint | Approva, dalla prima all'ultima, le proposte che ti puoi permettere | Approve the proposals you can afford, from first to last
gui.kingdoms.warehouse.everything | Versa la borsa | Empty the bag
gui.kingdoms.warehouse.everything.hint | Versa cibo, legno, pietra e ferro che hai nello zaino. La barra rapida, gli attrezzi e le cose rare restano a te. | Hands in the food, wood, stone and iron in your bag. You keep the hotbar, tools and rare things.
message.kingdoms.warehouse.all | Oggetti versati nel magazzino: %s | Items handed to the warehouse: %s
message.kingdoms.warehouse.nothing_at_all | Non c'è niente da versare nello zaino, o il magazzino è pieno. | There is nothing to hand in, or the warehouse is full.
message.kingdoms.open_page | Clicca per aprire la pagina giusta | Click to open the right page
gui.kingdoms.morning.back | Bentornato, giorno %s | Welcome back, day %s
gui.kingdoms.morning.quiet | Niente aspetta una tua decisione | Nothing waits for your decision
gui.kingdoms.morning.waiting.one | Decisioni da prendere: %s [%s] | Decisions to make: %s [%s]
gui.kingdoms.morning.waiting | Decisioni da prendere: %s [%s] | Decisions to make: %s [%s]
gui.kingdoms.options | Opzioni | Options
gui.kingdoms.options.hint | Opzioni della mod | Options of the mod
gui.kingdoms.options.back | Indietro | Back
gui.kingdoms.options.on | Sì | On
gui.kingdoms.options.off | No | Off
gui.kingdoms.options.days | %s giorni | %s days
gui.kingdoms.options.own | Solo per te | Only for you
gui.kingdoms.options.world | Per tutto il mondo | For the whole world
gui.kingdoms.options.note | Valgono subito. Con Maiusc e clic si torna indietro. | They count at once. Shift-click goes back.
gui.kingdoms.options.not_allowed | Le regole del mondo le cambia solo chi gestisce il server | Only whoever runs the server can change the rules of the world
gui.kingdoms.options.morning_card | Notizie del mattino | Morning news
gui.kingdoms.options.morning_card.hint | Ogni mattina un biglietto in alto a sinistra dice come sta il regno | Every morning a note in the corner says how the realm is doing
gui.kingdoms.options.arrival_ribbon | Nastro all'arrivo | Arrival ribbon
gui.kingdoms.options.arrival_ribbon.hint | Il nastro con il nome della città quando ci entri | The ribbon with the name of the town you enter
gui.kingdoms.options.remember_page | Riapri dov'eri | Reopen where you were
gui.kingdoms.options.remember_page.hint | Il registro si riapre sulla pagina dove l'hai chiuso | The register opens on the page where you closed it
gui.kingdoms.options.ai_wars | Guerre tra i re | Wars between kings
gui.kingdoms.options.ai_wars.hint | I re dei villaggi si fanno guerra da soli | Village kings wage war on their own
gui.kingdoms.options.war_frequency | Quante guerre | How many wars
gui.kingdoms.options.war_frequency.hint | Quanto spesso scoppia una guerra, rispetto al normale | How often wars break out, compared to usual
gui.kingdoms.options.coups | Congiure | Plots
gui.kingdoms.options.coups.hint | Nobili e ufficiali scontenti possono congiurare contro il sovrano | Unhappy nobles and officers may plot against their ruler
gui.kingdoms.options.ai_spies | Spie degli altri re | Spies of other kings
gui.kingdoms.options.ai_spies.hint | I re che non ti amano possono mandarti delle spie | Kings who dislike you may send spies
gui.kingdoms.options.events | Eventi | Events
gui.kingdoms.options.events.hint | Carestie, feste, banditi e altre cose capitano da sole | Famines, feasts, bandits and other things happen by themselves
gui.kingdoms.options.event_frequency | Quanti eventi | How many events
gui.kingdoms.options.event_frequency.hint | Quanto spesso succede qualcosa, rispetto al normale | How often things happen, compared to usual
gui.kingdoms.options.research_speed | Velocità degli studi | Research speed
gui.kingdoms.options.research_speed.hint | Quanto in fretta imparano tutti i regni | How fast all realms learn
gui.kingdoms.options.peaceful_days | Pace all'inizio | Peace at first
gui.kingdoms.options.peaceful_days.hint | Giorni in cui nessuno attacca chi ha appena preso un trono | Days in which nobody attacks a player who has just taken a throne
gui.kingdoms.options.interregnum_days | Trono vuoto | Empty throne
gui.kingdoms.options.interregnum_days.hint | Giorni prima che un trono vuoto trovi un nuovo re | Days before an empty throne finds a new king
gui.kingdoms.options.visible_workers | Lavoratori visibili | Visible workers
gui.kingdoms.options.visible_workers.hint | Quanti lavoratori si vedono in ogni città. Meno se il gioco va a scatti: il lavoro non cambia. | How many workers you see in each town. Fewer if the game stutters: the work stays the same.
gui.kingdoms.options.workers_change_blocks | Raccolti veri | Real harvests
gui.kingdoms.options.workers_change_blocks.hint | I lavoratori raccolgono e ripiantano davvero campi e alberi | Workers really harvest and replant fields and trees
advancement.kingdoms.arrival | Kingdoms of Minecraft | Kingdoms of Minecraft
advancement.kingdoms.arrival.description | Entra in un villaggio: ognuno ha un re, un esercito e una storia. Con K ne leggi il registro, con M apri la mappa. | Enter a village: each has a king, an army and a story. Press K to read its register, M to open the map.
advancement.kingdoms.crown | Lunga vita al re! | Long live the king!
advancement.kingdoms.crown.description | Conquista una corona e mettila in testa: da quel momento il regno è tuo. | Win a crown and put it on: from then on the realm is yours.
advancement.kingdoms.building | Prima pietra | First stone
advancement.kingdoms.building.description | Nel registro, pagina Edifici, approva una costruzione e aspetta che i costruttori la finiscano. | In the register, on the Building page, approve a building and wait for the builders to finish it.
advancement.kingdoms.expedition | Verso l'ignoto | Into the unknown
advancement.kingdoms.expedition.description | Dalla pagina Lavoro manda una spedizione a cercare quello che manca vicino a casa. | From the Work page send an expedition for what is missing near home.
advancement.kingdoms.discovery | Lume di candela | By candlelight
advancement.kingdoms.discovery.description | Scegli una ricerca alla pagina Sapere e portala a termine. | Choose something to study on the Knowledge page and see it through.
advancement.kingdoms.wonder | Meraviglia del mondo | Wonder of the world
advancement.kingdoms.wonder.description | Completa una meraviglia prima di tutti gli altri regni. | Complete a wonder before every other realm.
advancement.kingdoms.company | Serrate i ranghi! | Close ranks!
advancement.kingdoms.company.description | Alla pagina Esercito forma una compagnia. Con G la chiami al tuo fianco. | Form a company on the Army page. Press G to call it to your side.
advancement.kingdoms.second_town | Due è meglio di uno | Two is better than one
advancement.kingdoms.second_town.description | Governa due città: conquistandole, o facendone nascere una da un avamposto. | Rule two towns: by conquest, or by growing one out of an outpost.
advancement.kingdoms.victory | Breccia nelle mura | Through the breach
advancement.kingdoms.victory.description | Togli una città al nemico in guerra. | Take a town from an enemy at war.
advancement.kingdoms.empire | Impero | Empire
advancement.kingdoms.empire.description | Governa quattro città. | Rule four towns.
advancement.kingdoms.outpost | Oltre il confine | Beyond the border
advancement.kingdoms.outpost.description | Apri la mappa e fonda un avamposto: allarga le terre e sfrutta i giacimenti. | Open the map and found an outpost: it widens your lands and works the deposits.
advancement.kingdoms.treaty | Parola di re | A king's word
advancement.kingdoms.treaty.description | Firma un trattato con un altro regno, alla pagina Diplomazia. | Sign a treaty with another realm, on the Diplomacy page.
advancement.kingdoms.trade | Affari di stato | Affairs of state
advancement.kingdoms.trade.description | Firma un contratto di scambio e vedi partire le carovane. | Sign a trade contract and watch the caravans leave.
advancement.kingdoms.rich | Forzieri pieni | Full coffers
advancement.kingdoms.rich.description | Metti da parte duemila smeraldi nel tesoro. | Put by two thousand emeralds in the treasury.
advancement.kingdoms.alliance | Spalla a spalla | Shoulder to shoulder
advancement.kingdoms.alliance.description | Stringi un'alleanza con un altro regno. | Form an alliance with another realm.
advancement.kingdoms.heir | La corona ha un futuro | The crown has a future
advancement.kingdoms.heir.description | Abbi un erede pronto a salire al trono, alla pagina Corte. | Have an heir ready for the throne, on the Court page.
advancement.kingdoms.wedding | Nozze a corte | A court wedding
advancement.kingdoms.wedding.description | Celebra un matrimonio nella tua corte. | Celebrate a wedding at your court.
advancement.kingdoms.beloved | Amato da tutti | Loved by all
advancement.kingdoms.beloved.description | Governa almeno due città, tutte con l'umore all'85% o più. | Rule at least two towns, all with a mood of 85% or more.
gui.kingdoms.tab.progress | Sapere | Knowledge
gui.kingdoms.progress.research | Ricerca | Research
gui.kingdoms.progress.wonders | Meraviglie | Wonders
gui.kingdoms.progress.events | Eventi | Events
gui.kingdoms.progress.title | %s (%s) | %s (%s)
gui.kingdoms.progress.insight | Conoscenza: +%s al giorno | Knowledge: +%s a day
gui.kingdoms.progress.known | Conosciuta | Known
gui.kingdoms.progress.open | Si può studiare | Can be studied
gui.kingdoms.progress.far | Serve altro prima | Needs something else first
gui.kingdoms.progress.state | In studio: %s%% | Being studied: %s%%
gui.kingdoms.progress.begin | Studia (%s monete) | Study (%s coins)
gui.kingdoms.progress.resume | Riprendi lo studio | Take it up again
gui.kingdoms.progress.unlocks | Permette: %s | Makes possible: %s
gui.kingdoms.progress.requires | Serve prima: %s | Needs first: %s
gui.kingdoms.progress.siege | Assalto alle porte: %s | Attack on gates: %s
gui.kingdoms.progress.time | Circa %s giorni | About %s days
gui.kingdoms.progress.time.friends | Circa %s giorni (aiutano %s amici) | About %s days (%s friends help)
gui.kingdoms.progress.build | Autorizza la costruzione | Authorise the work
gui.kingdoms.progress.wonder.stands | Sorge a %s | Stands in %s
gui.kingdoms.progress.wonder.working | La stai costruendo: %s%% | You are building it: %s%%
gui.kingdoms.progress.wonder.free | Ancora di nessuno | Not built yet
gui.kingdoms.progress.wonder.rival | Ci lavora %s! | %s is working on it!
gui.kingdoms.progress.wonder.home | Sorge a %s, regno di %s | Stands in %s, realm of %s
gui.kingdoms.progress.wonder.where | A %s | In %s
gui.kingdoms.progress.wonder.effects | In ogni città del regno: | In every town of the realm:
gui.kingdoms.progress.quiet | Nelle tue città è tutto tranquillo. Gli eventi in corso, belli e brutti, si vedono qui. | All is quiet in your towns. Whatever is going on, good or bad, is shown here.
gui.kingdoms.progress.event | %s a %s | %s in %s
gui.kingdoms.progress.days | giorni rimasti: %s | days left: %s
gui.kingdoms.progress.robbers | Sono in %s e puntano al magazzino | There are %s of them, after the warehouse
gui.kingdoms.progress.relieve | Intervieni | Step in
gui.kingdoms.progress.prepared | La città era preparata: %s%% in meno | The town was prepared: %s%% less
gui.kingdoms.progress.hurdle.none | Si può studiare | Can be studied
gui.kingdoms.progress.hurdle.known | La conosciamo già | We know it already
gui.kingdoms.progress.hurdle.requires | Bisogna imparare prima altre cose | Other things have to be learnt first
gui.kingdoms.progress.hurdle.coins | Il tesoro non ha abbastanza smeraldi | Not enough emeralds in the treasury
gui.kingdoms.progress.hurdle.current | Gli studiosi ci lavorano già | The scholars are working on it already
branch.kingdoms.trades | mestieri | trades
branch.kingdoms.building | costruzione | building
branch.kingdoms.society | società | society
branch.kingdoms.war | guerra | war

technology.kingdoms.crop_rotation | Rotazione delle colture | Crop rotation
technology.kingdoms.crop_rotation.description | Un campo riposa mentre gli altri lavorano: la terra rende di più e le carestie fanno meno paura. | One field rests while the others work: the land yields more and famines bite less.
technology.kingdoms.husbandry | Allevamento selettivo | Husbandry
technology.kingdoms.husbandry.description | Si tengono le bestie migliori, anno dopo anno. | The best animals are kept, year after year.
technology.kingdoms.mining_techniques | Tecniche di scavo | Mining techniques
technology.kingdoms.mining_techniques.description | Puntelli, carrelli e gallerie che non crollano. | Props, carts and tunnels that do not cave in.
technology.kingdoms.irrigation | Irrigazione | Irrigation
technology.kingdoms.irrigation.description | Canali che portano l'acqua a ogni campo, anche quando non piove. | Ditches that bring water to every field, even without rain.
technology.kingdoms.metallurgy | Metallurgia | Metallurgy
technology.kingdoms.metallurgy.description | Forni più caldi e leghe migliori per i fabbri. | Hotter furnaces and better alloys for the smiths.
technology.kingdoms.masonry | Muratura | Masonry
technology.kingdoms.masonry.description | Pietra ben tagliata: muri più solidi e meno incendi. | Well cut stone: stronger walls and fewer fires.
technology.kingdoms.architecture | Architettura | Architecture
technology.kingdoms.architecture.description | Progetti su carta prima di posare una pietra: più cantieri alla volta. | Plans on paper before a stone is laid: more sites at once.
technology.kingdoms.engineering | Ingegneria | Engineering
technology.kingdoms.engineering.description | Archi, gru e acquedotti per le opere più grandi. | Arches, cranes and aqueducts for the greatest works.
technology.kingdoms.writing | Scrittura | Writing
technology.kingdoms.writing.description | Quel che uno ha imparato resta anche per gli altri. | What one has learnt stays for the others.
technology.kingdoms.coinage | Monetazione | Coinage
technology.kingdoms.coinage.description | Monete tutte uguali: le tasse si contano meglio e il commercio regge alle crisi. | Coins all alike: taxes are easier to count and trade weathers a crisis.
technology.kingdoms.medicine | Medicina | Medicine
technology.kingdoms.medicine.description | Erbe, fasciature e mani pulite contro le epidemie. | Herbs, bandages and clean hands against epidemics.
technology.kingdoms.navigation | Navigazione | Navigation
technology.kingdoms.navigation.description | Carte e bussole per i mercanti e i pescatori. | Charts and compasses for merchants and fishermen.
technology.kingdoms.philosophy | Filosofia | Philosophy
technology.kingdoms.philosophy.description | Gente che discute di tutto, e impara in fretta. | People who argue about everything, and learn fast.
technology.kingdoms.drill | Disciplina militare | Drill
technology.kingdoms.drill.description | Ranghi serrati, passo uguale e picche contro la cavalleria. | Closed ranks, one step, and pikes against cavalry.
technology.kingdoms.horsemanship | Equitazione da guerra | Horsemanship
technology.kingdoms.horsemanship.description | Cavalli da battaglia e cavalieri in armatura. | War horses and knights in armour.
technology.kingdoms.logistics | Logistica | Logistics
technology.kingdoms.logistics.description | Le compagnie portano viveri per più giorni di marcia. | Companies carry food for more days on the march.
technology.kingdoms.siegecraft | Arte dell'assedio | Siegecraft
technology.kingdoms.siegecraft.description | Le porte nemiche cedono prima e le nostre mura proteggono meglio. | Enemy gates give way sooner and our own walls cover better.

building.kingdoms.bank | Banca | Bank
building.kingdoms.bank.description | Custodisce gli smeraldi dei mercanti: più tasse e crisi meno dure. | Keeps the emeralds of the merchants: more taxes and milder crises.
building.kingdoms.university | Università | University
building.kingdoms.university.description | I migliori studiosi del regno sotto un solo tetto. | The best scholars of the realm under one roof.
building.kingdoms.baths | Terme | Baths
building.kingdoms.baths.description | Acqua calda per tutti: gente contenta e meno malattie. | Hot water for everybody: happy people and less disease.
building.kingdoms.great_cathedral | Grande Cattedrale | Great Cathedral
building.kingdoms.great_cathedral.description | Due torri e una navata alta come una collina. Chi la vede non la dimentica. | Two towers and a nave as high as a hill. Whoever sees it never forgets it.
building.kingdoms.colossus | Colosso | Colossus
building.kingdoms.colossus.description | Il sovrano in pietra, alto come una torre, con il mantello nei colori del regno. | The sovereign in stone, as tall as a tower, his cloak in the colours of the realm.
building.kingdoms.imperial_library | Biblioteca Imperiale | Imperial Library
building.kingdoms.imperial_library.description | Una copia di ogni libro del mondo. | A copy of every book in the world.
building.kingdoms.impregnable_fortress | Fortezza Inespugnabile | Impregnable Fortress
building.kingdoms.impregnable_fortress.description | Un mastio dentro mura con quattro torri. Nessuno l'ha mai presa. | A keep within walls with four towers. Nobody has ever taken it.
building.kingdoms.great_harbour | Grande Porto | Great Harbour
building.kingdoms.great_harbour.description | Moli lunghissimi e un faro che si vede dall'orizzonte. | Endless piers and a lighthouse that can be seen from the horizon.
building.kingdoms.victory_monument | Monumento alla Vittoria | Victory Monument
building.kingdoms.victory_monument.description | Un arco di trionfo per chi ha vinto una guerra. | A triumphal arch for those who have won a war.
unit.kingdoms.pikeman | Picchiere | Pikeman
unit.kingdoms.pikeman.plural | Picchieri | Pikemen
unit.kingdoms.pikeman.description | Regge bene le cariche della cavalleria con la sua lunga picca. | Stands up to cavalry charges with a long pike.
unit.kingdoms.knight | Cavaliere pesante | Knight
unit.kingdoms.knight.plural | Cavalieri pesanti | Knights
unit.kingdoms.knight.description | Il meglio della cavalleria, uomo e cavallo. Viene scelto fra i cavalieri esperti. | The best of the cavalry, rider and horse. Chosen from among the horsemen.

event.kingdoms.famine | Carestia | Famine
event.kingdoms.famine.description | I campi non danno quasi niente e le scorte marciscono. | The fields yield next to nothing and the stores rot.
event.kingdoms.epidemic | Epidemia | Epidemic
event.kingdoms.epidemic.description | Molti sono a letto malati, e chi viaggia porta il male con sé. | Many are ill in bed, and travellers carry it with them.
event.kingdoms.fire | Incendio | Fire
event.kingdoms.fire.description | Le fiamme hanno divorato una parte del magazzino. | Flames have eaten part of the warehouse.
event.kingdoms.raiders | Banditi | Raiders
event.kingdoms.raiders.description | Una banda di predoni punta al magazzino. | A band of robbers is after the warehouse.
event.kingdoms.trade_crisis | Crisi commerciale | Trade crisis
event.kingdoms.trade_crisis.description | Nessuno compra e i mercanti tornano con i carri pieni. | Nobody buys and the merchants come home with full carts.
event.kingdoms.incident | Incidente diplomatico | Diplomatic incident
event.kingdoms.incident.description | Una lite di confine con i vicini. | A quarrel with the neighbours.
event.kingdoms.prosperity | Prosperità | Prosperity
event.kingdoms.prosperity.description | Tutti lavorano volentieri e gli affari vanno bene. | Everybody works gladly and business is good.
event.kingdoms.bumper_harvest | Raccolto straordinario | Bumper harvest
event.kingdoms.bumper_harvest.description | I granai non bastano per tutto quel grano. | The barns cannot hold all that grain.
event.kingdoms.immigration | Nuovi arrivati | Newcomers
event.kingdoms.immigration.description | Famiglie da lontano chiedono di restare. | Families from far away ask to stay.
event.kingdoms.new_deposit | Nuovo giacimento | New deposit
event.kingdoms.new_deposit.description | Qualcuno ha trovato qualcosa che luccica fra le rocce. | Somebody has found something that glitters among the rocks.
event.kingdoms.travelling_scholar | Studioso viaggiatore | Travelling scholar
event.kingdoms.travelling_scholar.description | Un sapiente di passaggio aiuta i nostri studiosi. | A wise traveller helps our scholars.
event.kingdoms.goodwill | Gesto di amicizia | Goodwill
event.kingdoms.goodwill.description | I vicini ci vogliono più bene di ieri. | The neighbours like us better than yesterday.

chronicle.kingdoms.discovery | %s ha scoperto: %s. | %s has discovered: %s.
chronicle.kingdoms.happening | %s: %s. %s | %s: %s. %s
chronicle.kingdoms.relief | %s ha aiutato %s: %s. | %s has helped %s: %s.
chronicle.kingdoms.raid_beaten | I banditi sono stati cacciati da %s: bottino di %s monete. | The raiders have been driven from %s: a booty of %s coins.
chronicle.kingdoms.raid_lost | I banditi hanno saccheggiato il magazzino di %s e rubato %s monete. | The raiders have looted the warehouse of %s and stolen %s coins.
chronicle.kingdoms.goodwill | %s e %s sono più amici: merito della gente di %s. | %s and %s are better friends: thanks to the people of %s.
chronicle.kingdoms.incident | Incidente fra %s e %s vicino a %s. | An incident between %s and %s near %s.
chronicle.kingdoms.town_founded | Nasce il villaggio di %s, fondato da famiglie di %s (%s). | The village of %s is founded by families from %s (%s).
chronicle.kingdoms.wonder_begun | %s comincia una meraviglia: %s, a %s! | %s begins a wonder: %s, in %s!
chronicle.kingdoms.wonder_built | MERAVIGLIA! %s ha completato %s a %s. | WONDER! %s has completed %s in %s.
message.kingdoms.progress.unlocked | Adesso si possono avere: %s | Now possible: %s
message.kingdoms.progress.idle | I tuoi studiosi non hanno niente da studiare: scegli una ricerca nel registro, alla pagina Sapere. | Your scholars have nothing to study: choose something in the register, on the Knowledge page.
message.kingdoms.deposit | Nuovo giacimento, %s: x %s, z %s. Un avamposto potrebbe sfruttarlo. | New deposit, %s: x %s, z %s. An outpost could work it.
message.kingdoms.raid | %s banditi marciano su %s! | %s raiders are marching on %s!
message.kingdoms.event.over | %s: è finito (%s). | %s: it is over (%s).
message.kingdoms.wonder.late | Troppo tardi: %s sorge già a %s. I lavori di %s si fermano e i materiali tornano indietro. | Too late: %s already stands in %s. Work in %s stops and the materials come back.

gui.kingdoms.map.settle | Fonda un villaggio | Found a village
gui.kingdoms.map.settled | È nato il villaggio di %s! | The village of %s has been founded!
gui.kingdoms.map.settle.price | Per farne un villaggio: %s monete, %s legno, %s pietra, %s cibo e %s persone. | To make a village of it: %s coins, %s wood, %s stone, %s food and %s people.
gui.kingdoms.colony.hurdle.none | Si può fondare | It can be founded
gui.kingdoms.colony.hurdle.unready | L'avamposto non è ancora pronto | The outpost is not ready yet
gui.kingdoms.colony.hurdle.level | La città madre è troppo piccola | The mother town is too small
gui.kingdoms.colony.hurdle.war | Non durante una guerra | Not during a war
gui.kingdoms.colony.hurdle.people | La città madre ha poca gente | The mother town has too few people
gui.kingdoms.colony.hurdle.coins | Il tesoro non ha abbastanza smeraldi | Not enough emeralds in the treasury
gui.kingdoms.colony.hurdle.materials | Alla città madre mancano le scorte | The mother town lacks the goods

commands.kingdoms.help.research | cosa sa il tuo regno e cosa sta studiando | what your realm knows and is studying
commands.kingdoms.help.research_writing | fa studiare qualcosa | has something studied
commands.kingdoms.help.wonders | le meraviglie del mondo | the wonders of the world
commands.kingdoms.help.events | cosa succede nelle tue città | what is going on in your towns
commands.kingdoms.help.event_famine | fa succedere qualcosa nell'insediamento più vicino | makes something happen in the nearest settlement
commands.kingdoms.help.learn_writing | insegna qualcosa al regno più vicino ("all" per tutto) | teaches the nearest realm something ("all" for everything)
commands.kingdoms.research.known | Il regno conosce: %s | The realm knows: %s
commands.kingdoms.research.current | Si studia: %s, %s%% | Being studied: %s, %s%%
commands.kingdoms.research.none | Nessuna ricerca in corso. | Nothing is being studied.
commands.kingdoms.research.begun | Gli studiosi si mettono al lavoro: %s | The scholars set to work: %s
commands.kingdoms.research.unknown | Non esiste nessuna ricerca chiamata %s. | There is no research called %s.
commands.kingdoms.wonders.stands | %s: sorge a %s (%s) | %s: stands in %s (%s)
commands.kingdoms.wonders.rivals | %s: in costruzione a %s | %s: being built in %s
commands.kingdoms.wonders.free | %s: nessuno l'ha ancora costruita | %s: nobody has built it yet
commands.kingdoms.events.line | %s: %s, giorni rimasti: %s | %s: %s, days left: %s
commands.kingdoms.events.none | Nelle tue città è tutto tranquillo. | All is quiet in your towns.
commands.kingdoms.event.unknown | Non esiste nessun evento chiamato %s. | There is no event called %s.
commands.kingdoms.event.impossible | A %s questo adesso non può succedere. | That cannot happen in %s right now.
commands.kingdoms.event.done | Succede a %s: %s | It happens in %s: %s
commands.kingdoms.learn | Il regno di %s ha imparato: %s | The realm of %s has learnt: %s
"""

italian, english = {}, {}

for line in TEXTS.strip().splitlines():
    if line.strip():
        key, it, en = (part.strip() for part in line.split(" | "))
        if it.count("%s") != en.count("%s"):
            sys.exit(f"argument count differs: {key}")
        italian[key], english[key] = it, en

folder = "src/main/resources/assets/kingdoms/lang"
os.makedirs(folder, exist_ok=True)

for name, texts in (("it_it", italian), ("en_us", english)):
    with open(f"{folder}/{name}.json", "w", encoding="utf8", newline="\n") as f:
        json.dump(texts, f, indent=2, ensure_ascii=False)
        f.write("\n")

# Literal keys used in the code must exist; keys built at runtime end with a dot or a quote.
missing = set()

for root, _, files in os.walk("src"):
    for file in files:
        if file.endswith(".java"):
            source = open(os.path.join(root, file), encoding="utf8").read()
            for key in re.findall(r'translatable\((?:\w+ \? )?"([\w.]+)"', source) + re.findall(r'"((?:gui|message)\.kingdoms\.[\w.]+)"', source):
                if key not in english and not key.endswith(".") and not key.startswith("chat."):
                    missing.add(key)
            for event in re.findall(r'Chronicle\.(?:proclaim|note|report)\([^"]*"(\w+)"', source):
                if f"chronicle.kingdoms.{event}" not in english:
                    missing.add(f"chronicle.kingdoms.{event}")

print(len(english), "texts;", "missing:", sorted(missing) or "none")
