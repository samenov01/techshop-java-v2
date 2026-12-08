package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** Who or what an offer applies to. */
public enum OfferScope {
    ALL, PRODUCT, CATEGORY, BRAND, FIRST_BUYER, PERSONAL;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
