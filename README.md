# Bendrabučių skalbyklų rezervavimo sistema

Galutinė III kursinio darbo dalis. Sistema aptarnauja du bendrabučius: gyventojas mato savo bendrabučio mašinų laisvus laikus, sukuria rezervaciją, peržiūri ir atšaukia savo būsimas rezervacijas. Administratorius keičia savo bendrabučio rezervacijos trukmę ir kuria gyventojų paskyras. Sistemos sandara, ryšys su I etapu ir kokybės atributo bandymas pateikti [architektūros dokumente](III_etapas_architektura.md).

## Etapų dokumentai

- [I etapo projektavimo dokumentas](I_etapas_projektavimo_dokumentas.md).
- [II etapo prototipo aprašas (istorinis)](II_etapas_README.md).
- [III etapo architektūros dokumentas](III_etapas_architektura.md).

## Paleidimas

Reikia veikiančio Docker Desktop su Docker Compose. Java, Maven ir PostgreSQL atskirai įdiegti nereikia. Vietiniai prievadai 8080 (svetainė) ir 5433 (DB) turi būti laisvi: prieš paleidimą sustabdykite kitą juos naudojančią programą arba ankstesnę projekto versiją.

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

Laikai įvedami Lietuvos laiku (`Europe/Vilnius`). Pasirinkus datą, pradžios laikas pasirenkamas iš vieno sąrašo. Forma naudoja gyventojo bendrabučio darbo valandas ir rezervacijos trukmę iš PostgreSQL. Ji siūlo laikus kas 30 minučių, kad skalbimas baigtųsi iki uždarymo. Kurie iš šių laikų laisvi pasirinktą dieną, rodo skiltis „Laisvi laikai“. Pradinis abiejų bendrabučių darbo laikas yra 07:00–23:00. Administratorius gali pasirinkti 1–960 minučių trukmę.

Sustabdymas: `docker compose down`. PostgreSQL duomenys išlieka Docker tome; jo trinti nereikia. `setup` paslauga pritaiko [accounts.sql](database/accounts.sql) ir jau anksčiau sukurtai vietinei bazei.

## Ką galima patikrinti

- A gyventojas rezervuoja savo mašiną būsimam laikui, mato rezervaciją ir gali ją atšaukti. Jei mašina tuo metu užimta, rezervacija atmetama.
- A gyventojo `GET /api/reservations?dormitoryId=2` grąžina 403. Be tinkamo prisijungimo API grąžina 401.
- Abiejų bendrabučių administratoriai iš pradžių nustato 60 min. trukmę. Tada A administratorius ją pakeičia į 90 min. Abu gyventojai pasirenka tą patį laisvą laiką, nuo kurio jų rezervacijos telpa į darbo valandas. Pavyzdžiui, pradėjus 15:00, A rezervacija baigiasi 16:30, o B – 16:00. [Bandymo žingsniai ir rezultatai](III_etapas_architektura.md#pagrindinis-kokybės-atributas).
- Gyventojas negali keisti administratoriaus nustatymų (403). A administratorius negali pakeisti B nustatymų (403).

Puslapis naudoja HTML formas be JavaScript. Prisijungus serveris sukuria 8 valandų sesiją ir naršyklei perduoda `HttpOnly` slapuką; atsijungus sesija panaikinama. Perkrovus serverį reikia prisijungti iš naujo. JSON adresai: `GET /api/reservations` ir `GET /api/availability?machineId=2&date=2030-11-20`. Naršyklė juos pasiekia su sesijos slapuku; tiesioginės API užklausos taip pat priima `Authorization: Basic` antraštę, bet naršyklės puslapiai ją ignoruoja.

## Automatiniai testai

Po Docker Desktop paleidimo projekto aplanke vykdykite:

```bash
docker compose run --build --rm app mvn test
```

Abu rezervavimo integraciniai testai kviečia `getAvailableStartTimes`. Šis metodas pagal bendrabučio ID iš PostgreSQL gauna darbo valandas, rezervacijos trukmę ir esamas rezervacijas. Rezervavimo ir atšaukimo testas pasirenka pirmą laisvą A laiką. Trukmės testui reikia bent vieno laiko, kuris laisvas abiejuose bendrabučiuose. Testas pasirenka pirmą tokį laiką ir patikrina, ar nuo jo A rezervacija trunka 90 min., o B – 60 min. [Rezervavimo ir atšaukimo testas](src/test/java/WebServerIntegrationTest.java#L108) · [Trukmės testas](src/test/java/WebServerIntegrationTest.java#L61).

2026-12-04 bandymams naudota atskira PostgreSQL bazė. Keitėsi A bendrabučio darbo valandos, o B visada dirbo 07:00–23:00.

| A bendrabučio darbo laikas | Praėjo | Praleista |
| --- | --- | --- |
| 07:00–23:00 | 25 iš 25 | 0 |
| 06:00–23:00 | 25 iš 25 | 0 |
| 08:00–23:00 | 25 iš 25 | 0 |
| 07:00–16:00 | 25 iš 25 | 0 |

Norėdami pakartoti bandymą, paleistoje bandomojoje bazėje nustatykite A darbo pradžią ir pabaigą. Šis pavyzdys nustato 08:00–23:00. Tada dar kartą paleiskite testų komandą.

```bash
docker compose exec db psql -U laundry -d laundry -c "UPDATE dormitories SET opens_at = '08:00', closes_at = '23:00' WHERE id = 1;"
```

| Testų klasė | Ką įrodo |
| --- | --- |
| [ReservationServiceTest](src/test/java/ReservationServiceTest.java) | Visi 19 II etapo scenarijų. Jie tikrina rezervavimą, laiko ribas, mašinos ir gyventojo konfliktus, prieigą prie savų rezervacijų ir atšaukimą |
| [ReservationSettingsTest](src/test/java/ReservationSettingsTest.java) | A rezervacija trunka 90 minučių, B – 60 minučių. Atskirai tikrinama, kokius pradžios laikus siūlo 06:00 atsidarančio bendrabučio forma. |
| [PostgresReservationRepositoryTest](src/test/java/PostgresReservationRepositoryTest.java) | Rezervacijos įrašymas, perskaitymas nauju DB prieigos objektu ir bendrabučių atskyrimas |
| [WebServerIntegrationTest](src/test/java/WebServerIntegrationTest.java) | Prisijungimas ir teisės, bendrabučio trukmės keitimas, laisvų laikų peržiūra, rezervacijos kūrimas, skaitymas ir atšaukimas. Atsijungus užklausa su tuo pačiu slapuku gauna 401. |

Rinkinyje yra 21 vienetinis testas ir 4 integraciniai testai su PostgreSQL. Nurodyta Docker komanda paleidžia juos visus. Paleidus Maven be `JDBC_URL`, keturi integraciniai testai praleidžiami.

## Kur rasti kodą

| Veiksmas | Pradėti nuo |
| --- | --- |
| Sesijos sukūrimas, paieška ir panaikinimas | [SessionManager](src/main/java/SessionManager.java) |
| Formos ir URL laukų nuskaitymas | [RequestFields](src/main/java/RequestFields.java) |
| HTML formos, sąrašai ir pranešimai | [PageRenderer](src/main/java/PageRenderer.java) |
| HTTP maršrutai | [WebServer.routeAuthenticatedRequest](src/main/java/WebServer.java#L95) |
| Prisijungimas, slapukas ir atsijungimas | [HttpAuthentication](src/main/java/HttpAuthentication.java), [PostgresAccounts](src/main/java/PostgresAccounts.java) |
| Rolės ir bendrabučio prieiga | [WebServer](src/main/java/WebServer.java) |
| Rezervacijos sukūrimas ir taisyklės | [WebServer.handleReservationCreation](src/main/java/WebServer.java#L138) → [ReservationService.createReservation](src/main/java/ReservationService.java#L20) → [PostgresReservationRepository.save](src/main/java/PostgresReservationRepository.java#L39) |
| Laisvi laikai, savos rezervacijos, atšaukimas | [ReservationService.getAvailableStartTimes](src/main/java/ReservationService.java#L119), `getUpcomingReservationsForUser`, `cancelReservation` |
| Atskiri bendrabučio nustatymai | [PostgresReservationSettingsRepository](src/main/java/PostgresReservationSettingsRepository.java#L19) |
| DB lentelės ir paskyros | [init.sql](database/init.sql), [accounts.sql](database/accounts.sql) |

Patvirtinto [I etapo plano](I_etapas_projektavimo_dokumentas.md) keturios gyventojo funkcijos ir palaikomumo tikslas išlaikyti. Galutinėje versijoje testais tikrinamos II etape įgyvendintos rezervavimo taisyklės. III etape pridėta PostgreSQL, prisijungimas, administratoriaus veiksmai ir paprastas HTML puslapis.
