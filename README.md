# Bendrabučių skalbyklų rezervavimo sistema

Galutinė III kursinio darbo dalis. Sistema aptarnauja du bendrabučius: gyventojas mato savo bendrabučio mašinų laisvus laikus, sukuria rezervaciją, peržiūri ir atšaukia savo būsimas rezervacijas. Administratorius keičia savo bendrabučio rezervacijos trukmę ir kuria gyventojų paskyras. Sistemos sandara, ryšys su I etapu ir kokybės atributo bandymas pateikti [architektūros dokumente](III_etapas_architektura.md).

## Etapų dokumentai

- [I etapo projektavimo dokumentas](I_etapas_projektavimo_dokumentas.md).
- [II etapo prototipo aprašas (istorinis)](II_etapas_README.md).
- [III etapo architektūros dokumentas](III_etapas_architektura.md).

## Paleidimas

Paleidimas patikrintas su Docker Desktop 4.99.0 ir Docker Compose 5.7.0. Konteineriuose naudojami Java 21, Maven 3.9.9 ir PostgreSQL 17. Prieš paleidimą įjunkite Docker Desktop ir įsitikinkite, kad vietiniai prievadai 8080 (svetainė) ir 5433 (DB) laisvi.

1. Atsidarykite terminalą projekto aplanke.
2. Paleiskite vieną komandą: `docker compose up --build -d`.
3. Atidarykite `http://localhost:8080`. Prisijunkite puslapio formoje su viena iš žemiau pateiktų paskyrų.

| Prisijungimo vardas | Slaptažodis | Teisės |
| --- | --- | --- |
| `student_1_101` | `student_demo` | A bendrabučio gyventojas |
| `student_2_101` | `student_demo` | B bendrabučio gyventojas |
| `admin_1` | `admin_demo` | A bendrabučio administratorius |
| `admin_2` | `admin_demo` | B bendrabučio administratorius |

Abiejuose bendrabučiuose iš pradžių yra mašinos Nr. 2 ir 3. Naują gyventojo paskyrą savo bendrabutyje sukuria administratorius. Norėdami pakeisti paskyrą, paspauskite **Atsijungti** ir prisijunkite kitu vardu tame pačiame lange. Demonstraciniai slaptažodžiai ir `127.0.0.1` prievadai skirti vietiniam naudojimui.

Laikai įvedami Lietuvos laiku (`Europe/Vilnius`). Pasirinkus datą, pradžios laikas pasirenkamas iš vieno sąrašo. Forma naudoja gyventojo bendrabučio darbo valandas ir rezervacijos trukmę iš PostgreSQL. Ji siūlo laikus kas 30 minučių, kad skalbimas baigtųsi iki uždarymo. Kurie iš šių laikų laisvi pasirinktą dieną, rodo skiltis „Laisvi laikai“. Pradinis abiejų bendrabučių darbo laikas yra 07:00–23:00. Keičiant grafiką tiesiogiai duomenų bazėje, abu laikai turi priklausyti tai pačiai dienai (00:00–23:59), o uždarymas turi būti vėliau už atidarymą. Darbo laikai saugomi minutės tikslumu. PostgreSQL priima `07:10` ir atmeta `07:10:15`. Trukmę keiskite administratoriaus formoje, kur serveris tikrina 1–120 minučių ribas. Jei ankstesnėje versijoje bendrabučiui buvo nustatyta ilgesnė trukmė, prieš kuriant naujas rezervacijas ar leidžiant testus administratorius turi pasirinkti iki 120 min. trukmę. Jau sukurtų rezervacijų pabaigos lieka tokios, kokios įrašytos bazėje. Keičiant `reservation_minutes` tiesiogiai per SQL, šių ribų reikia laikytis rankiniu būdu. Formos ir serverio ribos apibrėžtos [`ReservationSettings` klasėje](src/main/java/ReservationSettings.java).

Sustabdymas: `docker compose down`. PostgreSQL duomenys išlieka Docker tome. `setup` paslauga esamai bazei pritaiko [darbo laiko taisyklę](database/working_hours.sql) ir [paskyrų nustatymus](database/accounts.sql). Jei senoje bazėje darbo laikas įrašytas su sekundėmis, prieš atnaujinant reikia nurodyti norimą valandą ir minutę.

## Ką galima patikrinti

- A gyventojas rezervuoja savo mašiną būsimam laikui, mato rezervaciją ir gali ją atšaukti. Jei mašina tuo metu užimta, rezervacija atmetama.
- A gyventojo `GET /api/reservations?dormitoryId=2` grąžina 403. Be tinkamo prisijungimo API grąžina 401.
- Abiejų bendrabučių administratoriai iš pradžių nustato 60 min. trukmę. Tada A administratorius ją pakeičia į 90 min. Abu gyventojai pasirenka tą patį laisvą laiką, nuo kurio jų rezervacijos telpa į darbo valandas. Pavyzdžiui, pradėjus 15:00, A rezervacija baigiasi 16:30, o B – 16:00. [Bandymo žingsniai ir rezultatai](III_etapas_architektura.md#pagrindinis-kokybės-atributas).
- Gyventojas negali keisti administratoriaus nustatymų (403). A administratorius negali pakeisti B nustatymų (403).

Naršyklės sąsaja naudoja HTML formas be JavaScript. Prisijungus serveris sukuria iki 8 valandų galiojančią sesiją ir perduoda `HttpOnly` slapuką. Atsijungus arba perkrovus serverį, norint vėl atverti savo puslapį reikia prisijungti iš naujo.

Abu JSON API adresai (`GET /api/reservations` ir `GET /api/availability?machineId=2&date=2030-11-20`) kiekvienoje užklausoje reikalauja `Authorization: Basic` antraštės. Gavęs vien naršyklės slapuką, API grąžina 401. Paleidus sistemą, šia komanda galima gauti A gyventojo būsimų rezervacijų sąrašą dar prieš pirmą prisijungimą per HTML formą. Tikėtinas atsakymas – HTTP 200 ir JSON masyvas. Jei rezervacijų nėra, grąžinama `[]`.

```bash
curl -i -u student_1_101:student_demo http://localhost:8080/api/reservations
```

## Automatiniai testai

Po Docker Desktop paleidimo projekto aplanke vykdykite:

```bash
docker compose run --build --rm app mvn test
```

2026-12-06 su atskira „PostgreSQL 17“ baze praėjo visi 40 testų, įskaitant abiejų API adresų autentifikavimo ir svetainės atsijungimo patikras. Klaidų ir praleistų testų buvo 0.

Vienas HTTP testas patikrina, kad rezervuota pradžia dingsta iš laisvų laikų, kitas pats sukuria rezervaciją ir patikrina, kad ją atšaukus pradžia vėl siūloma. Trečias tikrina, kad gyventojo rezervacijų API rodo rezervacijos numerį iki atšaukimo. [Rezervuotas laikas](src/test/java/WebServerIntegrationTest.java#L178) · [Laikas po atšaukimo](src/test/java/WebServerIntegrationTest.java#L194) · [Gyventojo rezervacijų sąrašas](src/test/java/WebServerIntegrationTest.java#L210).

Pakartojus tą pačią rezervacijos formą, serveris grąžina 400 ir pranešimą „Pasirinktas laikas jau užimtas.“ Bazėje lieka viena to laiko rezervacija. Trukmės teste pakeitus A nustatymą, nuo tos pačios pradžios A rezervacija trunka 90 min., o B – 60 min. [Pakartotinis rezervavimas](src/test/java/WebServerIntegrationTest.java#L223) · [Trukmės testas](src/test/java/WebServerIntegrationTest.java#L129).

2026-12-04 bandymams naudota atskira PostgreSQL bazė. Keitėsi A bendrabučio darbo valandos, o B visada dirbo 07:00–23:00.

| A bendrabučio darbo laikas | Praėjo | Praleista |
| --- | --- | --- |
| 07:00–23:00 | 31 iš 31 | 0 |
| 06:00–23:00 | 31 iš 31 | 0 |
| 08:00–23:00 | 31 iš 31 | 0 |
| 07:00–16:00 | 31 iš 31 | 0 |

Ankstesnėje versijoje, kai buvo leidžiamos ilgesnės rezervacijos, su 07:00–23:00 grafiku taip pat išbandytos pradinės 960 ir 540 min. trukmės. Praėjo visi 31 testas. Po kiekvieno paleidimo patikrinta, kad darbo valandos ir pradinės trukmės sutampa su reikšmėmis prieš bandymą, o bandomųjų rezervacijų bazėje liko 0.

Norėdami pakartoti bandymą, paleistoje bandomojoje bazėje nustatykite A darbo pradžią ir pabaigą. Šis pavyzdys nustato 08:00–23:00. Tada dar kartą paleiskite testų komandą.

```bash
docker compose exec db psql -U laundry -d laundry -c "UPDATE dormitories SET opens_at = '08:00', closes_at = '23:00' WHERE id = 1;"
```

| Testų klasė | Ką įrodo |
| --- | --- |
| [ReservationServiceTest](src/test/java/ReservationServiceTest.java) | Visi 19 II etapo scenarijų. Jie tikrina rezervavimą, laiko ribas, mašinos ir gyventojo konfliktus, prieigą prie savų rezervacijų ir atšaukimą |
| [ReservationSettingsTest](src/test/java/ReservationSettingsTest.java) | Su teste nurodytais A ir B nustatymais pradėjus 15:00, pabaiga yra atitinkamai 16:30 ir 16:00. Kai skalbykla dirba 06:00–08:15 ir rezervacija trunka 60 min., antras testas palygina visą formos siūlomų pradžių sąrašą su `06:00`, `06:30`, `07:00`. |
| [PostgresReservationRepositoryTest](src/test/java/PostgresReservationRepositoryTest.java) | Trys testai atskirai tikrina, ar per kitą saugyklos objektą perskaitomi visi įrašytos rezervacijos duomenys, ar rezervacija matoma tik savo bendrabutyje ir ar ištrynus pasirinktą rezervaciją kitas to paties gyventojo įrašas išlieka. |
| [WebServerIntegrationTest](src/test/java/WebServerIntegrationTest.java) | 16 HTTP testų tikrina API užklausų autentifikavimą, naršyklės sesiją ir atsijungimą, prieigą prie rezervacijų ir laisvų laikų pagal bendrabutį, gyventojo ir svetimo bendrabučio administratoriaus teises keisti trukmę, 120 ir 121 min. ribinius atvejus, A ir B rezervacijų trukmes, netinkamą datą, laiką ir rezervacijos pradžios žingsnį bei rezervacijos atšaukimą ir pakartotinio rezervavimo konfliktą. |

Rinkinyje yra 40 testų. 20 vienetinių testų tikrina rezervavimo taisykles ir trukmės skaičiavimą. Vienas testas tikrina formos siūlomus laikus naudodamas projekto HTML šabloną. Dar 19 integracinių testų naudoja PostgreSQL. Nurodyta Docker komanda paleidžia visą rinkinį. Paleidus Maven be `JDBC_URL`, šie 19 testų praleidžiami.

## Kur rasti kodą

| Veiksmas | Pradėti nuo |
| --- | --- |
| Sesijos sukūrimas, paieška ir panaikinimas | [SessionManager](src/main/java/SessionManager.java) |
| Formos ir URL laukų nuskaitymas | [RequestFields](src/main/java/RequestFields.java) |
| HTML formos, sąrašai ir pranešimai | [PageRenderer](src/main/java/PageRenderer.java) |
| HTTP maršrutai | [WebServer.routeAuthenticatedRequest](src/main/java/WebServer.java#L95) |
| Prisijungimas, slapukas ir atsijungimas | [HttpAuthentication](src/main/java/HttpAuthentication.java), [PostgresAccounts](src/main/java/PostgresAccounts.java) |
| Naujo gyventojo vardo, prisijungimo vardo ir slaptažodžio taisyklės | [ResidentRegistrationRules](src/main/java/ResidentRegistrationRules.java) |
| Rolės ir bendrabučio prieiga | [WebServer](src/main/java/WebServer.java) |
| Rezervacijos sukūrimas ir taisyklės | [WebServer.handleReservationCreation](src/main/java/WebServer.java#L138) → [ReservationService.createReservation](src/main/java/ReservationService.java#L20) → [PostgresReservationRepository.save](src/main/java/PostgresReservationRepository.java#L39) |
| Pradžios laiko žingsnis ir rezervacijos pabaiga | [ReservationSettings.matchesStartStep](src/main/java/ReservationSettings.java#L34) tikrina, ar pradžia atitinka žingsnį. [ReservationSettings.calculateEndTime](src/main/java/ReservationSettings.java#L39) prie pradžios prideda bendrabučio rezervacijos trukmę. |
| Laisvi laikai, savos rezervacijos, atšaukimas | [ReservationService.getAvailableStartTimes](src/main/java/ReservationService.java#L116), `getUpcomingReservationsForUser`, `cancelReservation` |
| Atskiri bendrabučio nustatymai | [PostgresReservationSettingsRepository](src/main/java/PostgresReservationSettingsRepository.java#L19) |
| DB lentelės ir paskyros | [init.sql](database/init.sql), [accounts.sql](database/accounts.sql) |

Patvirtinto [I etapo plano](I_etapas_projektavimo_dokumentas.md) keturios gyventojo funkcijos ir palaikomumo tikslas išlaikyti. Galutinėje versijoje testais tikrinamos II etape įgyvendintos rezervavimo taisyklės. III etape pridėta PostgreSQL, prisijungimas, administratoriaus veiksmai ir paprastas HTML puslapis.
