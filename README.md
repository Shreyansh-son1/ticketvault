# TicketVault — Concurrent Seat Booking API

A Spring Boot REST service for event seat reservations that guarantees no
seat is ever sold twice, using optimistic locking with retry, time-bound
holds, and idempotent booking requests.

## Stack

Java 17 · Spring Boot 3.2 · Spring Data JPA · PostgreSQL · Flyway ·
Spring Security (JWT) · Spring Retry · springdoc-openapi · JUnit 5 · Docker

## Run it

```bash
docker compose up --build
```

Then open `http://localhost:8080/swagger-ui.html`.

## Run the tests (incl. the concurrency test)

```bash
mvn test
```

`BookingConcurrencyTest` fires 20 threads at the same seat simultaneously
and asserts exactly one booking succeeds and the seat's status/version are
consistent afterward — this is the core proof of the project.

## Why this project

Most fresher CRUD projects have no interesting failure mode. This one does:
what happens when two users click "Book" on the same seat at the same
millisecond? The `BookingService.createBooking()` method (see the Javadoc
inside it) walks through the optimistic-locking strategy, the retry/backoff
policy, and why optimistic locking was chosen over `SELECT ... FOR UPDATE`.

See the full write-up and resume bullets in the message this project was
generated from.

## API surface

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | /api/auth/register | none | |
| POST | /api/auth/login | none | |
| GET | /api/events | none | |
| GET | /api/events/{id} | none | seat-level detail |
| POST | /api/bookings | JWT | body: `{eventId, seatIds[]}`, optional `Idempotency-Key` header |
| POST | /api/bookings/{id}/confirm | JWT (owner) | HELD -> BOOKED |
| POST | /api/bookings/{id}/cancel | JWT (owner) | releases seats |
| GET | /api/bookings/me | JWT | |

## Resume bullets

```
• TicketVault — Concurrent Seat Booking API                    Github
  Java 17, Spring Boot 3, Spring Security (JWT), JPA/Hibernate, PostgreSQL, Docker
  – Built a REST booking service that guarantees no seat is sold twice, using JPA
    optimistic locking (@Version) with bounded retry and backoff; proved correctness
    with a 20-thread concurrency test asserting exactly one winner per contested seat.
  – Designed idempotent booking endpoints keyed on a client Idempotency-Key header so
    retried or duplicated POSTs return the original booking instead of double-holding.
  – Implemented 10-minute seat holds with a scheduled sweeper, keeping expiry logic
    idempotent so correctness does not depend on the job running on time.
  – Stateless JWT auth with BCrypt, Flyway-managed schema, centralised exception
    handling with RFC-style error bodies, and OpenAPI docs; containerised with Docker.
```

---
*Built with an AI coding assistant; the design, concurrency logic and tests were reviewed and verified by me.*
