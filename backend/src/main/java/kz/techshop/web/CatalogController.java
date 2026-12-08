package kz.techshop.web;

import kz.techshop.common.Cities;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.security.OwnerResolver;
import kz.techshop.service.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** Public storefront: categories, products with search/filter/sort, product page and offers. */
@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogService catalog;
    private final PricingService pricing;
    private final LoyaltyService loyalty;

    public CatalogController(CatalogService catalog, PricingService pricing, LoyaltyService loyalty) {
        this.catalog = catalog;
        this.pricing = pricing;
        this.loyalty = loyalty;
    }

    static String ownerKey(AuthUser user, String guest) {
        if (user != null) return Owner.userKey(user.id());
        return guest == null || guest.isBlank() ? null : Owner.guestKey(guest);
    }

    public record Meta(List<CatalogService.CategoryView> categories, Map<String, List<String>> cities, List<String> brands,
                       PricingService.Rules rules, List<kz.techshop.domain.LoyaltyLevel> levels, boolean loyaltyEnabled) {
    }

    /** Reference data for the client: categories, cities, brands, bonus rules and loyalty levels. */
    @GetMapping("/meta")
    public Meta meta(@AuthenticationPrincipal AuthUser user) {
        List<String> brands = catalog.all(user, false).stream().map(CatalogService.ProductView::brand).distinct().sorted().toList();
        return new Meta(catalog.categories(), Cities.NAMES, brands, pricing.rules(), loyalty.levels(), loyalty.enabled());
    }

    @GetMapping("/catalog/categories")
    public List<CatalogService.CategoryView> categories() {
        return catalog.categories();
    }

    /**
     * Product search. Example: /api/catalog/products?q=logitech&category=mice&minPrice=1000000&sort=priceAsc&inStock=true
     * Specification filters use the "spec." prefix, e.g. spec.connection=Wireless.
     */
    @GetMapping("/catalog/products")
    public List<CatalogService.ProductView> products(@AuthenticationPrincipal AuthUser user,
                                                     @RequestHeader(value = OwnerResolver.GUEST_HEADER, required = false) String guest,
                                                     @RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String category,
                                                     @RequestParam(required = false) String brand,
                                                     @RequestParam(required = false) String subcategory,
                                                     @RequestParam(required = false) Long minPrice,
                                                     @RequestParam(required = false) Long maxPrice,
                                                     @RequestParam(defaultValue = "false") boolean inStock,
                                                     @RequestParam(defaultValue = "false") boolean sale,
                                                     @RequestParam(required = false) Long offerId,
                                                     @RequestParam(required = false) CatalogService.Sort sort,
                                                     @RequestParam(required = false) CatalogService.Collection collection,
                                                     @RequestParam Map<String, String> all) {
        Map<String, String> specs = new HashMap<>();
        all.forEach((k, v) -> {
            if (k.startsWith("spec.")) specs.put(k.substring(5), v);
        });
        return catalog.list(user, ownerKey(user, guest), new CatalogService.Filter(q, category, brand, subcategory, minPrice, maxPrice,
                inStock, sale, offerId, sort, collection, specs));
    }

    @GetMapping("/catalog/products/{id}")
    public CatalogService.ProductDetail product(@PathVariable Long id, @AuthenticationPrincipal AuthUser user,
                                                @RequestHeader(value = OwnerResolver.GUEST_HEADER, required = false) String guest) {
        return catalog.detail(id, user, ownerKey(user, guest));
    }

    @GetMapping("/catalog/products/{id}/recommendations")
    public CatalogService.Recommendations recommendations(@PathVariable Long id, @AuthenticationPrincipal AuthUser user,
                                                          @RequestHeader(value = OwnerResolver.GUEST_HEADER, required = false) String guest) {
        return catalog.recommendations(id, user, ownerKey(user, guest));
    }

    @GetMapping("/catalog/offers")
    public List<PricingService.OfferView> offers(@AuthenticationPrincipal AuthUser user) {
        return pricing.visibleOffers(user);
    }
}
