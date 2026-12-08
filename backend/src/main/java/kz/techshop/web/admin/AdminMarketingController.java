package kz.techshop.web.admin;

import kz.techshop.security.AuthUser;
import kz.techshop.service.FinanceService;
import kz.techshop.service.LoyaltyService;
import kz.techshop.service.PricingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Administrator: campaigns and coupons, bonus rules, loyalty levels, sales statistics. */
@RestController
@RequestMapping("/api/admin")
public class AdminMarketingController {
    private final PricingService pricing;
    private final LoyaltyService loyalty;
    private final FinanceService finance;

    public AdminMarketingController(PricingService pricing, LoyaltyService loyalty, FinanceService finance) {
        this.pricing = pricing;
        this.loyalty = loyalty;
        this.finance = finance;
    }

    public record ActiveRequest(boolean active) {
    }

    public record LoyaltyRequest(List<LoyaltyService.LevelDraft> levels, boolean enabled) {
    }

    @GetMapping("/offers")
    public List<PricingService.OfferView> offers() {
        return pricing.campaigns();
    }

    @PostMapping("/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> create(@AuthenticationPrincipal AuthUser user, @RequestBody PricingService.CampaignDraft d) {
        return Map.of("id", pricing.saveCampaign(user.id(), d, null));
    }

    @PutMapping("/offers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody PricingService.CampaignDraft d) {
        pricing.saveCampaign(user.id(), d, id);
    }

    @PutMapping("/offers/{id}/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setActive(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody ActiveRequest r) {
        pricing.setActive(user.id(), id, r.active());
    }

    @GetMapping("/bonus-rules")
    public PricingService.Rules rules() {
        return pricing.rules();
    }

    @PutMapping("/bonus-rules")
    public PricingService.Rules setRules(@AuthenticationPrincipal AuthUser user, @RequestBody PricingService.Rules r) {
        pricing.setRules(user.id(), r);
        return pricing.rules();
    }

    @GetMapping("/loyalty")
    public LoyaltyRequest loyalty() {
        return new LoyaltyRequest(loyalty.levels().stream().map(l -> new LoyaltyService.LevelDraft(l.getCode(), l.getNameRu(), l.getNameKk(),
                l.getNameEn(), l.getThreshold(), l.getRate())).toList(), loyalty.enabled());
    }

    @PutMapping("/loyalty")
    public LoyaltyRequest saveLoyalty(@AuthenticationPrincipal AuthUser user, @RequestBody LoyaltyRequest r) {
        loyalty.save(user.id(), r.levels(), r.enabled());
        return loyalty();
    }

    /** period: today, week, month30, thisMonth, all or custom (with from/to dates). */
    @GetMapping("/dashboard")
    public FinanceService.Dashboard dashboard(@RequestParam(defaultValue = "month30") String period,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return finance.dashboard(finance.period(period, from, to));
    }

    @GetMapping("/finance")
    public FinanceService.Money finance(@RequestParam(defaultValue = "month30") String period,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return finance.finance(finance.period(period, from, to));
    }
}
