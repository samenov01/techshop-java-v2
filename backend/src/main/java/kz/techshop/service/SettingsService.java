package kz.techshop.service;

import kz.techshop.domain.Setting;
import kz.techshop.repository.SettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Key/value shop settings: bonus rules, loyalty switch and per-user markers. */
@Service
public class SettingsService {
    private final SettingRepository settings;

    public SettingsService(SettingRepository settings) {
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public String get(String key, String fallback) {
        return settings.findById(key).map(Setting::getSettingValue).orElse(fallback);
    }

    public long number(String key, long fallback) {
        try {
            return Long.parseLong(get(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Transactional
    public void set(String key, String value) {
        Setting setting = settings.findById(key).orElseGet(Setting::new);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        settings.save(setting);
    }
}
