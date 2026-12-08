package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Cities;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.security.TokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static kz.techshop.common.BusinessException.need;

/** Registration, login, profile and delivery addresses. Registration always creates a customer. */
@Service
public class AccountService {
    public static final String ADMIN_EMAIL = "admin@techshop.local";
    private static final Pattern PHONE = Pattern.compile("^\\+?[\\d ()-]+$");
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository users;
    private final AddressRepository addresses;
    private final CartItemRepository cart;
    private final FavoriteRepository favorites;
    private final ProductComparisonRepository comparisons;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Clock clock;

    public AccountService(UserRepository users, AddressRepository addresses, CartItemRepository cart, FavoriteRepository favorites,
                          ProductComparisonRepository comparisons, PasswordEncoder encoder, TokenService tokens, Clock clock) {
        this.users = users;
        this.addresses = addresses;
        this.cart = cart;
        this.favorites = favorites;
        this.comparisons = comparisons;
        this.encoder = encoder;
        this.tokens = tokens;
        this.clock = clock;
    }

    public record Profile(Long id, String name, String email, String phone, Role role) {
        static Profile of(User u) {
            return new Profile(u.getId(), u.getName(), u.getEmail(), u.getPhone(), u.getRole());
        }
    }

    public record Session(String token, Profile user) {
    }

    @Transactional
    public Session register(String name, String phone, String email, String password, String guestId) {
        String address = clean(email);
        need(validName(name) && validPhone(phone) && EMAIL.matcher(address).matches() && address.length() <= 254, "invalidAccount");
        validPassword(password);
        need(!ADMIN_EMAIL.equals(address) && !users.existsByEmail(address), "emailTaken");
        User user = new User();
        user.setName(name.trim());
        user.setPhone(phone.trim());
        user.setEmail(address);
        user.setPasswordHash(encoder.encode(password));
        user.setRole(Role.CUSTOMER);
        user.setCreatedAt(clock.instant());
        users.save(user);
        return start(user, guestId);
    }

    @Transactional
    public Session login(String email, String password, String guestId) {
        User user = users.findByEmail(clean(email)).orElse(null);
        need(user != null && password != null && encoder.matches(password, user.getPasswordHash()), "invalidLogin");
        return start(user, guestId);
    }

    @Transactional
    public void logout(String token) {
        tokens.revoke(token);
    }

    /** Creates an account directly (administrator account and demo data). */
    @Transactional
    public User create(String name, String email, String phone, String password, Role role) {
        validPassword(password);
        User user = new User();
        user.setName(name);
        user.setEmail(clean(email));
        user.setPhone(phone);
        user.setPasswordHash(encoder.encode(password));
        user.setRole(role);
        user.setCreatedAt(clock.instant());
        return users.save(user);
    }

    /** Opens a session and moves what the guest collected on this device into the account. */
    private Session start(User user, String guestId) {
        if (guestId != null && !guestId.isBlank()) mergeGuest(Owner.guestKey(guestId), Owner.userKey(user.getId()));
        return new Session(tokens.issue(user), Profile.of(user));
    }

    private void mergeGuest(String guest, String account) {
        for (Favorite f : favorites.findByOwnerKeyOrderByIdDesc(guest)) {
            if (favorites.findByOwnerKeyAndProductId(account, f.getProductId()).isEmpty()) {
                Favorite copy = new Favorite();
                copy.setOwnerKey(account);
                copy.setProductId(f.getProductId());
                favorites.save(copy);
            }
            favorites.delete(f);
        }
        // A guest comparison list moves to the account unless the account already has its own.
        List<ProductComparison> guestCompare = comparisons.findByOwnerKeyOrderByAddedAtAscIdAsc(guest);
        if (comparisons.findByOwnerKeyOrderByAddedAtAscIdAsc(account).isEmpty()) {
            guestCompare.forEach(c -> c.setOwnerKey(account));
        } else {
            comparisons.deleteAll(guestCompare);
        }
        for (CartItem item : cart.findByOwnerKeyOrderById(guest)) {
            Product p = item.getProduct();
            CartItem target = cart.findByOwnerKeyAndProductId(account, p.getId()).orElse(null);
            if (p.isActive() && p.getStock() > 0) {
                if (target == null) {
                    item.setOwnerKey(account);
                    item.setQuantity(Math.min(p.getStock(), item.getQuantity()));
                    continue;
                }
                target.setQuantity(Math.min(p.getStock(), target.getQuantity() + item.getQuantity()));
            }
            cart.delete(item);
        }
    }

    @Transactional(readOnly = true)
    public Profile profile(Long userId) {
        return Profile.of(user(userId));
    }

    @Transactional
    public Profile update(AuthUser actor, String name, String phone) {
        String number = phone == null ? "" : phone.trim();
        need(validName(name) && ((actor.admin() && number.isEmpty()) || validPhone(number)), "invalidAccount");
        User user = user(actor.id());
        user.setName(name.trim());
        user.setPhone(number);
        return Profile.of(user);
    }

    public User user(Long id) {
        return users.findById(id).orElseThrow(() -> new BusinessException("loginRequired"));
    }

    // ----- addresses -----

    public record AddressFields(String city, String street, String house, String apartment, String entrance, String floor, String note) {
    }

    @Transactional(readOnly = true)
    public List<Address> addresses(Long userId) {
        return addresses.findByUserIdOrderByMainDescIdAsc(userId);
    }

    @Transactional
    public Address saveAddress(Long userId, AddressFields f, Long id) {
        need(f != null && Cities.known(f.city()) && notBlank(f.street()) && notBlank(f.house())
                && List.of(n(f.street()), n(f.house()), n(f.apartment()), n(f.entrance()), n(f.floor()), n(f.note()))
                .stream().allMatch(v -> v.length() <= 300), "invalidAddress");
        Address a;
        if (id != null) {
            a = addresses.findByIdAndUserId(id, userId).orElseThrow(() -> new BusinessException("invalidAddress"));
        } else {
            a = new Address();
            a.setUserId(userId);
            a.setMain(addresses(userId).isEmpty());
        }
        a.setCity(f.city());
        a.setStreet(n(f.street()).trim());
        a.setHouse(n(f.house()).trim());
        a.setApartment(n(f.apartment()).trim());
        a.setEntrance(n(f.entrance()).trim());
        a.setFloor(n(f.floor()).trim());
        a.setNote(n(f.note()).trim());
        return addresses.save(a);
    }

    @Transactional
    public void deleteAddress(Long userId, Long id) {
        Address a = addresses.findByIdAndUserId(id, userId).orElseThrow(() -> new BusinessException("invalidAddress"));
        addresses.delete(a);
        addresses.flush();
        List<Address> rest = addresses(userId);
        if (!rest.isEmpty() && rest.stream().noneMatch(Address::isMain)) rest.getFirst().setMain(true);
    }

    @Transactional
    public void setMainAddress(Long userId, Long id) {
        addresses.findByIdAndUserId(id, userId).orElseThrow(() -> new BusinessException("invalidAddress"));
        for (Address a : addresses(userId)) a.setMain(a.getId().equals(id));
    }

    // ----- validation helpers -----

    private static String clean(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean validName(String name) {
        return name != null && !name.trim().isEmpty() && name.trim().length() <= 60;
    }

    static boolean validPhone(String phone) {
        if (phone == null || !PHONE.matcher(phone).matches()) return false;
        int digits = phone.replaceAll("\\D", "").length();
        return digits >= 10 && digits <= 15;
    }

    /** BCrypt only reads the first 72 bytes, so longer passwords are refused instead of silently truncated. */
    private static void validPassword(String password) {
        need(password != null && password.length() >= 8 && password.getBytes(StandardCharsets.UTF_8).length <= 72, "passwordRule");
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
