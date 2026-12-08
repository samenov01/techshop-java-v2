package kz.techshop.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kz.techshop.security.AuthUser;
import kz.techshop.security.OwnerResolver;
import kz.techshop.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Registration, login and the current account. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accounts;

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    public record RegisterRequest(@NotBlank @Size(max = 60) String name, @NotBlank @Size(max = 30) String phone,
                                  @NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(min = 8, max = 72) String password) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record ProfileRequest(@NotBlank @Size(max = 60) String name, @Size(max = 30) String phone) {
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountService.Session register(@Valid @RequestBody RegisterRequest r,
                                           @RequestHeader(value = OwnerResolver.GUEST_HEADER, required = false) String guest) {
        return accounts.register(r.name(), r.phone(), r.email(), r.password(), guest);
    }

    @PostMapping("/login")
    public AccountService.Session login(@Valid @RequestBody LoginRequest r,
                                        @RequestHeader(value = OwnerResolver.GUEST_HEADER, required = false) String guest) {
        return accounts.login(r.email(), r.password(), guest);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) accounts.logout(header.substring(7).trim());
    }

    @GetMapping("/me")
    public AccountService.Profile me(@AuthenticationPrincipal AuthUser user) {
        return accounts.profile(user.id());
    }

    @PutMapping("/me")
    public AccountService.Profile update(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ProfileRequest r) {
        return accounts.update(user, r.name(), r.phone());
    }
}
