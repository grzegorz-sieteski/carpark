package com.gs5.carpark.domain;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Aggregate root: guarantees that a vehicle is parked at most once and that a space holds at
 * most one vehicle. Every state change goes through a single lock.
 */
public final class CarPark {

    private static final int CAPACITY = 2;

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<RegistrationNumber, ParkingSession> activeSessions = new HashMap<>();
    private final ParkingSpaces spaces;
    private final Tariff tariff;
    private final Supplier<TicketId> ticketIds;

    public CarPark() {
        this(new ParkingSpaces(CAPACITY), new Tariff(), TicketId::generate);
    }

    CarPark(ParkingSpaces spaces, Tariff tariff, Supplier<TicketId> ticketIds) {
        this.spaces = spaces;
        this.tariff = tariff;
        this.ticketIds = ticketIds;
    }

    public Occupancy occupancy() {
        lock.lock();
        try {
            return new Occupancy(spaces.freeCount(), activeSessions.size());
        } finally {
            lock.unlock();
        }
    }

    public CheckInResult checkIn(Vehicle vehicle, Instant startTime) {
        Objects.requireNonNull(vehicle, "Vehicle must not be null");
        Objects.requireNonNull(startTime, "Start time must not be null");
        lock.lock();
        try {
            if (activeSessions.containsKey(vehicle.registrationNumber())) {
                return new CheckInResult.Refused(CheckInRefusal.ALREADY_PARKED);
            }
            return spaces.allocate()
                    .<CheckInResult>map(space -> new CheckInResult.Parked(startSession(vehicle, space, startTime)))
                    .orElseGet(() -> new CheckInResult.Refused(CheckInRefusal.CAR_PARK_FULL));
        } finally {
            lock.unlock();
        }
    }

    public Optional<Bill> checkOut(RegistrationNumber registrationNumber, TicketId ticketId, Instant at) {
        Objects.requireNonNull(registrationNumber, "Registration number must not be null");
        Objects.requireNonNull(ticketId, "Ticket id must not be null");
        Objects.requireNonNull(at, "Check-out time must not be null");
        final ParkingSession session;
        lock.lock();
        try {
            session = activeSessions.get(registrationNumber);
            if (session == null || !session.ticketId().equals(ticketId)) {
                return Optional.empty();
            }
            activeSessions.remove(registrationNumber);
            spaces.release(session.space());
        } finally {
            lock.unlock();
        }
        return Optional.of(session.billAt(at, tariff));
    }

    private Ticket startSession(Vehicle vehicle, Space space, Instant startTime) {
        final var session = new ParkingSession(ticketIds.get(), vehicle, space, startTime);
        activeSessions.put(session.registrationNumber(), session);
        return session.ticket();
    }
}
