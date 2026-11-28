# Car Park

A small REST service for a car park: vehicles check in, check out and get a bill for the time they stayed.

## Requirements

- Java 25
- No local Maven needed, the project ships with the Maven wrapper

## Running

```bash
./mvnw spring-boot:run
```

On Windows use `mvnw.cmd spring-boot:run`. The service starts on `http://localhost:8080`.

## Tests

```bash
./mvnw test
```

## API

### Check occupancy

`GET /parking`

```json
{ "availableSpaces": 1, "occupiedSpaces": 1 }
```

### Check in

`POST /parking`

```bash
curl -X POST http://localhost:8080/parking \
  -H "Content-Type: application/json" \
  -d '{"vehicleReg": "LON 11111", "vehicleType": 1}'
```

| `vehicleType` | Vehicle |
|---|---|
| 1 | small |
| 2 | medium |
| 3 | large |

| Status | When |
|---|---|
| 200 | Vehicle parked, returns `vehicleReg`, `timeIn` and the `ticketId` needed to check out |
| 400 | `vehicleReg` is blank or `vehicleType` is not 1-3 |
| 409 | `detail` is `Car park is full` or `Vehicle is already parked` |

```json
{ "vehicleReg": "LON 11111", "timeIn": "2026-11-22T12:00:00Z", "ticketId": "3f0c8d1e-9b1a-4c52-8a54-2f6f2c1b7a10" }
```

The registration number is returned in canonical form: upper case, with surrounding whitespace removed and runs of whitespace collapsed to a single space. `lon  11111` and `LON 11111` are the same vehicle, for check-in and check-out alike.

### Check out

`POST /parking/bill`

The `ticketId` returned at check-in is required: only the driver who holds it can check the vehicle out.

```bash
curl -X POST http://localhost:8080/parking/bill \
  -H "Content-Type: application/json" \
  -d '{"vehicleReg": "LON 11111", "ticketId": "3f0c8d1e-9b1a-4c52-8a54-2f6f2c1b7a10"}'
```

| Status | When |
|---|---|
| 200 | Returns the bill |
| 400 | `vehicleReg` or `ticketId` is blank |
| 404 | The vehicle is not parked, or the `ticketId` does not match (the vehicle stays parked) |

```json
{
  "vehicleReg": "LON 11111",
  "vehicleCharge": 12.00,
  "timeIn": "2026-11-22T12:00:00Z",
  "timeOut": "2026-11-22T12:10:00Z"
}
```

### Errors

Errors use the [Problem Details](https://www.rfc-editor.org/rfc/rfc9457) format. The reason is in `detail`:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "vehicleType must be between 1 and 3",
  "instance": "/parking"
}
```

## Charging

- Small vehicles pay £1 per minute, medium £2, large £3.
- Only whole minutes count, so 4 minutes 59 seconds is 4 minutes.
- Every full 5 minutes adds £1.

| Vehicle | 4 min | 5 min | 10 min |
|---|---|---|---|
| small | £4 | £6 | £12 |
| medium | £8 | £11 | £22 |
| large | £12 | £16 | £32 |

## Project structure

```
com.gs5.carpark
├── domain        CarPark (aggregate root), ParkingSession, ParkingSpaces, Tariff, value objects (Vehicle, RegistrationNumber, Bill, ...), use case interfaces
├── application   use case implementations
├── adapter       REST controller and error handling
└── ApplicationConfig   wires the beans together
```

The domain has no Spring dependencies.

## Design notes

- **Capacity** is two spaces, set in `CarPark`.
- **Responsibilities are split.** `CarPark` is the aggregate root and owns the lock and the invariants (one session per vehicle, one vehicle per space). `ParkingSpaces` manages the pool, `ParkingSession` closes and prices a stay (including the backwards-clock rule) and `Tariff` holds the pricing policy.
- **State lives in memory.** It is lost on restart, and the service only works as a single instance.
- **Thread safety.** All changes to `CarPark` go through one lock, and occupancy is read as a single snapshot, so concurrent requests cannot double-book a space or see an inconsistent count.
- **Expected outcomes are values, not exceptions.** A refused check-in is a `CheckInResult.Refused` and an unknown vehicle at check-out is an empty `Optional`; the controller turns them into 409 and 404.
- **Validation happens twice.** The API rejects bad input with 400 before it reaches the domain. The domain guards its own invariants (non-blank registration, `TimeofUsed` rejects check-out earlier than check-in); if one of those fails, it is a bug and the service returns 500.
- **Check-out needs the ticket.** `CarPark` issues a random `TicketId` per session and releases the vehicle only when it matches. A wrong ticket looks the same as an unknown vehicle (404), so nobody can probe which plates are parked.
- **Backwards clock.** `ParkingSession` clamps a check-out time earlier than the check-in to a zero-length stay (charge 0.00, space released) instead of failing with 500.
- **Injected `Clock`.** The check-in and check-out interactors take a `java.time.Clock` (system UTC in `ApplicationConfig`), so time is deterministic in tests.
- **A refused check-in says why.** `CarPark.checkIn` returns a `CheckInResult` (parked, or refused as full / already parked); the status stays 409 and the reason is in `detail`.
