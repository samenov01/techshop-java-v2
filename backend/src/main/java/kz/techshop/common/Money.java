package kz.techshop.common;

/**
 * Amounts are long tiyn (1/100 ₸). Integer arithmetic keeps every total exact; percentages are
 * computed so that intermediate products never overflow.
 */
public final class Money {

    private Money() {
    }

    /** rate % of amount, rounded half up on the remainder (same formula as the mobile app). */
    public static long percent(long amount, long rate) {
        return Math.floorDiv(amount, 100) * rate + Math.round((Math.floorMod(amount, 100) * rate) / 100.0);
    }

    /** Running-total share: round(total × part / whole), 0 when whole is 0. */
    public static long cumulative(long total, long part, long whole) {
        return whole == 0 ? 0 : Math.round((double) total * part / whole);
    }
}
