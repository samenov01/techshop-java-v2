package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Simulated payment state (no real payment system is connected). */
public enum Payment {
    UNPAID, PAID, REFUNDED;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
