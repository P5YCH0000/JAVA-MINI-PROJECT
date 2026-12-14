import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class Hotel {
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
