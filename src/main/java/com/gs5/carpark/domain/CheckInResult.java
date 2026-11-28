package com.gs5.carpark.domain;

/**
 * Outcome of {@link CarPark#checkIn}: either the vehicle is parked or it is refused for a reason.
 */
public sealed interface CheckInResult {

    record Parked(Ticket ticket) implements CheckInResult {}

    record Refused(CheckInRefusal reason) implements CheckInResult {}
}
