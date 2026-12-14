public enum RoomStatus {
    AVAILABLE("Available"),
    OCCUPIED("Occupied"),
    UNDER_CLEANING("Under Cleaning"),
    UNDER_MAINTENANCE("Under Maintenance");

    private final String label;

    RoomStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    public static RoomStatus fromChoice(int choice) {
        return values()[choice - 1];
    }

    public static void printMenu() {
        RoomStatus[] all = values();
        for (int i = 0; i < all.length; i++) {
            System.out.println("  " + (i + 1) + ". " + all[i].label);
        }
    }

    @Override
    public String toString() { return label; }
}