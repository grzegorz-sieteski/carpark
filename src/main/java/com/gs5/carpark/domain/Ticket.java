package com.gs5.carpark.domain;

import java.time.Instant;

public record Ticket(TicketId id, Space position, RegistrationNumber registrationNumber, Instant enterTime) {
}
