package kz.techshop.service;

import kz.techshop.domain.AdminLog;
import kz.techshop.repository.AdminLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

/** Appends to the administrator journal. Never pass passwords, hashes or other secrets. */
@Service
public class AuditService {
    private final AdminLogRepository logs;
    private final JsonMapper json;
    private final Clock clock;

    public AuditService(AdminLogRepository logs, JsonMapper json, Clock clock) {
        this.logs = logs;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public void record(Long adminId, String action, String entity, Long entityId, Object oldValue, Object newValue, String reason) {
        AdminLog log = new AdminLog();
        log.setAdminId(adminId);
        log.setAction(action);
        log.setEntity(entity);
        log.setEntityId(entityId);
        log.setOldValue(clip(oldValue));
        log.setNewValue(clip(newValue));
        String why = reason == null ? "" : reason.trim();
        log.setReason(why.length() > 500 ? why.substring(0, 500) : why);
        log.setCreatedAt(clock.instant());
        logs.save(log);
    }

    private String clip(Object value) {
        if (value == null) return null;
        String text = value instanceof String s ? s : json.writeValueAsString(value);
        return text.length() > 2000 ? text.substring(0, 2000) + "…" : text;
    }
}
