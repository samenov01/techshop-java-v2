package kz.techshop.domain;

import com.fasterxml.jackson.annotation.JsonValue;
import kz.techshop.common.Codes;

/** How the shopper pays: cash on delivery, demo card, demo installment or bonuses only. */
public enum Tender {
    CASH, CARD_DEMO, INSTALLMENT, BONUS_PAYMENT;

    @JsonValue
    public String code() {
        return Codes.camel(name());
    }
}
