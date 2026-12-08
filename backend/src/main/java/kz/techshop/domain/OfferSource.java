package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Where an offer came from. */
public enum OfferSource {
    CAMPAIGN, PERSONAL, COMPENSATION;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
