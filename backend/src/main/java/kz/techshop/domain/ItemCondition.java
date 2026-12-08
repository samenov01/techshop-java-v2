package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** State of a returned unit checked by the warehouse. */
public enum ItemCondition {
    SELLABLE, DEFECTIVE;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
