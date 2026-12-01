# SportCenter — Sports Centre Management Web Application

A full-stack web application for running a community sports centre: owners manage activities and
staff, instructors propose and run classes, and customers browse the schedule and register for
sessions.

Spring Boot REST backend, PostgreSQL persistence, and a Vue.js single-page frontend.

Built as a team project for ECSE 321 (Software Engineering) at McGill University, Winter 2024.

## What it does

Three roles, each with their own surface in the app:

| Role | Can do |
|---|---|
| **Owner** | Manage activities and instructors, approve or reject proposed activities, manage every account |
| **Instructor** | Propose new activities, request schedule changes, view assigned activities, manage their own account |
| **Customer** | Browse the schedule, register for activities, view their own registrations, manage their own account |

## Architecture

A conventional layered Spring Boot application, with a deliberate DTO layer so that persistence
entities never cross the HTTP boundary.

```
HTTP ──▶ controller ──▶ service ──▶ dao (Spring Data JPA) ──▶ model
             │              │            │                     │
             └── dto ───────┘            └── PostgreSQL ◀──────┘
```

| Layer | Package | Contents |
|---|---|---|
| Controllers | `controller/` | 4 REST controllers exposing **69 endpoints** — account, activity, scheduled activity, registration |
| Services | `service/` | 4 services holding the business rules |
| Repositories | `dao/` | 7 Spring Data JPA repositories |
| Domain | `model/` | 8 entities — Account, AccountRole, Activity, ScheduledActivity, Registration, Customer, Instructor, Owner |
| Transfer objects | `dto/` | 8 DTOs plus an `ErrorDto`, mapping the entity graph to flat API payloads |

The domain model was specified in **Umple** — see `sportcenter/src/main/java/SportCenter.ump` —
and the entity classes generated from that model, which is why the model layer carries Umple's
generated structure rather than hand-written getters and associations.

That model declares nine classes. One of them, `SportCenter`, is an aggregate root that owns every
entity, and it never received a JPA mapping, so the persisted model is the eight drawn below.
`ScheduledActivity.capacity` went the other way: it exists in the Java model and not in the `.ump`,
added when the capacity rule was written.

![SportCenter domain model. Each Account has at most one of each role, and Customer, Instructor and Owner inherit from the abstract AccountRole. An Instructor supervises many ScheduledActivities, an Activity is scheduled many times, and a Customer holds many Registrations, each one pointing at a single ScheduledActivity.](docs/domain-model.svg)

`Registration` is the join entity between `Customer` and `ScheduledActivity`, and that is why the
capacity and duplicate checks in `RegistrationManagementService` are two queries against one table
rather than a walk over the session list.

## Registration rules

Registration is the part with real logic in it. `RegistrationManagementService.createRegistration`
enforces, in order:

| Guard | Behaviour |
|---|---|
| Activity exists | Rejects an unknown `scheduledActivityId` |
| Not already registered | Rejects a duplicate registration for the same customer and activity |
| Not in the past | Rejects registration for a session whose date has passed |
| Not at capacity | Rejects registration once sign-ups reach the activity's capacity |

Activities themselves are proposed by instructors and stay pending until an owner approves them.

**Known gap, stated plainly:** the original project brief called for schedule-conflict detection —
blocking a registration that overlaps another session the customer is already enrolled in. That is
**not implemented**; the four guards above are what actually ship. The service layer has the
repository methods needed to build it (`getScheduledActivitiesByCustomerId`), but the time-overlap
check was never written.

## Testing

19 test classes across three levels, which is the part of the project that most reflects how it
was built:

| Level | Count | What it covers |
|---|---|---|
| Persistence | 7 | Repository round-trips for accounts, activities, customers, instructors, owners, registrations, scheduled activities |
| Service | 7 | Business rules per role — account, customer, instructor, owner, activity, registration, scheduled activity |
| Integration | 4 | End-to-end flows through the REST layer against the database |

## Frontend

A Vue 2 single-page application with a webpack build, with views split by role:

```
src/components/
├── authentification/   Login, CreateAccount, ForgotPassword
├── account/            Customer / Instructor / Owner account pages
├── activity/           Manage, Propose, Schedule, View, Update/Delete
├── instructors/        Manage and view instructors
└── myActivities/       A customer's own registrations
```

## Running it

Needs **JDK 17** and a local **PostgreSQL**.

**Backend:**

```bash
createdb sportcenter
cd sportcenter
./gradlew bootRun
```

Set your database credentials in `sportcenter/src/main/resources/application.properties` — the
committed file carries placeholders. The schema is generated by Hibernate from the entity model
(`ddl-auto=update`), so there is no migration step.

**Frontend:**

```bash
cd sportcenter-frontend
npm install
npm run dev
```

**Tests:**

```bash
cd sportcenter && ./gradlew test
```

## Demo data

An empty database means empty pages. `DemoDataSeeder` fills one in: an owner, four instructors
(one still pending approval), twelve customers, ten activities (one waiting to be approved), fifteen
scheduled sessions across five days, and 98 registrations, with two sessions already at capacity.

```bash
cd sportcenter
./gradlew bootRun --args='--spring.profiles.active=demo'
```

Every row is created through the service layer, so the seeded data obeys the same business rules
as data entered in the UI: no overlapping sessions, no full classes, no double registration. The
seeder only runs when no account exists yet, so restarting is safe, and it does nothing at all on
the default profile.

Seeded logins — `owner` / `owner` for the owner dashboard, or any instructor (`marta.kowalski`) and
customer (`alex.tremblay`) username with the password `Password123`.

If your database already holds accounts, the seeder skips itself. Point it at a fresh database, or
clear the tables, to see the data.

## About this repository

A cleaned copy of the team's original course repository. Removed were a committed `node_modules/`
tree (270 files), 10 compiled `.class` files and macOS/IDE artefacts, taking it from 404 tracked
files and 19 MB down to 118 files and 1.7 MB. The application code, tests and Umple model are
otherwise unchanged.

The original repository, with its full commit history and authorship intact, remains at
[McGill-ECSE321-Winter2024/project-group-1](https://github.com/McGill-ECSE321-Winter2024/project-group-1).

## Team

Built as a team of six for a course project; the work was shared across the group.
