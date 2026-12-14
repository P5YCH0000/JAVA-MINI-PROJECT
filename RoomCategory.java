public enum RoomCategory {
    STANDARD_SINGLE("Standard Single", 1500, 1000),
    STANDARD_DOUBLE("Standard Double", 2300, 1800),
    DELUXE("Deluxe", 3000, -1),
    SUITE("Suite", 5000, -1);

    private final String label;
    private final int acPrice;
    private final int nonAcPrice; // -1 means Non-AC is not offered

    RoomCategory(String label, int acPrice, int nonAcPrice) {
        this.label = label;
        this.acPrice = acPrice;
        this.nonAcPrice = nonAcPrice;
    }

    public String getLabel() { return label; }

    public boolean supportsAc(boolean ac) {
        return ac || nonAcPrice > 0;
    }

    public int getSuggestedPrice(boolean ac) {
        return ac ? acPrice : nonAcPrice;
    }

    public static RoomCategory fromChoice(int choice) {
        return values()[choice - 1];
    }

    public static void printMenu() {
        RoomCategory[] all = values();
        for (int i = 0; i < all.length; i++) {
            System.out.println("  " + (i + 1) + ". " + all[i].label);
        }
    }

    @Override
    public String toString() { return label; }
}