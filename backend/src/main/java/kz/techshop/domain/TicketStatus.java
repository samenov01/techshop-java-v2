package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Lifecycle of a support conversation. */
public enum TicketStatus {
    NEW, IN_PROGRESS, AWAITING_CUSTOMER, RESOLVED, CLOSED;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
