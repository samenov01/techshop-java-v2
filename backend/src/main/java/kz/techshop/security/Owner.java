package kz.techshop.security;

/**
 * Who owns a cart, favorites or comparison list: an account ("u:12") or a guest device ("g:<uuid>").
 * The user may be null for guests.
 */
public record Owner(String key, AuthUser user) {
    public static Owner ofUser(AuthUser user) {
        return new Owner(userKey(user.id()), user);
    }

    public static Owner ofGuest(String guestId) {
        return new Owner(guestKey(guestId), null);
    }

    public static String userKey(Long id) {
        return "u:" + id;
    }

    public static String guestKey(String guestId) {
        return "g:" + guestId;
    }

    public boolean guest() {
        return user == null;
    }
}
