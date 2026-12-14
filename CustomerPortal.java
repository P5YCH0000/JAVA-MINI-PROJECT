import java.time.LocalDate;
import java.util.List;

public class CustomerPortal {
    private final Hotel hotel;

    public CustomerPortal(Hotel hotel) {
        this.hotel = hotel;
    }

    public void showMenu() {
        boolean running = true;
        while (running) {
            System.out.println("\n========== CUSTOMER PORTAL ==========");
            System.out.println("1. View available rooms");
            System.out.println("2. Search / filter rooms");
            System.out.println("3. Book a room");
            System.out.println("4. My bookings (by phone number)");
            System.out.println("5. Booking details (by Booking ID)");
            System.out.println("6. Cancel a booking");
            System.out.println("7. Back to main menu");
            int choice = InputHelper.readInt("Enter choice: ", 1, 7);
            switch (choice) {
                case 1: viewAvailable(); break;
                case 2: searchMenu(); break;
                case 3: bookRoom(); break;
                case 4: viewByPhone(); break;
                case 5: viewById(); break;
                case 6: cancelBooking(); break;
                case 7: running = false; break;
                default: break;
            }
        }
    }

    private void viewAvailable() {
        System.out.println("\nAvailable rooms:");
        Room.printTable(hotel.getAvailableRooms(), false);
    }

    // ================= Search / filter =================

    private void searchMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- SEARCH & FILTER ----------");
            System.out.println("1. By room category");
            System.out.println("2. By AC / Non-AC");
            System.out.println("3. By maximum price");
            System.out.println("4. By guest capacity");
            System.out.println("5. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 5);
            List<Room> result = null;
            switch (choice) {
                case 1: {
                    final RoomCategory cat = InputHelper.readCategory();
                    result = hotel.searchAvailable(r -> r.getCategory() == cat);
                    break;
                }
                case 2: {
                    final boolean ac = InputHelper.readAc();
                    result = hotel.searchAvailable(r -> r.isAc() == ac);
                    break;
                }
                case 3: {
                    final int max = InputHelper.readInt("Maximum price per night (Rs.): ", 1, 1000000);
                    result = hotel.searchAvailable(r -> r.getPricePerNight() <= max);
                    break;
                }
                case 4: {
                    final int guests = InputHelper.readInt("Number of guests: ", 1, 100);
                    result = hotel.searchAvailable(r -> r.getMaxOccupancy() >= guests);
                    break;
                }
                case 5: back = true; break;
                default: break;
            }
            if (result != null) {
                System.out.println("\nMatching available rooms:");
                Room.printTable(result, false);
            }
        }
    }

    // ================= Booking =================

    private void bookRoom() {
        List<Room> available = hotel.getAvailableRooms();
        System.out.println("\nAvailable rooms:");
        Room.printTable(available, false);
        if (available.isEmpty()) {
            System.out.println("Sorry, no rooms are available right now.");
            return;
        }
        int roomNumber = InputHelper.readInt("Enter room number to book (0 to cancel): ", 0, 99999);
        if (roomNumber == 0) return;
        Room room = hotel.findRoom(roomNumber);
        if (room == null) {
            System.out.println("  [Error] Invalid room number: " + roomNumber + ".");
            return;
        }
        if (!room.isAvailable()) {
            System.out.println("  [Error] Room " + roomNumber + " is not available for booking.");
            return;
        }

        String name = InputHelper.readName("Your name: ");
        String phone = InputHelper.readPhone("Phone number (10 digits): ");
        int guests = InputHelper.readInt("Number of guests (max " + room.getMaxOccupancy() + "): ",
                1, room.getMaxOccupancy());

        LocalDate checkIn;
        while (true) {
            checkIn = InputHelper.readDate("Check-in date (YYYY-MM-DD): ");
            if (!checkIn.isBefore(LocalDate.now())) break;
            System.out.println("  [Invalid] Check-in date cannot be in the past (today is " + LocalDate.now() + ").");
        }
        LocalDate checkOut;
        while (true) {
            checkOut = InputHelper.readDate("Check-out date (YYYY-MM-DD): ");
            if (checkOut.isAfter(checkIn)) break;
            System.out.println("  [Invalid] Check-out must be later than check-in (" + checkIn + ").");
        }

        try {
            hotel.validateBookingRequest(roomNumber, guests, checkIn, checkOut);
        } catch (HotelException e) {
            System.out.println("  [Booking rejected] " + e.getMessage());
            return;
        }

        int nights = Booking.nightsBetween(checkIn, checkOut);
        int total = nights * room.getPricePerNight();
        System.out.println();
        Booking.printDetails("(assigned on confirmation)", name, phone, room, guests,
                checkIn, checkOut, nights, total, null);
        if (!InputHelper.readYesNo("Confirm this reservation? (y/n): ")) {
            System.out.println("Reservation cancelled. No booking was created.");
            return;
        }
        try {
            Booking booking = hotel.createBooking(name, phone, roomNumber, guests, checkIn, checkOut);
            System.out.println("\nBooking confirmed! Your Booking ID is " + booking.getBookingId() + ".");
            booking.printBill();
        } catch (HotelException e) {
            System.out.println("  [Booking failed] " + e.getMessage());
        }
    }

    // ================= History / cancel =================

    private void viewByPhone() {
        String phone = InputHelper.readPhone("Phone number used for booking: ");
        List<Booking> list = hotel.getBookingsByPhone(phone);
        System.out.println("\nBookings for " + phone + ":");
        Booking.printTable(list);
    }

    private void viewById() {
        String id = InputHelper.readLine("Booking ID: ");
        try {
            hotel.requireBooking(id).printDetails();
        } catch (HotelException e) {
            System.out.println("  [Error] " + e.getMessage());
        }
    }

    private void cancelBooking() {
        String id = InputHelper.readLine("Booking ID to cancel: ");
        try {
            Booking b = hotel.requireBooking(id);
            String phone = InputHelper.readPhone("Phone number on the booking (for verification): ");
            if (!b.getCustomer().getPhone().equals(phone)) {
                System.out.println("  [Error] Phone number does not match this booking.");
                return;
            }
            if (b.getStatus() != BookingStatus.CONFIRMED) {
                System.out.println("  [Error] This booking is " + b.getStatus() + " and cannot be cancelled.");
                return;
            }
            b.printDetails();
            if (InputHelper.readYesNo("Cancel this booking? (y/n): ")) {
                hotel.cancelBooking(b.getBookingId());
                System.out.println("Booking " + b.getBookingId() + " has been cancelled.");
            } else {
                System.out.println("Cancellation aborted.");
            }
        } catch (HotelException e) {
            System.out.println("  [Error] " + e.getMessage());
        }
    }
}