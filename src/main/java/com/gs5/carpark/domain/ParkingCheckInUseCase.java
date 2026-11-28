package com.gs5.carpark.domain;

import java.time.Instant;

public interface ParkingCheckInUseCase {
    Outcome execute(Vehicle domain);

    record ParkingCheckResponse(RegistrationNumber vehicleReg, Instant timeIn) {}

    sealed interface Outcome {
        record Parked(ParkingCheckResponse response) implements Outcome {}

        record Refused(CheckInRefusal reason) implements Outcome {}
    }
}
