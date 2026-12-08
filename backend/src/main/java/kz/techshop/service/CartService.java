package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

import static kz.techshop.common.BusinessException.need;

/** Cart, favorites, comparison list and back-in-stock subscriptions of an account or a guest. */
@Service
public class CartService {
    public static final int COMPARE_LIMIT = 3;

    private final CartItemRepository cart;
    private final ProductRepository products;
    private final FavoriteRepository favorites;
    private final ProductComparisonRepository comparisons;
    private final StockSubscriptionRepository subscriptions;
    private final PricingService pricing;
    private final Clock clock;

    public CartService(CartItemRepository cart, ProductRepository products, FavoriteRepository favorites,
                       ProductComparisonRepository comparisons, StockSubscriptionRepository subscriptions,
                       PricingService pricing, Clock clock) {
        this.cart = cart;
        this.products = products;
        this.favorites = favorites;
        this.comparisons = comparisons;
        this.subscriptions = subscriptions;
        this.pricing = pricing;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- cart

    public List<PricingService.CartLine> lines(String ownerKey) {
        return cart.findByOwnerKeyOrderById(ownerKey).stream()
                .filter(i -> i.getProduct().isActive())
                .map(i -> new PricingService.CartLine(i.getProduct(), i.getQuantity())).toList();
    }

    public record CartView(List<PricingService.QuoteLine> lines, List<Item> items, long goods, long autoDiscount, int count) {
    }

    /** stock is shown so the client can disable "+" at the limit; the server re-checks anyway. */
    public record Item(Long productId, String name, String image, int quantity, int stock, long unitPrice, long listPrice) {
    }

    @Transactional(readOnly = true)
    public CartView view(Owner owner) {
        List<PricingService.CartLine> lines = lines(owner.key());
        PricingService.Context ctx = pricing.context(owner.user());
        List<Item> items = lines.stream().map(l -> {
            Product p = l.product();
            return new Item(p.getId(), p.getName(), p.getImage() == null ? null : "/img/products/" + p.getImage(),
                    l.quantity(), p.getStock(), pricing.itemPrice(p, ctx).unit(), p.getPrice());
        }).toList();
        long goods = items.stream().mapToLong(i -> i.unitPrice() * i.quantity()).sum();
        long auto = items.stream().mapToLong(i -> (i.listPrice() - i.unitPrice()) * i.quantity()).sum();
        return new CartView(List.of(), items, goods, auto, items.stream().mapToInt(Item::quantity).sum());
    }

    /**
     * Sets the quantity of a product (0 removes it). More than the stock cannot be added; a line
     * that is already above the stock may still be reduced.
     */
    @Transactional
    public void setQuantity(Owner owner, Long productId, int quantity) {
        Product p = products.findById(productId).filter(Product::isActive).orElseThrow(() -> new BusinessException("unavailable"));
        CartItem item = cart.findByOwnerKeyAndProductId(owner.key(), productId).orElse(null);
        int current = item == null ? 0 : item.getQuantity();
        need(quantity >= 0 && quantity <= 99_999 && !(quantity > current && quantity > p.getStock()), "stock");
        if (quantity == 0) {
            if (item != null) cart.delete(item);
            return;
        }
        if (item == null) {
            item = new CartItem();
            item.setOwnerKey(owner.key());
            item.setProduct(p);
        }
        item.setQuantity(quantity);
        cart.save(item);
    }

    @Transactional
    public void add(Owner owner, Long productId, int amount) {
        int current = cart.findByOwnerKeyAndProductId(owner.key(), productId).map(CartItem::getQuantity).orElse(0);
        setQuantity(owner, productId, current + Math.max(1, amount));
    }

    @Transactional
    public void clear(String ownerKey) {
        cart.deleteByOwnerKey(ownerKey);
    }

    // ---------------------------------------------------------------- favorites

    @Transactional(readOnly = true)
    public List<Long> favorites(Owner owner) {
        return favorites.findByOwnerKeyOrderByIdDesc(owner.key()).stream().map(Favorite::getProductId).toList();
    }

    /** Adds or removes a favorite; returns whether the product is a favorite now. */
    @Transactional
    public boolean toggleFavorite(Owner owner, Long productId) {
        var existing = favorites.findByOwnerKeyAndProductId(owner.key(), productId);
        if (existing.isPresent()) {
            favorites.delete(existing.get());
            return false;
        }
        need(products.findById(productId).filter(Product::isActive).isPresent(), "unavailable");
        Favorite f = new Favorite();
        f.setOwnerKey(owner.key());
        f.setProductId(productId);
        favorites.save(f);
        return true;
    }

    // ---------------------------------------------------------------- comparison

    private static String group(String category) {
        return "macbooks".equals(category) ? "laptops" : category;
    }

    @Transactional(readOnly = true)
    public List<Long> comparison(Owner owner) {
        return comparisons.findByOwnerKeyOrderByAddedAtAscIdAsc(owner.key()).stream().map(ProductComparison::getProductId).toList();
    }

    /**
     * Adds or removes a product. Only one comparison group can be compared at a time (laptops and
     * MacBooks count as one); replace=true starts a new list with this product.
     */
    @Transactional
    public List<Long> toggleCompare(Owner owner, Long productId, boolean replace) {
        Product product = products.findById(productId).filter(Product::isActive).orElseThrow(() -> new BusinessException("unavailable"));
        var existing = comparisons.findByOwnerKeyAndProductId(owner.key(), productId);
        if (existing.isPresent()) {
            comparisons.delete(existing.get());
            return comparison(owner);
        }
        if (replace) {
            comparisons.deleteByOwnerKey(owner.key());
            comparisons.flush();
        }
        List<Long> listed = comparison(owner);
        need(products.findAllById(listed).stream().allMatch(p -> group(p.categoryCode()).equals(group(product.categoryCode()))), "compareCategory");
        need(listed.size() < COMPARE_LIMIT, "compareLimit");
        ProductComparison c = new ProductComparison();
        c.setOwnerKey(owner.key());
        c.setProductId(productId);
        c.setAddedAt(clock.instant());
        comparisons.save(c);
        return comparison(owner);
    }

    @Transactional
    public void clearComparison(Owner owner) {
        comparisons.deleteByOwnerKey(owner.key());
    }

    // ---------------------------------------------------------------- stock alerts

    /** Notify me when a sold-out product is back in stock (toggles). */
    @Transactional
    public boolean toggleStockAlert(AuthUser user, Long productId) {
        var existing = subscriptions.findByUserIdAndProductId(user.id(), productId);
        if (existing.isPresent()) {
            subscriptions.delete(existing.get());
            return false;
        }
        Product p = products.findById(productId).filter(Product::isActive).orElseThrow(() -> new BusinessException("unavailable"));
        need(p.getStock() == 0, "inStockAlready");
        StockSubscription s = new StockSubscription();
        s.setUserId(user.id());
        s.setProductId(productId);
        s.setCreatedAt(clock.instant());
        subscriptions.save(s);
        return true;
    }
}
