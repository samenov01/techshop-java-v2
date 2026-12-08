package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** What an offer gives: a percentage, a fixed amount, free delivery or gift bonuses. */
public enum OfferEffect {
    PERCENT, FIXED, FREE_DELIVERY, GIFT;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
