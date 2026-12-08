package kz.techshop.common;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Cities with delivery, with names in Russian, Kazakh and English. Orders store the Russian name. */
public final class Cities {
    public static final Map<String, List<String>> NAMES = new LinkedHashMap<>();
    /** Courier delivery is cheaper and faster in these cities. */
    public static final Set<String> LOCAL = Set.of("Алматы", "Астана");

    static {
        add("Актау", "Ақтау", "Aktau");
        add("Атырау", "Атырау", "Atyrau");
        add("Алматы", "Алматы", "Almaty");
        add("Астана", "Астана", "Astana");
        add("Шымкент", "Шымкент", "Shymkent");
        add("Актобе", "Ақтөбе", "Aktobe");
        add("Караганда", "Қарағанды", "Karaganda");
        add("Кызылорда", "Қызылорда", "Kyzylorda");
        add("Тараз", "Тараз", "Taraz");
        add("Уральск", "Орал", "Oral");
        add("Туркестан", "Түркістан", "Turkistan");
        add("Павлодар", "Павлодар", "Pavlodar");
        add("Костанай", "Қостанай", "Kostanay");
        add("Семей", "Семей", "Semey");
        add("Усть-Каменогорск", "Өскемен", "Oskemen");
    }

    private Cities() {
    }

    private static void add(String ru, String kk, String en) {
        NAMES.put(ru, List.of(ru, kk, en));
    }

    public static boolean known(String city) {
        return city != null && NAMES.containsKey(city);
    }
}
