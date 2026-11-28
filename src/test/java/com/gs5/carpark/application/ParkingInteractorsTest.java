package com.gs5.carpark.application;

import com.gs5.carpark.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ParkingInteractorsTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final RegistrationNumber REGISTRATION = new RegistrationNumber("LON 11111");

    private final CarPark carPark = new CarPark();

    private static Clock at(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }

    @Test
    void shouldStampCheckInTimeFromClock() {
        final var checkIn = new ParkingCheckInInteractor(carPark, at(NOW));

        final var response = checkIn.execute(Vehicle.small(REGISTRATION));

        assertThat(response).isInstanceOfSatisfying(ParkingCheckInUseCase.Outcome.Parked.class, parked -> {
            assertThat(parked.response().vehicleReg()).isEqualTo(REGISTRATION);
            assertThat(parked.response().timeIn()).isEqualTo(NOW);
            assertThat(parked.response().ticketId()).isNotNull();
        });
    }

    @Test
    void shouldExplainWhyCheckInWasRefused() {
        final var checkIn = new ParkingCheckInInteractor(carPark, at(NOW));
        checkIn.execute(Vehicle.small(REGISTRATION));

        assertThat(checkIn.execute(Vehicle.small(REGISTRATION)))
                .isEqualTo(new ParkingCheckInUseCase.Outcome.Refused(CheckInRefusal.ALREADY_PARKED));
        checkIn.execute(Vehicle.small(new RegistrationNumber("LON 22222")));
        assertThat(checkIn.execute(Vehicle.small(new RegistrationNumber("LON 33333"))))
                .isEqualTo(new ParkingCheckInUseCase.Outcome.Refused(CheckInRefusal.CAR_PARK_FULL));
    }

    private TicketId checkInAndGetTicket(Instant at) {
        final var outcome = new ParkingCheckInInteractor(carPark, at(at)).execute(Vehicle.small(REGISTRATION));
        return ((ParkingCheckInUseCase.Outcome.Parked) outcome).response().ticketId();
    }

    @Test
    void shouldBillCheckOutUsingClock() {
        final var ticket = checkInAndGetTicket(NOW);
        final var checkOut = new CheckOutInteractor(carPark, at(NOW.plus(Duration.ofMinutes(10))));

        final var response = checkOut.execute(REGISTRATION, ticket);

        assertThat(response).map(r -> r.bill().vehicleCharge()).contains(new BigDecimal("12.00"));
    }

    @Test
    void shouldBillZeroAndReleaseSpaceWhenClockStepsBack() {
        final var ticket = checkInAndGetTicket(NOW);
        final var checkOut = new CheckOutInteractor(carPark, at(NOW.minusSeconds(30)));

        final var response = checkOut.execute(REGISTRATION, ticket);

        assertThat(response).map(r -> r.bill().vehicleCharge()).contains(new BigDecimal("0.00"));
        assertThat(carPark.occupancy()).isEqualTo(new Occupancy(2, 0));
    }

    @Test
    void shouldReturnEmptyForUnknownVehicle() {
        assertThat(new CheckOutInteractor(carPark, at(NOW)).execute(REGISTRATION, new TicketId("T"))).isEmpty();
    }

    @Test
    void shouldReportOccupancyAfterCheckIn() {
        new ParkingCheckInInteractor(carPark, at(NOW)).execute(Vehicle.small(REGISTRATION));

        assertThat(new GetOccupancyInteractor(carPark).get()).isEqualTo(new Occupancy(1, 1));
    }
}
