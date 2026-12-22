package com.arcanegrimoires.book;

public enum Rarity {
    COMMON("Común", 50, 0xC7C5BA),
    RARE("Raro", 30, 0x59C7FF),
    EPIC("Épico", 14, 0xBF90FF),
    LEGENDARY("Legendario", 5, 0xFFD17B),
    MYTHIC("Anomalía mítica", 1, 0xFFF2BB);

    public final String label;
    public final int weight;
    public final int color;

    Rarity(String label, int weight, int color) {
        this.label = label;
        this.weight = weight;
        this.color = color;
    }
}
