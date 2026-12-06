# Architektūros dokumentas

**Projektas.** Bendrabučių skalbyklų rezervavimo sistema. Vienas Java serveris aptarnauja du bendrabučius. Gyventojas gali rasti laisvą laiką, rezervuoti savo bendrabučio skalbimo mašiną ir peržiūrėti arba atšaukti savo būsimas rezervacijas. Rezervacijos trukmė nustatoma kiekvienam bendrabučiui atskirai. Mašinos ir rezervacijos susietos su bendrabučio ID.

## Projektavimas galutinėje sistemoje

A bendrabučio gyventojas pasirenka mašiną Nr. 2 ir būsimą datą, pavyzdžiui, 2031-01-15. Jis nori rezervuoti nuo 15:00. Kai A bendrabučio trukmė yra 90 minučių ir laikas laisvas, rezervacija baigiasi 16:30.

### Sistemos schema

```mermaid
flowchart TD
    B["Naršyklė"] -->|"POST /reservations"| W["WebServer"]
    W -->|"HTML atsakymas"| B
    W -->|"paskyra pagal slapuką"| A["HttpAuthentication<br/>ir SessionManager"]
    W -->|"gyventojas, mašina, pradžia"| S["ReservationService"]
    W -->|"paruošti puslapį"| H["PageRenderer"]
    S -->|"pradžios žingsnis ir pabaiga"| T["ReservationSettings"]
    H -->|"pradžios laikai formai"| T
    W -->|"mašinos ir nustatymai"| J["Duomenų prieigos klasės"]
    S -->|"nustatymai ir rezervacijos"| J
    J -->|"vykdyti SQL"| D[("PostgreSQL")]
```

Rodyklės tarp Java klasių rodo, kuri klasė kviečia kitą. Sukurtą rezervaciją `ReservationService` grąžina į `WebServer`, o šis naršyklei išsiunčia `PageRenderer` paruoštą HTML.

### Rezervacijos kelias kode

1. `WebServer` pagal sesijos slapuką nustato paskyrą. Tada `routeAuthenticatedRequest` pagal metodą ir adresą `POST /reservations` parenka `handleReservationCreation`. [Maršrutas](src/main/java/WebServer.java#L95)
2. `handleReservationCreation` patikrina gyventojo rolę ir per `RequestFields` perskaito formą. Bendrabučio ID ima iš paskyros. Jei formoje nurodytas kitas bendrabutis, užklausa atmetama. Pasirinktos mašinos ieškoma gyventojo bendrabutyje. [Formos apdorojimas](src/main/java/WebServer.java#L138)
3. `createReservation` pagal bendrabučio ID gauna `ReservationSettings`. Šios klasės metodas `matchesStartStep` tikrina pradžios laiko žingsnį, o `calculateEndTime` apskaičiuoja pabaigą. Servisas patikrina, ar pradžia ateityje, ar rezervacija telpa į darbo valandas ir ar tuo metu mašina laisva ir gyventojas neturi kitos rezervacijos. Laisvų laikų paieška naudoja tas pačias laiko ir konfliktų taisykles. [Rezervavimo taisyklės](src/main/java/ReservationService.java#L20)
4. Jei patikros sėkmingos, `save` įrašo rezervaciją į PostgreSQL. `PageRenderer` paruošia HTML, o `WebServer` grąžina puslapį su rezervacijos numeriu. Jei pasirinktas laikas užimtas, serveris grąžina HTML su atmetimo priežastimi ir HTTP 400. [Įrašymas į DB](src/main/java/PostgresReservationRepository.java#L39) · [Klaidos atsakymas](src/main/java/WebServer.java#L263)

| Komponentas | Atsakomybė šiame veiksme | Kodo vieta |
| --- | --- | --- |
| HTML pateikimas | `PageRenderer` iš serverio perduotų duomenų sukuria formas, laisvų laikų ir rezervacijų sąrašus | [PageRenderer](src/main/java/PageRenderer.java), [page.html](src/main/resources/page.html) |
| Formos nuskaitymas | Perskaito pateiktus laukus ir iš datos bei laiko sudaro rezervacijos pradžią | [RequestFields](src/main/java/RequestFields.java) |
| HTTP prisijungimas | HTML puslapiams nustato paskyrą pagal sesijos slapuką. Kiekvienai API užklausai tikrina jos `Basic` prisijungimo duomenis per `PostgresAccounts`. | [HttpAuthentication](src/main/java/HttpAuthentication.java) |
| Sesijų valdymas | Sukuria, suranda ir panaikina atmintyje laikomas sesijas | [SessionManager](src/main/java/SessionManager.java) |
| HTTP serveris | Pagal HTTP metodą ir adresą parenka veiksmą, tikrina prieigą, suranda bendrabučio mašiną ir kviečia rezervavimo modulį | [WebServer](src/main/java/WebServer.java), [findMachineInOwnDormitory](src/main/java/WebServer.java#L253), [handleReservationCreation](src/main/java/WebServer.java#L138) |
| Rezervavimo modulis | Tikrina, ar pradžia ateityje, ar rezervacija telpa į darbo valandas ir ar gyventojas bei mašina laisvi. Išsaugo priimtą rezervaciją per saugyklą. | [ReservationService.createReservation](src/main/java/ReservationService.java#L20) |
| Bendrabučio rezervavimo nustatymai | Tikrina pradžios žingsnį, prie pradžios prideda rezervacijos trukmę ir sudaro į darbo valandas telpančių pradžios laikų sąrašą. | [matchesStartStep](src/main/java/ReservationSettings.java#L34), [calculateEndTime](src/main/java/ReservationSettings.java#L39), [possibleStartTimes](src/main/java/ReservationSettings.java#L47) |
| Duomenų prieiga | Nuskaito bendrabučio nustatymą, mašinas ir rezervacijas. Įrašo naują rezervaciją. | [PostgresReservationSettingsRepository](src/main/java/PostgresReservationSettingsRepository.java#L19), [PostgresMachineCatalog](src/main/java/PostgresMachineCatalog.java), [PostgresReservationRepository](src/main/java/PostgresReservationRepository.java) |
| PostgreSQL | Saugo susietus bendrabučių, naudotojų, mašinų ir rezervacijų įrašus | [init.sql](database/init.sql), [accounts.sql](database/accounts.sql) |

**Projektavimo pasirinkimas.** `ReservationService` per `ReservationStore` gauna ir saugo rezervacijas, o per `ReservationSettingsSource` perskaito bendrabučio nustatymus. Veikiančioje sistemoje duomenis teikia PostgreSQL klasės. Vienetiniame teste tas pats servisas naudoja atminties saugyklą ir fiksuotą laikrodį. Taip rezervavimo taisykles galima išbandyti atskirai nuo duomenų bazės. [Serviso konstruktorius](src/main/java/ReservationService.java#L13) · [Atminties saugykla](src/main/java/InMemoryReservationRepository.java)

**Lygiagrečios užklausos.** Viename serveryje `synchronized` užtikrina, kad rezervacijos tikrinimas ir įrašymas per tą patį `ReservationService` objektą vyksta po vieną. Paleidus kelis serverio procesus, bendrą apsaugą nuo vienalaikių persidengimų reikėtų užtikrinti PostgreSQL.

**Kaip parenkami laikai.** `possibleStartTimes` grąžina tuščią sąrašą, jei trukmė nepatenka į 1–120 minučių ribas. Kitu atveju metodas apskaičiuoja darbo dienos trukmę minutėmis (`workingMinutes`). Ciklo skaitiklis `minute` rodo, kiek minučių praėjo nuo atidarymo. Ciklas tęsiasi, kol praėjusios minutės ir rezervacijos trukmė kartu neviršija darbo dienos trukmės. Į sąrašą įrašomi tik `matchesStartStep` patikrą atitinkantys laikai. Pavyzdžiui, dirbant 07:00–23:00 darbo diena trunka 960 min. Pradėjus 21:30, nuo atidarymo būna praėję 870 min., todėl 90 min. rezervacija baigiasi lygiai 23:00. Ar pasirinktu laiku mašina ir gyventojas laisvi, tikrina `ReservationService`.

**Pakeitimo pavyzdys.** Norint leisti pradėti kas 15 minučių, `ReservationSettings.START_STEP_MINUTES` pakeisčiau iš 30 į 15. Tą pačią žingsnio patikrą naudoja formai sudaromas sąrašas ir `createReservation`. Teste pasirinkčiau laisvą mašiną būsimą dieną, kai skalbykla atidaryta nuo 07:00. Patikrinčiau, ar formoje siūloma 07:15 ir nuo jos pavyksta rezervuoti, o 07:10 serveris atmeta. [Laiko žingsnis](src/main/java/ReservationSettings.java#L8) · [Laiko pasirinkimas formoje](src/main/java/PageRenderer.java#L136) · [Pradžios žingsnio testas](src/test/java/WebServerIntegrationTest.java#L168)

**II etapo testai.** Visi 19 scenarijų paleidžiami su galutine rezervavimo logika. Pavyzdžiui, galima baigti rezervaciją lygiai 23:00, o gyventojas negali perskaityti ar atšaukti kito gyventojo rezervacijos net tame pačiame bendrabutyje. [II etapo testai](src/test/java/ReservationServiceTest.java).

Atskiri HTTP testai tikrina, kad po rezervavimo pasirinktas laikas dingsta iš laisvų laikų, o atšaukus rezervaciją vėl atsiranda. Gyventojo rezervacijų sąraše numeris matomas iki atšaukimo. Pakartotinė užklausa tam pačiam laikui grąžina 400, o bazėje lieka viena rezervacija. [Rezervuotas laikas](src/test/java/WebServerIntegrationTest.java#L178) · [Laikas po atšaukimo](src/test/java/WebServerIntegrationTest.java#L194) · [Gyventojo rezervacijų sąrašas](src/test/java/WebServerIntegrationTest.java#L210) · [Pakartotinis rezervavimas](src/test/java/WebServerIntegrationTest.java#L223).

## Pagrindinis kokybės atributas

**Palaikomumas.** Bendrabučio administratorius trukmę gali pritaikyti savo bendrabučiui per nustatymus. I etapo tikslas buvo patikrinti tokio pakeitimo poveikį abiem bendrabučiams. Bandymo pradžioje abu bendrabučiai naudoja 60 min. Pakeitus A reikšmę į 90 min., jo nauja rezervacija turi trukti 90 min., B rezervacija – 60 min. Abiem atvejais turi veikti tas pats rezervavimo metodas ir taisyklių testai. [I etapo planas](I_etapas_projektavimo_dokumentas.md)

**Kur tai matyti kode.** `updateReservationDuration` atnaujina `dormitories.reservation_minutes` pagal bendrabučio ID. `findForDormitory` perskaito to bendrabučio nustatymus. Kuriant rezervaciją ir ieškant laisvų laikų, `ReservationSettings.calculateEndTime` prie pradžios prideda to bendrabučio trukmę. [Trukmės įrašymas](src/main/java/PostgresReservationSettingsRepository.java#L39) · [Trukmės skaitymas](src/main/java/PostgresReservationSettingsRepository.java#L19) · [Pabaigos skaičiavimas](src/main/java/ReservationSettings.java#L39)

**Pakartojamas bandymas.** Aplinka – veikiantis Docker Desktop ir pagal [README](README.md#paleidimas) paleista sistema. Prisijungimo duomenys pateikti tame pačiame README.

1. Abiejų administratorių formose nustatyti A ir B trukmes į 60 minučių. Tai svarbu ir pakartotinai naudojant DB.
2. Pasirinkti tą pačią būsimą datą ir pradžią abiem bendrabučiams. Nuo jos iki uždarymo A gyventojas ir jo mašina Nr. 2 turi turėti 90 laisvų minučių, o B gyventojas ir jo mašina Nr. 2 – 60.
3. A administratoriui pakeisti tik A trukmę į 90 minučių. Prisijungus B administratoriumi patikrinti, kad B liko 60 minučių.
4. Abiem gyventojams rezervuoti savo mašiną Nr. 2 nuo pasirinkto laiko. Pavyzdžiui, pradėjus 15:00, A rezervacija turi baigtis 16:30, o B – 16:00.
5. Paleisti `docker compose run --build --rm app mvn test` ir patikrinti, kad nėra nesėkmių, klaidų ar praleistų testų.

| Sėkmės kriterijus | Faktinis rezultatas | Išvada ir įrodymas |
| --- | --- | --- |
| Pakeitus A trukmę iš 60 į 90 min., B turi likti 60 min. Nuo 15:00 A rezervacija turėtų baigtis 16:30, B – 16:00. | 2026-12-05 atskiroje PostgreSQL bazėje abiem bendrabučiams iš pradžių buvo nustatyta po 60 min. A administratorius pakeitė trukmę į 90 min. Iš abiejų gyventojų paskyrų per HTTP rezervuota savo bendrabučio mašina Nr. 2 tam pačiam laikui (2031-01-15 15:00). Rezervacijų API grąžino A pabaigą 16:30 ir B pabaigą 16:00. | Tikslas pasiektas. [Integracinis testas](src/test/java/WebServerIntegrationTest.java#L129) pakeičia A nustatymą per HTTP, parenka pirmą abiem laisvą laiką ir per `ReservationService` patikrina abi trukmes. |
| Pakeitus A nustatymą, abiem bendrabučiams turi galioti tas pats konfliktų tikrinimo kodas ir praeiti esami testai. | Pakako pakeisti A nustatymą duomenų bazėje. Abiem rezervacijoms `createReservation` naudojo tuos pačius metodus `hasMachineConflict` ir `hasUserConflict`. Po pakeitimo sėkmingai įvykdytas 31 testas, įskaitant 19 II etapo scenarijų. | Tikslas pasiektas. [Rezervavimo metodas](src/main/java/ReservationService.java#L20) naudoja bendrabučio nustatymus. [Vienetinis testas](src/test/java/ReservationSettingsTest.java#L24) patikrina abi pabaigas su 90 ir 60 min. trukmėmis. |

2026-12-01 ankstesnės versijos visi 25 testai (21 be PostgreSQL ir 4 su PostgreSQL) paleisti su Docker Desktop, Java 21, Maven ir PostgreSQL 17. Visi praėjo tiek švarioje bazėje, tiek pradėjus bandymą su A nustatyta 960 min. ir B nustatyta 540 min. trukme. Trukmės keitimo testas abiem bendrabučiams paruošia po 60 min., per administratoriaus veiksmą pakeičia A į 90 min. ir pabaigoje atkuria ankstesnes reikšmes.

2026-12-04 prisijungimo, teisių, trukmės ir įvesties patikros išskirtos į atskirus HTTP testus. Su kiekvienu iš keturių darbo grafikų sėkmingai paleistas visas atnaujintas rinkinys (31 iš 31). [Darbo grafikai ir paleidimo komanda](README.md#automatiniai-testai).

```text
Tests run: 31, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

2026-12-06, pridėjus testą, kuris patikrina, kad abu API adresai autentifikuoja užklausas nepriklausomai nuo naršyklės sesijos, su „PostgreSQL 17“ sėkmingai įvykdyti visi 32 testai (0 klaidų, 0 praleistų testų). [Pridėtas API testas](src/test/java/WebServerIntegrationTest.java#L259)

Tą pačią dieną vienas PostgreSQL rezervacijų saugyklos testas išskaidytas į tris. Atskirai patikrinti išsaugotos rezervacijos duomenys, bendrabučių atskyrimas ir ištrynimas. Todėl rinkinio dydis padidėjo nuo 32 iki 34. Su „PostgreSQL 17“ praėjo visi 34 testai (0 klaidų, 0 praleistų testų). [Saugyklos testai](src/test/java/PostgresReservationRepositoryTest.java#L44)

Atskyrus rezervacijų ir laisvų laikų API prieigos patikras, su „PostgreSQL 17“ praėjo visi 35 testai. Abu adresai A gyventojui grąžino 200 už jo bendrabučio duomenis ir 403 už B bendrabučio duomenis. [Rezervacijų testas](src/test/java/WebServerIntegrationTest.java#L76) · [Laisvų laikų testas](src/test/java/WebServerIntegrationTest.java#L83)

Atskyrus rezervacijos pradžios laiko patikras, su „PostgreSQL 17“ praėjo visi 36 testai. Vienas testas tikrina, kad forma su `24:00` atmetama dėl netinkamo laiko, kitas – kad `13:33` neatitinka 30 min. žingsnio. [Netinkamos valandos testas](src/test/java/WebServerIntegrationTest.java#L158) · [Pradžios žingsnio testas](src/test/java/WebServerIntegrationTest.java#L168)

Iškėlus pakartotinio rezervavimo konfliktą į atskirą testą, praėjo 37 testai. Vėliau rezervavimo, atšaukimo ir gyventojo sąrašo patikros tapo trimis savarankiškais testais. Gyventojo ir svetimo bendrabučio administratoriaus teisių patikros taip pat atskirtos. Galutinio paleidimo su „PostgreSQL 17“ rezultatas – 40 iš 40, įskaitant 19 II etapo scenarijų. Nesėkmių, klaidų ir praleistų testų – 0.

## SaaS veikimas ir paleidimas

**Prisijungimas.** `HttpAuthentication.signIn` per `PostgresAccounts` patikrina slaptažodį. Jei prisijungti pavyksta, `SessionManager` sukuria sesiją, o naršyklė gauna `HttpOnly` slapuką. Sesija galioja iki 8 valandų. Atsijungus `signOut` ją panaikina. [Prisijungimo ir atsijungimo kodas](src/main/java/HttpAuthentication.java#L17) · [Atsijungimo testas](src/test/java/WebServerIntegrationTest.java#L243)

**Bendrabučių atskyrimas.** Serveris gauna bendrabučio ID iš patikrintos paskyros. A gyventojui paprašius B bendrabučio duomenų per API, `requireOwnDormitory` grąžina 403. Atšaukiant rezervaciją, `cancelReservation` jos ieško gyventojo bendrabutyje ir patikrina savininką bei pradžios laiką. Rankiniame bandyme A gyventojo bandymas atšaukti B rezervaciją grąžino 400, o B įrašas išliko. [Bendrabučio patikra](src/main/java/WebServer.java#L227) · [Atšaukimo taisyklė](src/main/java/ReservationService.java#L158) · [Skaitymo testas](src/test/java/ReservationServiceTest.java#L153) · [Atšaukimo testas](src/test/java/ReservationServiceTest.java#L162)

**Rolės.** Per `POST /admin/settings` A administratorius savo bendrabučiui gali nustatyti 90 min. ir gauna 200. Gyventojas už tą patį veiksmą gauna 403. Jei A administratorius nurodo B bendrabutį, serveris grąžina 403. Tas pats rolės patikrinimas taikomas kuriant gyventojo paskyrą. Nauja paskyra priskiriama administratoriaus bendrabučiui. [Trukmės keitimas](src/main/java/WebServer.java#L157) · [Paskyros kūrimas](src/main/java/WebServer.java#L166) · [Gyventojo teisių testas](src/test/java/WebServerIntegrationTest.java#L110) · [Administratoriaus bendrabučio patikra](src/test/java/WebServerIntegrationTest.java#L116) · [A ir B rezervacijų trukmės testas](src/test/java/WebServerIntegrationTest.java#L129)

Norint pakartoti svetimos rezervacijos atšaukimo bandymą, B gyventojas sukuria būsimą rezervaciją ir užsirašo jos numerį. A gyventojas prisijungia žemiau pateikta komanda, o `B_REZERVACIJOS_ID` pakeičia tuo tikru numeriu:

```bash
curl -i -c /tmp/laundry-a.cookies -d 'login=student_1_101&password=student_demo' http://localhost:8080/login
curl -i -b /tmp/laundry-a.cookies -d 'reservationId=B_REZERVACIJOS_ID' http://localhost:8080/cancel
```

Tikimasi 303 po prisijungimo ir 400 po atšaukimo bandymo. B gyventojas atnaujina savo puslapį ir patikrina, kad rezervacija išliko. Naršyklės ir terminalo sesijos yra atskiros.

**Darbo valandos formoje.** Serveris perskaito gyventojo bendrabučio darbo laiką iš PostgreSQL. Forma ir laisvų laikų paieška naudoja tą patį galimų pradžios laikų sąrašą. Bandomojoje bazėje pakeitus A atidarymą į 06:00, naršyklėje pavyko rezervuoti 06:00–07:00. B formos pirmasis pasirinkimas liko 07:00. [Laikų skaičiavimas](src/main/java/ReservationSettings.java#L47) · [Formos testas](src/test/java/ReservationSettingsTest.java#L46)

**Kliento konfigūracija.** A administratoriui pakeitus A trukmę į 90 min., B liko 60 min. Tai matyti ir abiejų rezervacijų pabaigose. Bandymo eiga ir rezultatai pateikti [palaikomumo skyriuje](#pagrindinis-kokybės-atributas).

**API užklausa.** Gavęs užklausą, kurios kelias prasideda `/api/`, serveris perskaito `Authorization: Basic` antraštę ir per `PostgresAccounts` patikrina paskyrą PostgreSQL bazėje. Pavyzdžiui, `GET /api/reservations` pagal patikrintos gyventojo paskyros bendrabutį ir naudotojo ID atrenka jo būsimas rezervacijas ir grąžina JSON. Trūkstant antraštės arba pateikus neteisingą slaptažodį, serveris grąžina 401 net turint galiojantį HTML sesijos slapuką. Užklausai pakanka joje pateiktų prisijungimo duomenų ir bendros duomenų bazės, todėl ją gali aptarnauti ir naujas serverio procesas. [Paskyros nustatymas](src/main/java/HttpAuthentication.java#L37) · [JSON atsakymas](src/main/java/WebServer.java#L176)

Integracinis testas į abu API adresus siunčia A gyventojo sesijos slapuką. Su vienu slapuku laukiamas 401, o pridėjus B gyventojo prisijungimo duomenis ir paprašius B duomenų – 200. [API autentifikavimo testas](src/test/java/WebServerIntegrationTest.java#L259)

**API prisijungimo patikra**

Pirmoji užklausa siunčiama be prisijungimo duomenų, antroji – su klaidingu slaptažodžiu. Per 2026-11-22 bandymą abi gavo `401 Unauthorized`.

```bash
curl -i http://localhost:8080/api/reservations
curl -i -u student_1_101:neteisingas http://localhost:8080/api/reservations
```

**Bendrabučių prieigos patikra**

A gyventojas prašo savo rezervacijų (`dormitoryId=1`). Tikėtinas atsakymas – `200 OK` ir jo būsimų rezervacijų sąrašas.

```bash
curl -i -u student_1_101:student_demo 'http://localhost:8080/api/reservations?dormitoryId=1'
```

Tas pats A gyventojas prašo B bendrabučio duomenų. Pakeičiamas tik bendrabučio numeris (`dormitoryId=2`). Tikėtinas atsakymas – `403 Forbidden`.

```bash
curl -i -u student_1_101:student_demo 'http://localhost:8080/api/reservations?dormitoryId=2'
```

**API patikra po perkrovimo**

Perkraukite programos konteinerį ir pakartokite A gyventojo užklausą su `dormitoryId=1`. Komanda palaukia, kol programa vėl priims užklausas. Palyginkite rezultatą su gautu prieš perkrovimą – laukiamas `200 OK` ir tas pats rezervacijų sąrašas.

```bash
docker compose restart app
curl -fsi --retry 30 --retry-all-errors --retry-delay 1 -u student_1_101:student_demo 'http://localhost:8080/api/reservations?dormitoryId=1'
```

2026-12-06 bandyme gyventojas per svetainę sukūrė rezervaciją 2031-01-15 nuo 15:00 iki 16:00. Su galiojančiu svetainės slapuku ir be `Basic` antraštės API grąžino 401. Su `Basic` ta pati API užklausa prieš programos perkrovimą ir po jo grąžino 200 ir identišką JSON su rezervacija. Po perkrovimo svetainė su ankstesniu slapuku nukreipė į `/login` (303).

**Vietinis paleidimas.** [README](README.md) nurodo pradinį pasiruošimą ir vieną paleidimo komandą: `docker compose up --build -d`. [compose.yaml](compose.yaml) perduoda `JDBC_URL`, `DB_USER`, `DB_PASSWORD` ir `PORT`, taip pat `TZ=Europe/Vilnius` Java konteineriui, o PostgreSQL konteineriui – DB pavadinimą bei prisijungimo duomenis. `setup` konteineris pritaiko [darbo laiko taisyklę](database/working_hours.sql) ir [paskyrų nustatymus](database/accounts.sql). Visi demonstraciniai prievadai pririšti prie `127.0.0.1`. Prieš paleidimą turi būti laisvi vietiniai 8080 ir 5433 prievadai; kitą juos naudojančią programą ar ankstesnę projekto versiją reikia sustabdyti. Rankiniame bandyme po `docker compose down` ir `docker compose up -d` rezervacijos, klientų nustatymai bei paskyros išliko PostgreSQL tome. Duomenų išlikimo bandyme `down` vykdomas be `-v`.

## Architektūros dokumentas ir AI

### Kas pasikeitė nuo I etapo ir kodėl

**Pradinis projektas:** [I etapo projektavimo dokumentas](I_etapas_projektavimo_dokumentas.md), ypač „Kokybės atributas“ ir „Pradinė sistemos struktūra“. Palaikomumo atributas ir jo 90/60 minučių tikslas nepakeisti.

| I etapo planas | Įgyvendintas sprendimas | Priežastis ir pasekmė |
| --- | --- | --- |
| Java, reliacinė DB, paprasta sąsaja ir API užklausos be serverio sesijos | Java 21 HTTP serveris, PostgreSQL, HTML formos ir du JSON GET adresai. HTML formoms pridėta sesija, kad gyventojas galėtų atlikti kelis veiksmus su vienu prisijungimu. | Perkrovus serverį naršyklės sesija baigiasi. API klientas kiekvieną kartą siunčia `Basic` antraštę, todėl ta pati užklausa veikia ir po perkrovimo. |
| A ir B trukmės nustatomos atskirai, rezervavimo taisyklė bendra | `reservation_minutes` laikoma kiekvieno bendrabučio DB eilutėje | 90/60 bandymas patvirtina I etapo palaikomumo tikslą |
| I etape pagrindinis modulis ir keturios gyventojo funkcijos; administratorius numatytas vėlesniam etapui | Išliko tos pačios gyventojo funkcijos, pridėti prisijungimas, administratoriaus trukmės keitimas ir paskyros kūrimas | Įgyvendintos III etapo rolės ir kliento nustatymas, nepakeičiant patvirtintos rezervavimo idėjos |

I etapo plane ateičiai minėtas ir administratoriaus mašinų valdymas. Mašinos sukuriamos iš pradinių DB duomenų. Administratorius gali keisti trukmę ir kurti gyventojų paskyras. Keturios I etapo gyventojo funkcijos įgyvendintos. Tai sąmoningai apribota apimtis pagal III etapo bazinius kriterijus.

### AI panaudojimas

| Priemonė ir paskirtis | Panaudota | Atmesta ar pakeista ir kodėl | Patikrinimas |
| --- | --- | --- | --- |
| ChatGPT/Codex: Java, SQL, testų pagalba | HTTP maršrutų, JDBC prieigos, rezervavimo ir testų kodas; vėliau prisijungimo forma su atsijungimu ir HTML perkėlimas į `PageRenderer`, prisijungimo ir slapukų tvarkymas `HttpAuthentication` klasėje bei sesijų saugojimas `SessionManager` klasėje | Pasirinktas paprastas HTML be JavaScript karkaso, kad sąsają būtų lengva suprasti ir paaiškinti; rezervavimo taisyklės paliktos Java modulyje. Kodo peržiūros metu iš HTML pašalinta atsitiktinai įklijuota terminalo komanda | Su Codex atkurti 19 II etapo scenarijų. Peržiūrint testus atskirtos rezervavimo ir teisių patikros. Pavienes HTML teksto paieškas pakeitė viso formos laikų sąrašo palyginimas. Į bandomąją kopiją pridėjus papildomą 07:15 pasirinkimą, testas jį aptiko. Galutinėje versijoje su „PostgreSQL 17“ praėjo visi 40 testų. |
| ChatGPT/Codex: dokumento tekstas | README ir šio dokumento struktūros juodraščiai | Schemoje patikslinta, kad `ReservationSettings` tikrina pradžios žingsnį ir skaičiuoja pabaigą, o `ReservationService` tikrina darbo valandas ir konfliktus. API apraše atskirai paaiškintos sesijos ir `Basic` užklausos. | Schemos veiksmai sutikrinti su Java metodais, o 90/60 bandymo rezultatai – su testų patikromis. |
| Gemini Pro: I etapo plano peržiūra | I etape aptarti plano pasiūlymai; galutiniame kode Gemini nenaudojamas | Nepasirinkti nepatikrinti arba šiai apimčiai nereikalingi pasiūlymai | I etapo dokumento palyginimas su užduoties reikalavimais |

Rezervavimo sprendimą priima Java kodas pagal bendrabučio nustatymus ir esamas rezervacijas. AI įrankiai naudoti kuriant ir tikrinant projektą.
