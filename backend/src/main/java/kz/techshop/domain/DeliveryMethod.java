package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Courier delivery or pickup in a store. */
public enum DeliveryMethod {
    COURIER, PICKUP;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
