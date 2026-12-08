package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Priority set by an administrator. */
public enum TicketPriority {
    LOW, NORMAL, HIGH, URGENT;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
