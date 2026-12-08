package kz.techshop.security;

import kz.techshop.domain.Role;
import kz.techshop.domain.User;

/** The signed-in account attached to the current request. */
public record AuthUser(Long id, String name, String email, Role role) {
    public static AuthUser of(User user) {
        return new AuthUser(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }

    public boolean admin() {
        return role == Role.ADMIN;
    }
}
