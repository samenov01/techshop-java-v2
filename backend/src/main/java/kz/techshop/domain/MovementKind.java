package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Reason of a stock movement in the warehouse journal. */
public enum MovementKind {
    OPENING, INITIAL, RECEIPT, WRITE_OFF, ADJUSTMENT, SALE, CANCEL, RETURN_SELLABLE, RETURN_DEFECTIVE, REPLACEMENT, DEFECTIVE_WRITE_OFF;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
