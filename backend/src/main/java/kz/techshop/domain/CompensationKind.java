package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Kind of goodwill compensation granted by an administrator. */
public enum CompensationKind {
    BONUS, PERCENT_OFFER, FIXED_OFFER, FREE_DELIVERY, REPLACEMENT, REFUND;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
