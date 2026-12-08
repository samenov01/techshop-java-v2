package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Fulfilment stage. Pickup orders skip the courier stages. */
public enum Stage {
    CREATED, CONFIRMED, PACKING, COURIER_HANDED, IN_TRANSIT, DELIVERED, CANCELLED;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
