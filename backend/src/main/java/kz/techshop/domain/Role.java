package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Account role: shoppers and shop administrators. */
public enum Role {
    CUSTOMER, ADMIN;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
