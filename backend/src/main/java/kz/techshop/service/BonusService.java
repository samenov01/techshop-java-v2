package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.BonusEntry;
import kz.techshop.repository.BonusEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

import static kz.techshop.common.BusinessException.need;

/**
 * Bonus ledger. The balance is the sum of all entries. Every entry has a unique source key, so the
 * same reward can never be credited twice. Only return reversals may push a balance below zero.
 */
@Service
public class BonusService {
    private final BonusEntryRepository entries;
    private final Clock clock;

    public BonusService(BonusEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    public long balance(Long userId) {
        return userId == null ? 0 : entries.balance(userId);
    }

    @Transactional
    public boolean credit(Long userId, long amount, String reason, String key, Long orderId, long ref, boolean allowDebt) {
        if (amount == 0) return false;
        if (entries.existsBySourceKey(key)) throw new BusinessException("duplicateOperation");
        need(allowDebt || balance(userId) + amount >= 0, "bonusLimit");
        BonusEntry entry = new BonusEntry();
        entry.setUserId(userId);
        entry.setAmount(amount);
        entry.setReason(reason);
        entry.setSourceKey(key);
        entry.setOrderId(orderId);
        entry.setRef(ref);
        entry.setCreatedAt(clock.instant());
        entries.save(entry);
        return true;
    }

    public record EntryView(Long id, long amount, String reason, Long orderId, long ref, String createdAt) {
    }

    @Transactional(readOnly = true)
    public List<EntryView> history(Long userId) {
        return entries.findByUserIdOrderByIdDesc(userId).stream()
                .map(e -> new EntryView(e.getId(), e.getAmount(), e.getReason(), e.getOrderId(), e.getRef(), e.getCreatedAt().toString()))
                .toList();
    }
}
