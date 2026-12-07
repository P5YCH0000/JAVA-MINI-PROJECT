/*
 * Hotel Management System (console, Java 17+ and MySQL 8).
 *
 * Run (single file, needs the MySQL JDBC driver jar):
 *   javac -cp mysql-connector-j.jar HotelManagementSystem.java
 *   java  -cp .:mysql-connector-j.jar HotelManagementSystem       (use ; instead of : on Windows)
 *
 * Database login defaults to root with an empty password on localhost:3306.
 * Override with the DB_URL, DB_USER and DB_PASSWORD environment variables.
 * The hotel_db database, its tables and the sample rooms are created on first run.
 */
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.function.Predicate;

public class HotelManagementSystem {
    public static void main(String[] args) {
        Hotel hotel;
        try {
            hotel = new Hotel("Grand Palace Hotel");
        } catch (HotelException e) {
            System.out.println("Could not start the system: " + e.getMessage());
            System.out.println("Check that MySQL is running, the login (DB_USER / DB_PASSWORD)");
            System.out.println("is correct, and the MySQL JDBC driver (.jar) is on the classpath.");
            return;
        }
        Admin admin = new Admin(hotel);
        CustomerPortal portal = new CustomerPortal(hotel);

        try {
            boolean running = true;
            while (running) {
                System.out.println("\n========== HOTEL MANAGEMENT SYSTEM ==========");
                System.out.println("1. Admin Login");
                System.out.println("2. Customer Portal");
                System.out.println("3. Exit");
                int choice = InputHelper.readInt("Enter your choice: ", 1, 3);
                switch (choice) {
                    case 1:
                        if (admin.login()) admin.showMenu();
                        break;
                    case 2:
                        portal.showMenu();
                        break;
                    case 3:
                        System.out.println("Thank you for using the Hotel Management System. Goodbye!");
                        running = false;
                        break;
                    default:
                        break;
                }
            }
        } catch (NoSuchElementException e) {
            System.out.println("\nInput closed. Exiting.");
        }
    }
}

class Admin {
    // username -> password. Add or remove admins here.
    private static final java.util.Map<String, String> ADMINS = java.util.Map.of(
            "admin", "admin123",
            "pranav", "pranav123",
            "jasheel", "jasheel123"
    );
    private static final int MAX_LOGIN_ATTEMPTS = 3;

    private final Hotel hotel;

    private interface Action {
        void run() throws HotelException;
    }

    public Admin(Hotel hotel) {
        this.hotel = hotel;
    }

    // ================= Authentication =================

    public boolean authenticate(String user, String pass) {
        return ADMINS.containsKey(user) && ADMINS.get(user).equals(pass);
    }

    public boolean login() {
        System.out.println("\n--- ADMIN LOGIN ---");
        for (int attempt = 1; attempt <= MAX_LOGIN_ATTEMPTS; attempt++) {
            String user = InputHelper.readLine("Username: ").trim();
            String pass = InputHelper.readLine("Password: ").trim();
            if (authenticate(user, pass)) {
                System.out.println("Login successful. Welcome, administrator!");
                return true;
            }
            System.out.println("  [Error] Invalid credentials. Attempts left: " + (MAX_LOGIN_ATTEMPTS - attempt));
        }
        System.out.println("Too many failed attempts. Returning to main menu.");
        return false;
    }

    private void attempt(Action action) {
        try {
            action.run();
        } catch (HotelException e) {
            System.out.println("  [Error] " + e.getMessage());
        }
    }

    // ================= Main admin menu =================

    public void showMenu() {
        boolean running = true;
        while (running) {
            System.out.println("\n========== ADMIN MENU ==========");
            System.out.println("1. Hotel Overview");
            System.out.println("2. Room Management");
            System.out.println("3. Housekeeping Management");
            System.out.println("4. Booking Management");
            System.out.println("5. Check-in / Check-out");
            System.out.println("6. Logout");
            int choice = InputHelper.readInt("Enter choice: ", 1, 6);
            switch (choice) {
                case 1: viewOverview(); break;
                case 2: roomMenu(); break;
                case 3: housekeepingMenu(); break;
                case 4: bookingMenu(); break;
                case 5: checkInOutMenu(); break;
                case 6:
                    System.out.println("Logged out.");
                    running = false;
                    break;
                default: break;
            }
        }
    }

    // ================= A. Overview =================

    private void viewOverview() {
        System.out.println("\n===== HOTEL OVERVIEW: " + hotel.getName() + " =====");
        System.out.println("  Total rooms             : " + hotel.getTotalRooms());
        System.out.println("  Available rooms         : " + hotel.countByStatus(RoomStatus.AVAILABLE));
        System.out.println("  Occupied rooms          : " + hotel.countByStatus(RoomStatus.OCCUPIED));
        System.out.println("  Rooms under cleaning    : " + hotel.countByStatus(RoomStatus.UNDER_CLEANING));
        System.out.println("  Rooms under maintenance : " + hotel.countByStatus(RoomStatus.UNDER_MAINTENANCE));
        System.out.println("  Total active bookings   : " + hotel.countActiveBookings()
                + " (" + hotel.getBookingsByStatus(BookingStatus.CONFIRMED).size() + " confirmed, "
                + hotel.getBookingsByStatus(BookingStatus.CHECKED_IN).size() + " checked in)");
    }

    // ================= B. Room management =================

    private void roomMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- ROOM MANAGEMENT ----------");
            System.out.println("1. View all rooms");
            System.out.println("2. Add new room");
            System.out.println("3. Remove room");
            System.out.println("4. Modify room details");
            System.out.println("5. Search room by number");
            System.out.println("6. Filter rooms by category");
            System.out.println("7. Filter rooms by AC / Non-AC");
            System.out.println("8. View rooms by status");
            System.out.println("9. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 9);
            switch (choice) {
                case 1:
                    System.out.println("\nAll rooms (" + hotel.getTotalRooms() + "):");
                    Room.printTable(hotel.getAllRooms(), true);
                    break;
                case 2: addRoom(); break;
                case 3: removeRoom(); break;
                case 4: modifyRoom(); break;
                case 5: searchRoom(); break;
                case 6: {
                    final RoomCategory cat = InputHelper.readCategory();
                    Room.printTable(hotel.filterRooms(r -> r.getCategory() == cat), true);
                    break;
                }
                case 7: {
                    final boolean ac = InputHelper.readAc();
                    Room.printTable(hotel.filterRooms(r -> r.isAc() == ac), true);
                    break;
                }
                case 8: {
                    RoomStatus status = InputHelper.readStatus();
                    System.out.println("\nRooms with status \"" + status + "\":");
                    Room.printTable(hotel.getRoomsByStatus(status), true);
                    break;
                }
                case 9: back = true; break;
                default: break;
            }
        }
    }

    private void addRoom() {
        System.out.println("\n--- Add New Room ---");
        int number = InputHelper.readInt("Room number: ", 1, 99999);
        if (hotel.findRoom(number) != null) {
            System.out.println("  [Error] Room " + number + " already exists.");
            return;
        }
        RoomCategory category = InputHelper.readCategory();
        boolean ac = InputHelper.readAc();
        if (!category.supportsAc(ac)) {
            System.out.println("  [Error] " + category + " rooms are only offered as AC.");
            return;
        }
        int occupancy = InputHelper.readInt("Maximum occupancy (1-" + Hotel.MAX_OCCUPANCY_LIMIT + "): ",
                1, Hotel.MAX_OCCUPANCY_LIMIT);
        int suggested = category.getSuggestedPrice(ac);
        int price = InputHelper.readInt("Price per night in Rs. (0 = suggested Rs. " + suggested + "): ", 0, 1000000);
        if (price == 0) price = suggested;
        final int fPrice = price;
        attempt(() -> {
            hotel.addRoom(number, category, ac, occupancy, fPrice);
            System.out.println("Room " + number + " added successfully.");
        });
    }

    private void removeRoom() {
        System.out.println("\n--- Remove Room ---");
        int number = InputHelper.readInt("Room number to remove: ", 1, 99999);
        attempt(() -> {
            Room room = hotel.requireRoom(number);
            if (hotel.hasActiveBookings(room)) {
                throw new HotelException("Room " + number + " has active bookings and cannot be removed.");
            }
            if (InputHelper.readYesNo("Remove " + room + "? (y/n): ")) {
                hotel.removeRoom(number);
                System.out.println("Room " + number + " removed.");
            } else {
                System.out.println("Removal cancelled.");
            }
        });
    }

    private void modifyRoom() {
        System.out.println("\n--- Modify Room ---");
        int number = InputHelper.readInt("Room number to modify: ", 1, 99999);
        Room room = hotel.findRoom(number);
        if (room == null) {
            System.out.println("  [Error] Room " + number + " does not exist.");
            return;
        }
        RoomCategory category = room.getCategory();
        boolean ac = room.isAc();
        int occupancy = room.getMaxOccupancy();
        int price = room.getPricePerNight();
        boolean editing = true;
        while (editing) {
            System.out.println("\nCurrent (unsaved) values for room " + number + ": " + category + ", "
                    + (ac ? "AC" : "Non-AC") + ", max " + occupancy + " guests, Rs. " + price + "/night");
            System.out.println("1. Change category");
            System.out.println("2. Change AC / Non-AC");
            System.out.println("3. Change maximum occupancy");
            System.out.println("4. Change price per night");
            System.out.println("5. Save changes");
            System.out.println("6. Discard changes");
            int choice = InputHelper.readInt("Enter choice: ", 1, 6);
            switch (choice) {
                case 1: category = InputHelper.readCategory(); break;
                case 2: ac = InputHelper.readAc(); break;
                case 3: occupancy = InputHelper.readInt("New maximum occupancy: ", 1, Hotel.MAX_OCCUPANCY_LIMIT); break;
                case 4: price = InputHelper.readInt("New price per night (Rs.): ", 1, 1000000); break;
                case 5: {
                    final RoomCategory fc = category;
                    final boolean fa = ac;
                    final int fo = occupancy;
                    final int fp = price;
                    try {
                        hotel.updateRoom(number, fc, fa, fo, fp);
                        System.out.println("Room " + number + " updated.");
                        editing = false;
                    } catch (HotelException e) {
                        System.out.println("  [Error] " + e.getMessage() + " Adjust the values and try again.");
                    }
                    break;
                }
                case 6:
                    System.out.println("Changes discarded.");
                    editing = false;
                    break;
                default: break;
            }
        }
    }

    private void searchRoom() {
        int number = InputHelper.readInt("Room number to search: ", 1, 99999);
        Room room = hotel.findRoom(number);
        if (room == null) {
            System.out.println("  Room " + number + " not found.");
            return;
        }
        List<Room> single = new java.util.ArrayList<>();
        single.add(room);
        Room.printTable(single, true);
        List<Booking> active = hotel.getActiveBookingsForRoom(room);
        if (!active.isEmpty()) {
            System.out.println("\nActive bookings for this room:");
            Booking.printTable(active);
        }
    }

    // ================= C. Housekeeping =================

    private void housekeepingMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- HOUSEKEEPING ----------");
            System.out.println("1. View rooms under cleaning");
            System.out.println("2. Mark occupied room as Under Cleaning (after checkout)");
            System.out.println("3. Mark cleaning completed (room becomes Available)");
            System.out.println("4. Mark room as Under Maintenance");
            System.out.println("5. Restore room from maintenance (becomes Available)");
            System.out.println("6. View rooms under maintenance");
            System.out.println("7. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 7);
            switch (choice) {
                case 1:
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_CLEANING), true);
                    break;
                case 2: {
                    int n = InputHelper.readInt("Room number: ", 1, 99999);
                    attempt(() -> {
                        hotel.markUnderCleaning(n);
                        System.out.println("Room " + n + " is now Under Cleaning.");
                    });
                    break;
                }
                case 3: {
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_CLEANING), true);
                    int n = InputHelper.readInt("Room number whose cleaning is complete: ", 1, 99999);
                    attempt(() -> {
                        hotel.completeCleaning(n);
                        System.out.println("Cleaning completed. Room " + n + " is now Available.");
                    });
                    break;
                }
                case 4: {
                    int n = InputHelper.readInt("Room number to send for maintenance: ", 1, 99999);
                    attempt(() -> {
                        hotel.markUnderMaintenance(n);
                        System.out.println("Room " + n + " is now Under Maintenance.");
                    });
                    break;
                }
                case 5: {
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_MAINTENANCE), true);
                    int n = InputHelper.readInt("Room number whose maintenance is complete: ", 1, 99999);
                    attempt(() -> {
                        hotel.completeMaintenance(n);
                        System.out.println("Maintenance completed. Room " + n + " is now Available.");
                    });
                    break;
                }
                case 6:
                    Room.printTable(hotel.getRoomsByStatus(RoomStatus.UNDER_MAINTENANCE), true);
                    break;
                case 7: back = true; break;
                default: break;
            }
        }
    }

    // ================= D. Booking management =================

    private void bookingMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- BOOKING MANAGEMENT ----------");
            System.out.println("1. View current bookings (confirmed / checked in)");
            System.out.println("2. View completed bookings");
            System.out.println("3. View cancelled bookings");
            System.out.println("4. Search booking by ID (with customer details)");
            System.out.println("5. Cancel a booking");
            System.out.println("6. View total revenue (completed bookings)");
            System.out.println("7. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 7);
            switch (choice) {
                case 1:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN));
                    break;
                case 2:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.COMPLETED));
                    break;
                case 3:
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CANCELLED));
                    break;
                case 4: {
                    String id = InputHelper.readLine("Booking ID: ");
                    attempt(() -> hotel.requireBooking(id).printDetails());
                    break;
                }
                case 5: {
                    Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED));
                    String id = InputHelper.readLine("Booking ID to cancel (blank to go back): ");
                    if (id.trim().isEmpty()) break;
                    attempt(() -> {
                        Booking b = hotel.requireBooking(id);
                        if (InputHelper.readYesNo("Cancel booking " + b.getBookingId() + " for "
                                + b.getCustomer().getName() + "? (y/n): ")) {
                            hotel.cancelBooking(id);
                            System.out.println("Booking " + b.getBookingId() + " cancelled.");
                        } else {
                            System.out.println("Cancellation aborted.");
                        }
                    });
                    break;
                }
                case 6:
                    System.out.println("Total revenue from completed bookings: Rs. " + hotel.getTotalRevenue());
                    break;
                case 7: back = true; break;
                default: break;
            }
        }
    }

    // ================= E. Check-in / Check-out =================

    private void checkInOutMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("\n---------- CHECK-IN / CHECK-OUT ----------");
            System.out.println("1. Check in a customer");
            System.out.println("2. Check out a customer");
            System.out.println("3. Back");
            int choice = InputHelper.readInt("Enter choice: ", 1, 3);
            switch (choice) {
                case 1: checkIn(); break;
                case 2: checkOut(); break;
                case 3: back = true; break;
                default: break;
            }
        }
    }

    private void checkIn() {
        System.out.println("\nConfirmed reservations:");
        Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CONFIRMED));
        String id = InputHelper.readLine("Booking ID to check in (blank to go back): ");
        if (id.trim().isEmpty()) return;
        attempt(() -> {
            Booking b = hotel.requireBooking(id);
            if (b.getStatus() == BookingStatus.CONFIRMED && LocalDate.now().isBefore(b.getCheckIn())) {
                if (!InputHelper.readYesNo("Reservation starts on " + b.getCheckIn()
                        + " (today is " + LocalDate.now() + "). Check in early? (y/n): ")) {
                    System.out.println("Check-in aborted.");
                    return;
                }
            }
            hotel.checkIn(id);
            System.out.println("Checked in " + b.getCustomer().getName() + ". Room "
                    + b.getRoom().getRoomNumber() + " is now Occupied.");
        });
    }

    private void checkOut() {
        System.out.println("\nCurrently checked-in guests:");
        Booking.printTable(hotel.getBookingsByStatus(BookingStatus.CHECKED_IN));
        String id = InputHelper.readLine("Booking ID to check out (blank to go back): ");
        if (id.trim().isEmpty()) return;
        attempt(() -> {
            Booking b = hotel.checkOut(id);
            System.out.println("Checked out " + b.getCustomer().getName() + ". Room "
                    + b.getRoom().getRoomNumber() + " is now Under Cleaning.");
            System.out.println("Amount billed: Rs. " + b.getTotalAmount());
        });
    }
}

class CustomerPortal {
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

final class Hotel {
    public static final int MAX_STAY_NIGHTS = 30;
    public static final int MAX_ADVANCE_DAYS = 365;
    public static final int MAX_OCCUPANCY_LIMIT = 10;

    private final String name;
    private final HotelDAO dao = new HotelDAO();
    private final List<Room> rooms = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();

    /** Loads all rooms and bookings from MySQL (and preloads the 15 sample rooms on first run). */
    public Hotel(String name) throws HotelException {
        this.name = name;
        try {
            dao.initSchema();
            if (dao.countRooms() == 0) {
                dao.insertRooms(buildSampleRooms());
            }
            Map<Integer, Room> byNumber = new HashMap<>();
            for (Room r : dao.loadRooms(true)) {
                rooms.add(r);
                byNumber.put(r.getRoomNumber(), r);
            }
            for (Room r : dao.loadRooms(false)) { // removed rooms, kept only for booking history
                byNumber.put(r.getRoomNumber(), r);
            }
            bookings.addAll(dao.loadBookings(byNumber));
            Booking.setIdCounter(Math.max(1000, dao.maxBookingNumber()));
        } catch (SQLException | IllegalArgumentException e) {
            throw new HotelException("Database error: " + e.getMessage());
        }
    }

    public String getName() { return name; }

    private static HotelException dbError(SQLException e) {
        return new HotelException("Database error: " + e.getMessage());
    }

    private List<Room> buildSampleRooms() {
        List<Room> list = new ArrayList<>();
        list.add(new Room(101, RoomCategory.STANDARD_SINGLE, true, 1, 1500));
        list.add(new Room(102, RoomCategory.STANDARD_SINGLE, false, 1, 1000));
        list.add(new Room(103, RoomCategory.STANDARD_SINGLE, true, 2, 1500));
        list.add(new Room(104, RoomCategory.STANDARD_SINGLE, false, 2, 1000));
        list.add(new Room(105, RoomCategory.STANDARD_DOUBLE, true, 2, 2300));
        Room r106 = new Room(106, RoomCategory.STANDARD_DOUBLE, false, 2, 1800);
        r106.setStatus(RoomStatus.UNDER_CLEANING); // sample: a room being cleaned
        list.add(r106);
        list.add(new Room(107, RoomCategory.STANDARD_DOUBLE, true, 3, 2300));
        list.add(new Room(108, RoomCategory.STANDARD_DOUBLE, false, 3, 1800));
        list.add(new Room(201, RoomCategory.DELUXE, true, 3, 3000));
        list.add(new Room(202, RoomCategory.DELUXE, true, 3, 3000));
        list.add(new Room(203, RoomCategory.DELUXE, true, 4, 3000));
        Room r204 = new Room(204, RoomCategory.DELUXE, true, 4, 3000);
        r204.setStatus(RoomStatus.UNDER_MAINTENANCE); // sample: a room under maintenance
        list.add(r204);
        list.add(new Room(301, RoomCategory.SUITE, true, 4, 5000));
        list.add(new Room(302, RoomCategory.SUITE, true, 4, 5000));
        list.add(new Room(303, RoomCategory.SUITE, true, 6, 5000));
        return list;
    }

    // ================= Room queries =================

    public Room findRoom(int roomNumber) {
        for (Room r : rooms) {
            if (r.getRoomNumber() == roomNumber) return r;
        }
        return null;
    }

    public List<Room> getAllRooms() {
        return filterRooms(r -> true);
    }

    public List<Room> filterRooms(Predicate<Room> condition) {
        List<Room> result = new ArrayList<>();
        for (Room r : rooms) {
            if (condition.test(r)) result.add(r);
        }
        result.sort(Comparator.comparingInt(Room::getRoomNumber));
        return result;
    }

    public List<Room> getRoomsByStatus(RoomStatus status) {
        return filterRooms(r -> r.getStatus() == status);
    }

    public List<Room> getAvailableRooms() {
        return getRoomsByStatus(RoomStatus.AVAILABLE);
    }

    /** Customer-facing search: only ever returns rooms that are Available. */
    public List<Room> searchAvailable(Predicate<Room> extraCondition) {
        return filterRooms(r -> r.isAvailable() && extraCondition.test(r));
    }

    public int countByStatus(RoomStatus status) {
        return getRoomsByStatus(status).size();
    }

    public int getTotalRooms() { return rooms.size(); }

    // ================= Room management =================

    private void validateRoomSpec(RoomCategory category, boolean ac, int occupancy, int price) throws HotelException {
        if (!category.supportsAc(ac)) {
            throw new HotelException(category.getLabel() + " rooms are only offered as AC.");
        }
        if (occupancy < 1 || occupancy > MAX_OCCUPANCY_LIMIT) {
            throw new HotelException("Maximum occupancy must be between 1 and " + MAX_OCCUPANCY_LIMIT + ".");
        }
        if (price <= 0) {
            throw new HotelException("Price per night must be greater than zero.");
        }
    }

    public void addRoom(int number, RoomCategory category, boolean ac, int occupancy, int price) throws HotelException {
        if (number <= 0) throw new HotelException("Room number must be positive.");
        if (findRoom(number) != null) throw new HotelException("Room " + number + " already exists.");
        validateRoomSpec(category, ac, occupancy, price);
        Room room = new Room(number, category, ac, occupancy, price);
        try {
            dao.insertRoom(room);
        } catch (SQLException e) {
            throw dbError(e);
        }
        rooms.add(room);
    }

    public void removeRoom(int number) throws HotelException {
        Room room = requireRoom(number);
        if (hasActiveBookings(room)) {
            throw new HotelException("Room " + number + " has active bookings and cannot be removed.");
        }
        try {
            dao.deactivateRoom(number);
        } catch (SQLException e) {
            throw dbError(e);
        }
        rooms.remove(room);
    }

    public void updateRoom(int number, RoomCategory category, boolean ac, int occupancy, int price) throws HotelException {
        Room room = requireRoom(number);
        validateRoomSpec(category, ac, occupancy, price);
        for (Booking b : bookings) {
            if (b.getRoom() == room && b.isActive() && b.getGuests() > occupancy) {
                throw new HotelException("Booking " + b.getBookingId() + " has " + b.getGuests()
                        + " guests; occupancy cannot be set lower than that.");
            }
        }
        try {
            dao.updateRoomDetails(number, category, ac, occupancy, price);
        } catch (SQLException e) {
            throw dbError(e);
        }
        room.setCategory(category);
        room.setAc(ac);
        room.setMaxOccupancy(occupancy);
        room.setPricePerNight(price);
    }

    public Room requireRoom(int number) throws HotelException {
        Room room = findRoom(number);
        if (room == null) throw new HotelException("Room " + number + " does not exist.");
        return room;
    }

    /** Saves the new status to MySQL first, then updates the in-memory room. */
    private void setRoomStatus(Room room, RoomStatus status) throws HotelException {
        try {
            dao.updateRoomStatus(room.getRoomNumber(), status);
        } catch (SQLException e) {
            throw dbError(e);
        }
        room.setStatus(status);
    }

    private void setBookingStatus(Booking booking, BookingStatus status) throws HotelException {
        try {
            dao.updateBookingStatus(booking.getBookingId(), status);
        } catch (SQLException e) {
            throw dbError(e);
        }
        booking.setStatus(status);
    }

    // ================= Housekeeping =================

    /** For an occupied room whose guest has left, hand it over to housekeeping. */
    public void markUnderCleaning(int number) throws HotelException {
        Room room = requireRoom(number);
        if (room.getStatus() != RoomStatus.OCCUPIED) {
            throw new HotelException("Room " + number + " is " + room.getStatus() + ", not Occupied.");
        }
        for (Booking b : bookings) {
            if (b.getRoom() == room && b.getStatus() == BookingStatus.CHECKED_IN) {
                throw new HotelException("Guest " + b.getCustomer().getName() + " (" + b.getBookingId()
                        + ") is still checked in. Use Check-out instead.");
            }
        }
        setRoomStatus(room, RoomStatus.UNDER_CLEANING);
    }

    public void completeCleaning(int number) throws HotelException {
        Room room = requireRoom(number);
        if (room.getStatus() != RoomStatus.UNDER_CLEANING) {
            throw new HotelException("Room " + number + " is " + room.getStatus() + ", not Under Cleaning.");
        }
        setRoomStatus(room, RoomStatus.AVAILABLE);
    }

    public void markUnderMaintenance(int number) throws HotelException {
        Room room = requireRoom(number);
        if (room.getStatus() == RoomStatus.OCCUPIED) {
            throw new HotelException("Room " + number + " is occupied. Check the guest out first.");
        }
        if (room.getStatus() == RoomStatus.UNDER_MAINTENANCE) {
            throw new HotelException("Room " + number + " is already Under Maintenance.");
        }
        setRoomStatus(room, RoomStatus.UNDER_MAINTENANCE);
    }

    public void completeMaintenance(int number) throws HotelException {
        Room room = requireRoom(number);
        if (room.getStatus() != RoomStatus.UNDER_MAINTENANCE) {
            throw new HotelException("Room " + number + " is " + room.getStatus() + ", not Under Maintenance.");
        }
        setRoomStatus(room, RoomStatus.AVAILABLE);
    }

    // ================= Booking =================

    public boolean hasConflict(Room room, LocalDate in, LocalDate out) {
        for (Booking b : bookings) {
            if (b.getRoom() == room && b.isActive() && b.overlaps(in, out)) return true;
        }
        return false;
    }

    public boolean hasActiveBookings(Room room) {
        for (Booking b : bookings) {
            if (b.getRoom() == room && b.isActive()) return true;
        }
        return false;
    }

    /** Applies every booking rule; returns the room when the request is valid. */
    public Room validateBookingRequest(int roomNumber, int guests, LocalDate in, LocalDate out) throws HotelException {
        Room room = findRoom(roomNumber);
        if (room == null) throw new HotelException("Invalid room number: " + roomNumber + ".");
        if (!room.isAvailable()) {
            throw new HotelException("Room " + roomNumber + " cannot be booked (status: " + room.getStatus() + ").");
        }
        if (in == null || out == null) throw new HotelException("Check-in and check-out dates are required.");
        if (in.isBefore(LocalDate.now())) throw new HotelException("Check-in date cannot be in the past.");
        if (ChronoUnit.DAYS.between(LocalDate.now(), in) > MAX_ADVANCE_DAYS) {
            throw new HotelException("Bookings can only be made up to " + MAX_ADVANCE_DAYS + " days in advance.");
        }
        if (!out.isAfter(in)) throw new HotelException("Check-out date must be later than the check-in date.");
        if (ChronoUnit.DAYS.between(in, out) > MAX_STAY_NIGHTS) { // long compare: no int overflow
            throw new HotelException("Maximum stay is " + MAX_STAY_NIGHTS + " nights.");
        }
        if (guests < 1) throw new HotelException("At least one guest is required.");
        if (guests > room.getMaxOccupancy()) {
            throw new HotelException("Room " + roomNumber + " allows at most " + room.getMaxOccupancy() + " guest(s).");
        }
        if (hasConflict(room, in, out)) {
            throw new HotelException("Room " + roomNumber + " is already reserved for overlapping dates.");
        }
        return room;
    }

    public Booking createBooking(String name, String phone, int roomNumber, int guests,
                                 LocalDate in, LocalDate out) throws HotelException {
        if (!Customer.isValidName(name)) throw new HotelException("Invalid customer name.");
        if (!Customer.isValidPhone(phone)) throw new HotelException("Invalid phone number.");
        Room room = validateBookingRequest(roomNumber, guests, in, out);
        Booking booking = new Booking(new Customer(name.trim(), phone.trim()), room, guests, in, out);
        try {
            dao.insertBooking(booking);
        } catch (SQLException e) {
            Booking.releaseId(booking.getBookingId()); // nothing was saved, so don't burn the ID
            throw dbError(e);
        }
        bookings.add(booking);
        return booking;
    }

    public Booking findBooking(String id) {
        if (id == null) return null;
        String key = id.trim();
        for (Booking b : bookings) {
            if (b.getBookingId().equalsIgnoreCase(key)) return b;
        }
        return null;
    }

    public Booking requireBooking(String id) throws HotelException {
        Booking b = findBooking(id);
        if (b == null) throw new HotelException("No booking found with ID \"" + id.trim() + "\".");
        return b;
    }

    public List<Booking> getBookingsByStatus(BookingStatus... statuses) {
        List<Booking> result = new ArrayList<>();
        for (Booking b : bookings) {
            for (BookingStatus s : statuses) {
                if (b.getStatus() == s) {
                    result.add(b);
                    break;
                }
            }
        }
        return result;
    }

    public List<Booking> getBookingsByPhone(String phone) {
        List<Booking> result = new ArrayList<>();
        for (Booking b : bookings) {
            if (b.getCustomer().getPhone().equals(phone.trim())) result.add(b);
        }
        return result;
    }

    public List<Booking> getActiveBookingsForRoom(Room room) {
        List<Booking> result = new ArrayList<>();
        for (Booking b : bookings) {
            if (b.getRoom() == room && b.isActive()) result.add(b);
        }
        return result;
    }

    public int countActiveBookings() {
        return getBookingsByStatus(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN).size();
    }

    public void cancelBooking(String id) throws HotelException {
        Booking b = requireBooking(id);
        switch (b.getStatus()) {
            case CONFIRMED:
                setBookingStatus(b, BookingStatus.CANCELLED); // no longer blocks the room
                break;
            case CHECKED_IN:
                throw new HotelException("Booking " + b.getBookingId() + " is already checked in. Check out instead.");
            case COMPLETED:
                throw new HotelException("Booking " + b.getBookingId() + " is already completed.");
            default:
                throw new HotelException("Booking " + b.getBookingId() + " is already cancelled.");
        }
    }

    public Booking checkIn(String id) throws HotelException {
        Booking b = requireBooking(id);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw new HotelException("Booking " + b.getBookingId() + " is " + b.getStatus() + "; only Confirmed bookings can check in.");
        }
        Room room = b.getRoom();
        if (!room.isAvailable()) {
            throw new HotelException("Room " + room.getRoomNumber() + " is not ready (status: " + room.getStatus() + ").");
        }
        try {
            dao.checkIn(b.getBookingId(), room.getRoomNumber());
        } catch (SQLException e) {
            throw dbError(e);
        }
        room.setStatus(RoomStatus.OCCUPIED);
        b.setStatus(BookingStatus.CHECKED_IN);
        return b;
    }

    public Booking checkOut(String id) throws HotelException {
        Booking b = requireBooking(id);
        if (b.getStatus() != BookingStatus.CHECKED_IN) {
            throw new HotelException("Booking " + b.getBookingId() + " is " + b.getStatus() + "; only checked-in guests can check out.");
        }
        try {
            dao.checkOut(b.getBookingId(), b.getRoom().getRoomNumber());
        } catch (SQLException e) {
            throw dbError(e);
        }
        b.setStatus(BookingStatus.COMPLETED);
        b.getRoom().setStatus(RoomStatus.UNDER_CLEANING); // available only after housekeeping finishes
        return b;
    }

    public long getTotalRevenue() {
        long total = 0;
        for (Booking b : bookings) {
            if (b.getStatus() == BookingStatus.COMPLETED) total += b.getTotalAmount();
        }
        return total;
    }
}

/** Data access object: every SQL statement for the hotel lives in this class. */
class HotelDAO {
    // ---- MySQL login. Override with the DB_URL / DB_USER / DB_PASSWORD environment variables,
    // ---- or edit the defaults below to match your local MySQL setup.
    private static final String URL = env("DB_URL",
            "jdbc:mysql://localhost:3306/hotel_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
    private static final String USER = env("DB_USER", "root");
    private static final String PASSWORD = env("DB_PASSWORD", "");

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return (v == null || v.isEmpty()) ? fallback : v;
    }

    private static final String UPSERT_ROOM =
            "INSERT INTO rooms (room_number, category, is_ac, max_occupancy, price_per_night, status, is_active) "
          + "VALUES (?, ?, ?, ?, ?, ?, 1) "
          + "ON DUPLICATE KEY UPDATE category = VALUES(category), is_ac = VALUES(is_ac), "
          + "max_occupancy = VALUES(max_occupancy), price_per_night = VALUES(price_per_night), "
          + "status = VALUES(status), is_active = 1";

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    // ================= Schema =================

    /** Creates the tables on first run (this replaces the old schema.sql). */
    public void initSchema() throws SQLException {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS rooms ("
                    + "room_number INT PRIMARY KEY, "
                    + "category VARCHAR(20) NOT NULL, "
                    + "is_ac BOOLEAN NOT NULL, "
                    + "max_occupancy INT NOT NULL, "
                    + "price_per_night INT NOT NULL, "
                    + "status VARCHAR(20) NOT NULL, "
                    + "is_active BOOLEAN NOT NULL DEFAULT 1)");
            st.execute("CREATE TABLE IF NOT EXISTS bookings ("
                    + "booking_id VARCHAR(10) PRIMARY KEY, "
                    + "customer_name VARCHAR(50) NOT NULL, "
                    + "customer_phone VARCHAR(10) NOT NULL, "
                    + "room_number INT NOT NULL, "
                    + "guests INT NOT NULL, "
                    + "check_in DATE NOT NULL, "
                    + "check_out DATE NOT NULL, "
                    + "price_per_night INT NOT NULL, "
                    + "status VARCHAR(20) NOT NULL, "
                    + "FOREIGN KEY (room_number) REFERENCES rooms(room_number))");
        }
    }

    // ================= Rooms =================

    public int countRooms() throws SQLException {
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM rooms")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void bindRoom(PreparedStatement ps, Room r) throws SQLException {
        ps.setInt(1, r.getRoomNumber());
        ps.setString(2, r.getCategory().name());
        ps.setBoolean(3, r.isAc());
        ps.setInt(4, r.getMaxOccupancy());
        ps.setInt(5, r.getPricePerNight());
        ps.setString(6, r.getStatus().name());
    }

    /** Inserts several rooms in one transaction (used for the preloaded sample data). */
    public void insertRooms(List<Room> rooms) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(UPSERT_ROOM)) {
                for (Room r : rooms) {
                    bindRoom(ps, r);
                    ps.executeUpdate();
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Adds a room; a previously removed room with the same number is brought back. */
    public void insertRoom(Room room) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(UPSERT_ROOM)) {
            bindRoom(ps, room);
            ps.executeUpdate();
        }
    }

    /** active = true: rooms in the hotel; active = false: removed rooms kept for booking history. */
    public List<Room> loadRooms(boolean active) throws SQLException {
        String sql = "SELECT room_number, category, is_ac, max_occupancy, price_per_night, status "
                   + "FROM rooms WHERE is_active = ? ORDER BY room_number";
        List<Room> result = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setBoolean(1, active);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Room r = new Room(rs.getInt("room_number"),
                            RoomCategory.valueOf(rs.getString("category")),
                            rs.getBoolean("is_ac"),
                            rs.getInt("max_occupancy"),
                            rs.getInt("price_per_night"));
                    r.setStatus(RoomStatus.valueOf(rs.getString("status")));
                    result.add(r);
                }
            }
        }
        return result;
    }

    public void updateRoomDetails(int number, RoomCategory category, boolean ac, int occupancy, int price)
            throws SQLException {
        String sql = "UPDATE rooms SET category = ?, is_ac = ?, max_occupancy = ?, price_per_night = ? "
                   + "WHERE room_number = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, category.name());
            ps.setBoolean(2, ac);
            ps.setInt(3, occupancy);
            ps.setInt(4, price);
            ps.setInt(5, number);
            ps.executeUpdate();
        }
    }

    public void updateRoomStatus(int number, RoomStatus status) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE rooms SET status = ? WHERE room_number = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, number);
            ps.executeUpdate();
        }
    }

    /** Rooms are never deleted, so old bookings keep their room; they are just hidden. */
    public void deactivateRoom(int number) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE rooms SET is_active = 0 WHERE room_number = ?")) {
            ps.setInt(1, number);
            ps.executeUpdate();
        }
    }

    // ================= Bookings =================

    public void insertBooking(Booking b) throws SQLException {
        String sql = "INSERT INTO bookings (booking_id, customer_name, customer_phone, room_number, guests, "
                   + "check_in, check_out, price_per_night, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, b.getBookingId());
            ps.setString(2, b.getCustomer().getName());
            ps.setString(3, b.getCustomer().getPhone());
            ps.setInt(4, b.getRoom().getRoomNumber());
            ps.setInt(5, b.getGuests());
            ps.setDate(6, java.sql.Date.valueOf(b.getCheckIn()));
            ps.setDate(7, java.sql.Date.valueOf(b.getCheckOut()));
            ps.setInt(8, b.getPricePerNight());
            ps.setString(9, b.getStatus().name());
            ps.executeUpdate();
        }
    }

    public void updateBookingStatus(String bookingId, BookingStatus status) throws SQLException {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("UPDATE bookings SET status = ? WHERE booking_id = ?")) {
            ps.setString(1, status.name());
            ps.setString(2, bookingId);
            ps.executeUpdate();
        }
    }

    /** Booking becomes Checked In and the room Occupied, together or not at all. */
    public void checkIn(String bookingId, int roomNumber) throws SQLException {
        changeStay(bookingId, BookingStatus.CHECKED_IN, roomNumber, RoomStatus.OCCUPIED);
    }

    /** Booking becomes Completed and the room Under Cleaning, together or not at all. */
    public void checkOut(String bookingId, int roomNumber) throws SQLException {
        changeStay(bookingId, BookingStatus.COMPLETED, roomNumber, RoomStatus.UNDER_CLEANING);
    }

    private void changeStay(String bookingId, BookingStatus bookingStatus, int roomNumber, RoomStatus roomStatus)
            throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try (PreparedStatement pb = c.prepareStatement("UPDATE bookings SET status = ? WHERE booking_id = ?");
                 PreparedStatement pr = c.prepareStatement("UPDATE rooms SET status = ? WHERE room_number = ?")) {
                pb.setString(1, bookingStatus.name());
                pb.setString(2, bookingId);
                pb.executeUpdate();
                pr.setString(1, roomStatus.name());
                pr.setInt(2, roomNumber);
                pr.executeUpdate();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Highest numeric part of any stored Booking ID (0 if there are none). */
    public int maxBookingNumber() throws SQLException {
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT MAX(CAST(SUBSTRING(booking_id, 3) AS UNSIGNED)) FROM bookings")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public List<Booking> loadBookings(Map<Integer, Room> roomsByNumber) throws SQLException {
        String sql = "SELECT booking_id, customer_name, customer_phone, room_number, guests, check_in, "
                   + "check_out, price_per_night, status FROM bookings ORDER BY LENGTH(booking_id), booking_id";
        List<Booking> result = new ArrayList<>();
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Room room = roomsByNumber.get(rs.getInt("room_number"));
                if (room == null) {
                    throw new SQLException("Booking " + rs.getString("booking_id") + " refers to a missing room.");
                }
                LocalDate in = rs.getDate("check_in").toLocalDate();
                LocalDate out = rs.getDate("check_out").toLocalDate();
                result.add(new Booking(rs.getString("booking_id"),
                        new Customer(rs.getString("customer_name"), rs.getString("customer_phone")),
                        room, rs.getInt("guests"), in, out, rs.getInt("price_per_night"),
                        BookingStatus.valueOf(rs.getString("status"))));
            }
        }
        return result;
    }
}

class Booking {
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

class Room {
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

class Customer {
    private String name;
    private String phone;

    public Customer(String name, String phone) {
        this.name = name;
        this.phone = phone;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public static boolean isValidName(String name) {
        return name != null && name.trim().matches("[A-Za-z][A-Za-z .'-]{1,49}");
    }

    /** 10-digit mobile number starting with 6-9. */
    public static boolean isValidPhone(String phone) {
        return phone != null && phone.trim().matches("[6-9][0-9]{9}");
    }

    @Override
    public String toString() {
        return name + " (" + phone + ")";
    }
}

/** All console input goes through here so validation lives in one place. */
final class InputHelper {
    private static final Scanner SCANNER = new Scanner(System.in);

    private InputHelper() { }

    public static String line(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }

    /** Throws NoSuchElementException when input ends; main() handles that. */
    public static String readLine(String prompt) {
        System.out.print(prompt);
        return SCANNER.nextLine();
    }

    public static int readInt(String prompt, int min, int max) {
        while (true) {
            String s = readLine(prompt).trim();
            try {
                int v = Integer.parseInt(s);
                if (v < min || v > max) {
                    System.out.println("  [Invalid] Enter a number between " + min + " and " + max + ".");
                } else {
                    return v;
                }
            } catch (NumberFormatException e) {
                System.out.println("  [Invalid] Please enter a valid whole number.");
            }
        }
    }

    public static String readName(String prompt) {
        while (true) {
            String s = readLine(prompt).trim();
            if (Customer.isValidName(s)) return s;
            System.out.println("  [Invalid] Name must be 2-50 characters (letters, spaces, . ' - only).");
        }
    }

    public static String readPhone(String prompt) {
        while (true) {
            String s = readLine(prompt).trim();
            if (Customer.isValidPhone(s)) return s;
            System.out.println("  [Invalid] Phone must be 10 digits starting with 6, 7, 8 or 9.");
        }
    }

    public static LocalDate readDate(String prompt) {
        while (true) {
            String s = readLine(prompt).trim();
            try {
                return LocalDate.parse(s);
            } catch (DateTimeParseException e) {
                System.out.println("  [Invalid] Use the format YYYY-MM-DD (e.g. 2026-12-25).");
            }
        }
    }

    public static boolean readYesNo(String prompt) {
        while (true) {
            String s = readLine(prompt).trim().toLowerCase();
            if (s.equals("y") || s.equals("yes")) return true;
            if (s.equals("n") || s.equals("no")) return false;
            System.out.println("  [Invalid] Please answer y or n.");
        }
    }

    public static RoomCategory readCategory() {
        System.out.println("Room categories:");
        RoomCategory.printMenu();
        return RoomCategory.fromChoice(readInt("Select category (1-4): ", 1, 4));
    }

    public static boolean readAc() {
        System.out.println("  1. AC");
        System.out.println("  2. Non-AC");
        return readInt("Select type (1-2): ", 1, 2) == 1;
    }

    public static RoomStatus readStatus() {
        System.out.println("Room statuses:");
        RoomStatus.printMenu();
        return RoomStatus.fromChoice(readInt("Select status (1-4): ", 1, 4));
    }
}

enum RoomCategory {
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

enum RoomStatus {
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

enum BookingStatus {
    CONFIRMED("Confirmed"),
    CHECKED_IN("Checked In"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    private final String label;

    BookingStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    @Override
    public String toString() { return label; }
}

/** Checked exception used for every business-rule violation in the hotel. */
class HotelException extends Exception {
    private static final long serialVersionUID = 1L;

    public HotelException(String message) {
        super(message);
    }
}
