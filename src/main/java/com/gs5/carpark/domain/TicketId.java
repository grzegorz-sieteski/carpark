package com.gs5.carpark.domain;

import java.util.UUID;

/**
 * Secret handed to the driver at check-in. Presenting it is what proves the right to check out.
 */
public record TicketId(String value) {

    public TicketId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Ticket id must not be blank");
        }
    }

    public static TicketId generate() {
        return new TicketId(UUID.randomUUID().toString());
    }
}
