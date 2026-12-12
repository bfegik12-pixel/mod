package com.elemental.magic;

public enum Element {
    FIRE("fire", "Огонь", 0xFF8A1E, "§6",
            new String[]{"Комета Феникса", "Кольцо Инферно", "Метеоритный дождь", "Дыхание Дракона", "Огненный рывок"}),
    ICE("ice", "Лёд", 0x7FDFFF, "§b",
            new String[]{"Ледяной осколок", "Ледяная нова", "Метель", "Шипы Ледника", "Ледяное скольжение"}),
    LIGHTNING("lightning", "Молния", 0xFFE84A, "§e",
            new String[]{"Цепная молния", "Удар грома", "Грозовая аура", "Громовой луч", "Молниеносный рывок"});

    public static final String[] KEYS = {"Z", "X", "C", "V", "F"};
    /** Стоимость открытия способности в уровнях опыта (по порядку). Первая бесплатна. */
    public static final int[] COSTS = {0, 3, 6, 10, 15};

    public final String id, title, code;
    public final int rgb;
    public final String[] names;

    Element(String id, String title, int rgb, String code, String[] names) {
        this.id = id; this.title = title; this.rgb = rgb; this.code = code; this.names = names;
    }
}
