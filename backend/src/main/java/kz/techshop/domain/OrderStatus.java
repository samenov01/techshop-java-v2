package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Overall order status shown in order lists. */
public enum OrderStatus {
    NEW, CONFIRMED, SHIPPED, COMPLETED, CANCELLED;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
