import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

public class Booking {
    private static int idCounter = 1000;

    private final String bookingId;
    private final Customer customer;
    private final Room room;
    private final int guests;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private final int pricePerNight; // price locked in at booking time
    private BookingStatus status;

    /** Only call this once a request has been fully validated and confirmed. */
    public Booking(Customer customer, Room room, int guests, LocalDate checkIn, LocalDate checkOut) {
        this.bookingId = "BK" + (++idCounter);
        this.customer = customer;
        this.room = room;
        this.guests = guests;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.pricePerNight = room.getPricePerNight();
        this.status = BookingStatus.CONFIRMED;
    }

    /** Used when loading an existing booking back from the database. */
    public Booking(String bookingId, Customer customer, Room room, int guests, LocalDate checkIn,
                   LocalDate checkOut, int pricePerNight, BookingStatus status) {
        this.bookingId = bookingId;
        this.customer = customer;
        this.room = room;
        this.guests = guests;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.pricePerNight = pricePerNight;
        this.status = status;
    }

    /** Continue numbering after the highest Booking ID already stored. */
    public static void setIdCounter(int value) { idCounter = value; }

    /** Give back an ID that was generated but never saved (e.g. database error). */
    public static void releaseId(String id) {
        if (("BK" + idCounter).equals(id)) idCounter--;
    }

    public String getBookingId() { return bookingId; }
    public Customer getCustomer() { return customer; }
    public Room getRoom() { return room; }
    public int getGuests() { return guests; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public int getPricePerNight() { return pricePerNight; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }

    public int getNights() { return nightsBetween(checkIn, checkOut); }

    public int getTotalAmount() { return pricePerNight * getNights(); }

    /** Confirmed or checked-in bookings block the room for their dates. */
    public boolean isActive() {
        return status == BookingStatus.CONFIRMED || status == BookingStatus.CHECKED_IN;
    }

    public boolean overlaps(LocalDate in, LocalDate out) {
        return in.isBefore(checkOut) && out.isAfter(checkIn);
    }

    public static int nightsBetween(LocalDate in, LocalDate out) {
        return (int) ChronoUnit.DAYS.between(in, out);
    }

    // ---------- display helpers ----------

    public static void printDetails(String id, String name, String phone, Room room, int guests,
                                    LocalDate in, LocalDate out, int nights, int total, String status) {
        System.out.println(InputHelper.line('=', 42));
        System.out.println("  BOOKING SUMMARY");
        System.out.println(InputHelper.line('=', 42));
        System.out.println("  Booking ID    : " + id);
        System.out.println("  Customer Name : " + name);
        System.out.println("  Phone Number  : " + phone);
        System.out.println("  Room Number   : " + room.getRoomNumber());
        System.out.println("  Room Category : " + room.getCategory().getLabel());
        System.out.println("  Room Type     : " + room.getAcLabel());
        System.out.println("  Guests        : " + guests);
        System.out.println("  Check-in      : " + in);
        System.out.println("  Check-out     : " + out);
        System.out.println("  Nights        : " + nights);
        System.out.println("  Total Amount  : Rs. " + total);
        if (status != null) {
            System.out.println("  Status        : " + status);
        }
        System.out.println(InputHelper.line('=', 42));
    }

    public void printDetails() {
        printDetails(bookingId, customer.getName(), customer.getPhone(), room, guests,
                checkIn, checkOut, getNights(), getTotalAmount(), status.getLabel());
    }

    public void printBill() {
        System.out.println(InputHelper.line('=', 42));
        System.out.println("                 BILL");
        System.out.println(InputHelper.line('=', 42));
        System.out.println("  Booking ID : " + bookingId);
        System.out.println("  Customer   : " + customer.getName());
        System.out.println("  Room       : " + room.getRoomNumber() + " (" + room.getCategory().getLabel()
                + ", " + room.getAcLabel() + ")");
        System.out.println("  Stay       : " + checkIn + " to " + checkOut);
        System.out.println(InputHelper.line('-', 42));
        System.out.println("  Rs. " + pricePerNight + " x " + getNights() + " night(s)");
        System.out.println("  TOTAL AMOUNT : Rs. " + getTotalAmount());
        System.out.println(InputHelper.line('=', 42));
    }

    public static void printTable(List<Booking> list) {
        if (list.isEmpty()) {
            System.out.println("  No bookings found.");
            return;
        }
        String fmt = "%-8s %-18s %-11s %-5s %-11s %-11s %-6s %-10s %-10s%n";
        System.out.printf(fmt, "ID", "Customer", "Phone", "Room", "Check-in", "Check-out",
                "Nights", "Total(Rs.)", "Status");
        System.out.println(InputHelper.line('-', 100));
        for (Booking b : list) {
            String name = b.customer.getName();
            if (name.length() > 18) name = name.substring(0, 17) + ".";
            System.out.printf(fmt, b.bookingId, name, b.customer.getPhone(),
                    String.valueOf(b.room.getRoomNumber()), b.checkIn.toString(), b.checkOut.toString(),
                    String.valueOf(b.getNights()), String.valueOf(b.getTotalAmount()), b.status.getLabel());
        }
    }
}
