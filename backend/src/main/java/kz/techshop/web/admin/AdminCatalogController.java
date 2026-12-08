package kz.techshop.web.admin;

import kz.techshop.domain.MovementKind;
import kz.techshop.security.AuthUser;
import kz.techshop.service.CatalogService;
import kz.techshop.service.InventoryService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Administrator: products (CRUD without hard delete), specifications, warehouse journal and prices. */
@RestController
@RequestMapping("/api/admin")
public class AdminCatalogController {
    private final CatalogService catalog;
    private final InventoryService inventory;

    public AdminCatalogController(CatalogService catalog, InventoryService inventory) {
        this.catalog = catalog;
        this.inventory = inventory;
    }

    public record ProductRequest(InventoryService.ProductDraft product, String reason) {
    }

    public record ActiveRequest(boolean active, String reason) {
    }

    public record SpecsRequest(Map<String, String> specs, List<String> order) {
    }

    public record StockRequest(InventoryService.Operation operation, int quantity, String reason) {
    }

    @GetMapping("/products")
    public List<CatalogService.ProductView> products(@AuthenticationPrincipal AuthUser user) {
        return catalog.all(user, true);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> create(@AuthenticationPrincipal AuthUser user, @RequestBody ProductRequest r) {
        return Map.of("id", inventory.create(user, r.product(), r.reason()));
    }

    @PutMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody ProductRequest r) {
        inventory.update(user, id, r.product(), r.reason());
    }

    /** "Deleting" a product hides it: orders and the warehouse journal keep referring to it. */
    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        inventory.setActive(user, id, false, "");
    }

    @PutMapping("/products/{id}/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setActive(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody ActiveRequest r) {
        inventory.setActive(user, id, r.active(), r.reason());
    }

    @PutMapping("/products/{id}/specs")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void specs(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody SpecsRequest r) {
        inventory.saveSpecs(user, id, r.specs(), r.order());
    }

    @PostMapping("/products/{id}/stock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void stock(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody StockRequest r) {
        inventory.adjustStock(user, id, r.operation(), r.quantity(), r.reason());
    }

    @GetMapping("/products/{id}/prices")
    public List<InventoryService.PriceView> prices(@PathVariable Long id) {
        return inventory.priceHistory(id);
    }

    @GetMapping("/movements")
    public List<InventoryService.MovementView> movements(@RequestParam(required = false) Long productId,
                                                         @RequestParam(required = false) MovementKind kind) {
        return inventory.movements(productId, kind);
    }
}
