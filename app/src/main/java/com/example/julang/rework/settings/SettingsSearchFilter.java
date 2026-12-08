package com.example.julang.rework.settings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Filters grouped Settings catalog items by Indonesian title, subtitle, category, or keywords.
 */
public final class SettingsSearchFilter {

    public static final class Row {
        public final boolean isHeader;
        public final SettingsCatalog.Category category;
        public final SettingsCatalog.Item item;

        private Row(SettingsCatalog.Category category, SettingsCatalog.Item item) {
            this.isHeader = item == null;
            this.category = category;
            this.item = item;
        }

        public static Row header(SettingsCatalog.Category category) {
            return new Row(category, null);
        }

        public static Row item(SettingsCatalog.Item item) {
            return new Row(item.category, item);
        }
    }

    private SettingsSearchFilter() {
    }

    public static List<Row> filterToRows(List<SettingsCatalog.Item> items, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<SettingsCatalog.Category, List<SettingsCatalog.Item>> grouped = new LinkedHashMap<>();
        for (SettingsCatalog.Item item : items) {
            if (!matches(item, q)) {
                continue;
            }
            grouped.computeIfAbsent(item.category, k -> new ArrayList<>()).add(item);
        }
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<SettingsCatalog.Category, List<SettingsCatalog.Item>> entry : grouped.entrySet()) {
            rows.add(Row.header(entry.getKey()));
            for (SettingsCatalog.Item item : entry.getValue()) {
                rows.add(Row.item(item));
            }
        }
        return rows;
    }

    private static boolean matches(SettingsCatalog.Item item, String q) {
        if (q.isEmpty()) {
            return true;
        }
        String hay = (item.title + " " + item.subtitle + " " + item.category.titleIndonesian
                + " " + item.keywords).toLowerCase(Locale.ROOT);
        return hay.contains(q);
    }
}
