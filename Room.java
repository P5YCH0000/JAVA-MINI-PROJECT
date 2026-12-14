import java.util.List;

public class Room {
    private final int roomNumber;
    private RoomCategory category;
    private boolean ac;
    private int maxOccupancy;
    private int pricePerNight;
    private RoomStatus status;

    public Room(int roomNumber, RoomCategory category, boolean ac, int maxOccupancy, int pricePerNight) {
        this.roomNumber = roomNumber;
        this.category = category;
        this.ac = ac;
        this.maxOccupancy = maxOccupancy;
        this.pricePerNight = pricePerNight;
        this.status = RoomStatus.AVAILABLE;
    }

    public int getRoomNumber() { return roomNumber; }

    public RoomCategory getCategory() { return category; }
    public void setCategory(RoomCategory category) { this.category = category; }

    public boolean isAc() { return ac; }
    public void setAc(boolean ac) { this.ac = ac; }

    public int getMaxOccupancy() { return maxOccupancy; }
    public void setMaxOccupancy(int maxOccupancy) { this.maxOccupancy = maxOccupancy; }

    public int getPricePerNight() { return pricePerNight; }
    public void setPricePerNight(int pricePerNight) { this.pricePerNight = pricePerNight; }

    public RoomStatus getStatus() { return status; }
    public void setStatus(RoomStatus status) { this.status = status; }

    public boolean isAvailable() { return status == RoomStatus.AVAILABLE; }

    public String getAcLabel() { return ac ? "AC" : "Non-AC"; }

    public static void printTable(List<Room> rooms, boolean showStatus) {
        if (rooms.isEmpty()) {
            System.out.println("  No rooms found.");
            return;
        }
        if (showStatus) {
            String fmt = "%-6s %-16s %-8s %-10s %-12s %-18s%n";
            System.out.printf(fmt, "Room", "Category", "Type", "Max Guests", "Price/Night", "Status");
            System.out.println(InputHelper.line('-', 74));
            for (Room r : rooms) {
                System.out.printf(fmt, r.roomNumber, r.category.getLabel(), r.getAcLabel(),
                        r.maxOccupancy, "Rs. " + r.pricePerNight, r.status.getLabel());
            }
        } else {
            String fmt = "%-6s %-16s %-8s %-10s %-12s%n";
            System.out.printf(fmt, "Room", "Category", "Type", "Max Guests", "Price/Night");
            System.out.println(InputHelper.line('-', 55));
            for (Room r : rooms) {
                System.out.printf(fmt, r.roomNumber, r.category.getLabel(), r.getAcLabel(),
                        r.maxOccupancy, "Rs. " + r.pricePerNight);
            }
        }
    }

    @Override
    public String toString() {
        return "Room " + roomNumber + " [" + category + ", " + getAcLabel() + ", " + status + "]";
    }
}