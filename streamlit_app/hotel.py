"""Database access and booking rules, mirroring Hotel.java and HotelDAO.java."""
import os
import re
from contextlib import contextmanager
from datetime import date
from pathlib import Path
from urllib.parse import urlparse

import mysql.connector

MAX_STAY_NIGHTS = 30
MAX_ADVANCE_DAYS = 365
MAX_OCCUPANCY_LIMIT = 10

# key: (label, suggested AC price, suggested non-AC price or None if not offered)
CATEGORIES = {
    "STANDARD_SINGLE": ("Standard Single", 1500, 1000),
    "STANDARD_DOUBLE": ("Standard Double", 2300, 1800),
    "DELUXE": ("Deluxe", 3000, None),
    "SUITE": ("Suite", 5000, None),
}
ROOM_STATUS = {
    "AVAILABLE": "Available",
    "OCCUPIED": "Occupied",
    "UNDER_CLEANING": "Under Cleaning",
    "UNDER_MAINTENANCE": "Under Maintenance",
}
BOOKING_STATUS = {
    "CONFIRMED": "Confirmed",
    "CHECKED_IN": "Checked In",
    "COMPLETED": "Completed",
    "CANCELLED": "Cancelled",
}
ACTIVE = ("CONFIRMED", "CHECKED_IN")

SAMPLE_ROOMS = [  # number, category, ac, occupancy, price, status
    (101, "STANDARD_SINGLE", 1, 1, 1500, "AVAILABLE"),
    (102, "STANDARD_SINGLE", 0, 1, 1000, "AVAILABLE"),
    (103, "STANDARD_SINGLE", 1, 2, 1500, "AVAILABLE"),
    (104, "STANDARD_SINGLE", 0, 2, 1000, "AVAILABLE"),
    (105, "STANDARD_DOUBLE", 1, 2, 2300, "AVAILABLE"),
    (106, "STANDARD_DOUBLE", 0, 2, 1800, "UNDER_CLEANING"),
    (107, "STANDARD_DOUBLE", 1, 3, 2300, "AVAILABLE"),
    (108, "STANDARD_DOUBLE", 0, 3, 1800, "AVAILABLE"),
    (201, "DELUXE", 1, 3, 3000, "AVAILABLE"),
    (202, "DELUXE", 1, 3, 3000, "AVAILABLE"),
    (203, "DELUXE", 1, 4, 3000, "AVAILABLE"),
    (204, "DELUXE", 1, 4, 3000, "UNDER_MAINTENANCE"),
    (301, "SUITE", 1, 4, 5000, "AVAILABLE"),
    (302, "SUITE", 1, 4, 5000, "AVAILABLE"),
    (303, "SUITE", 1, 6, 5000, "AVAILABLE"),
]


class HotelError(Exception):
    """A broken booking rule or a database problem, safe to show to the user."""


def _config():
    url = os.getenv("DB_URL") or "jdbc:mysql://localhost:3306/hotel_db"
    parsed = urlparse(url.removeprefix("jdbc:"))
    return {
        "host": parsed.hostname or "localhost",
        "port": parsed.port or 3306,
        "database": parsed.path.lstrip("/") or "hotel_db",
        "user": os.getenv("DB_USER") or "root",
        # An explicitly empty DB_PASSWORD means "no password".
        "password": os.getenv("DB_PASSWORD", "pranav123"),
    }


@contextmanager
def _db(write=False):
    """One transaction. Writes are serialised so two browsers can't book the same room."""
    conn = None
    try:
        conn = mysql.connector.connect(**_config())
        cur = conn.cursor(dictionary=True)
        if write:
            cur.execute("SELECT GET_LOCK('hotel_write', 10) AS ok")
            if cur.fetchone()["ok"] != 1:
                raise HotelError("The system is busy. Please try again.")
        yield cur
        conn.commit()
    except mysql.connector.Error as e:
        raise HotelError(f"Database error: {e.msg}") from e
    finally:
        if conn is not None and conn.is_connected():
            conn.close()  # also releases the lock and rolls back anything uncommitted


def init_db():
    """Create the tables if missing and load the sample rooms on first run."""
    cfg = _config()
    schema = Path(__file__).resolve().parent.parent / "schema.sql"
    statements = [s.strip() for s in schema.read_text().split(";") if s.strip()]
    with _db(write=True) as cur:
        for s in statements:
            if s.upper().startswith("CREATE TABLE"):
                cur.execute(s)
        cur.execute("SELECT COUNT(*) AS n FROM rooms")
        if cur.fetchone()["n"] == 0:
            cur.executemany(
                "INSERT INTO rooms (room_number, category, is_ac, max_occupancy, price_per_night, status) "
                "VALUES (%s, %s, %s, %s, %s, %s)", SAMPLE_ROOMS)
    return cfg["database"]


# ---------- reads ----------

def rooms():
    with _db() as cur:
        cur.execute("SELECT * FROM rooms WHERE is_active = 1 ORDER BY room_number")
        return cur.fetchall()


def bookings(*statuses, phone=None, booking_id=None):
    sql = ("SELECT b.*, r.category, r.is_ac FROM bookings b "
           "JOIN rooms r ON r.room_number = b.room_number WHERE 1 = 1")
    args = []
    if statuses:
        sql += f" AND b.status IN ({', '.join(['%s'] * len(statuses))})"
        args += statuses
    if phone is not None:
        sql += " AND b.customer_phone = %s"
        args.append(phone.strip())
    if booking_id is not None:
        sql += " AND UPPER(b.booking_id) = %s"
        args.append(booking_id.strip().upper())
    with _db() as cur:
        cur.execute(sql + " ORDER BY LENGTH(b.booking_id), b.booking_id", args)
        rows = cur.fetchall()
    for b in rows:
        b["nights"] = (b["check_out"] - b["check_in"]).days
        b["total"] = b["nights"] * b["price_per_night"]
    return rows


def check_dates(check_in, check_out):
    if check_in is None or check_out is None:
        raise HotelError("Check-in and check-out dates are required.")
    if check_in < date.today():
        raise HotelError("Check-in date cannot be in the past.")
    if (check_in - date.today()).days > MAX_ADVANCE_DAYS:
        raise HotelError(f"Bookings can only be made up to {MAX_ADVANCE_DAYS} days in advance.")
    if check_out <= check_in:
        raise HotelError("Check-out date must be later than the check-in date.")
    if (check_out - check_in).days > MAX_STAY_NIGHTS:
        raise HotelError(f"Maximum stay is {MAX_STAY_NIGHTS} nights.")


def bookable_rooms(check_in, check_out, guests):
    """Rooms that would pass every booking rule. As in Java, the room must be Available today."""
    check_dates(check_in, check_out)
    taken = {b["room_number"] for b in bookings(*ACTIVE)
             if check_in < b["check_out"] and check_out > b["check_in"]}
    return [r for r in rooms()
            if r["status"] == "AVAILABLE" and r["max_occupancy"] >= guests
            and r["room_number"] not in taken]


# ---------- helpers used inside a transaction ----------

def _room(cur, number):
    cur.execute("SELECT * FROM rooms WHERE room_number = %s AND is_active = 1", (number,))
    room = cur.fetchone()
    if room is None:
        raise HotelError(f"Room {number} does not exist.")
    return room


def _booking(cur, booking_id):
    cur.execute("SELECT * FROM bookings WHERE UPPER(booking_id) = %s", (booking_id.strip().upper(),))
    booking = cur.fetchone()
    if booking is None:
        raise HotelError(f'No booking found with ID "{booking_id.strip()}".')
    return booking


def _set_room(cur, number, status):
    cur.execute("UPDATE rooms SET status = %s WHERE room_number = %s", (status, number))


def _set_booking(cur, booking_id, status):
    cur.execute("UPDATE bookings SET status = %s WHERE booking_id = %s", (status, booking_id))


def _validate_spec(category, ac, occupancy, price):
    label, _, non_ac = CATEGORIES[category]
    if not ac and non_ac is None:
        raise HotelError(f"{label} rooms are only offered as AC.")
    if not 1 <= occupancy <= MAX_OCCUPANCY_LIMIT:
        raise HotelError(f"Maximum occupancy must be between 1 and {MAX_OCCUPANCY_LIMIT}.")
    if price <= 0:
        raise HotelError("Price per night must be greater than zero.")


# ---------- bookings ----------

def create_booking(name, phone, room_number, guests, check_in, check_out):
    name, phone = name.strip(), phone.strip()
    if not re.fullmatch(r"[A-Za-z][A-Za-z .'-]{1,49}", name):
        raise HotelError("Name must be 2-50 characters (letters, spaces, . ' - only).")
    if not re.fullmatch(r"[6-9][0-9]{9}", phone):
        raise HotelError("Phone must be 10 digits starting with 6, 7, 8 or 9.")
    check_dates(check_in, check_out)
    with _db(write=True) as cur:
        room = _room(cur, room_number)
        if room["status"] != "AVAILABLE":
            raise HotelError(f"Room {room_number} cannot be booked (status: {ROOM_STATUS[room['status']]}).")
        if not 1 <= guests <= room["max_occupancy"]:
            raise HotelError(f"Room {room_number} allows at most {room['max_occupancy']} guest(s).")
        cur.execute(
            "SELECT 1 FROM bookings WHERE room_number = %s AND status IN ('CONFIRMED', 'CHECKED_IN') "
            "AND check_in < %s AND check_out > %s LIMIT 1", (room_number, check_out, check_in))
        if cur.fetchone():
            raise HotelError(f"Room {room_number} is already reserved for overlapping dates.")
        cur.execute("SELECT MAX(CAST(SUBSTRING(booking_id, 3) AS UNSIGNED)) AS n FROM bookings")
        booking_id = f"BK{max(1000, cur.fetchone()['n'] or 0) + 1}"
        cur.execute(
            "INSERT INTO bookings (booking_id, customer_name, customer_phone, room_number, guests, "
            "check_in, check_out, price_per_night, status) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,'CONFIRMED')",
            (booking_id, name, phone, room_number, guests, check_in, check_out, room["price_per_night"]))
    return booking_id


def cancel_booking(booking_id, phone=None):
    """Pass phone for guest cancellations, which must match the booking."""
    with _db(write=True) as cur:
        b = _booking(cur, booking_id)
        if phone is not None and b["customer_phone"] != phone.strip():
            raise HotelError("Phone number does not match this booking.")
        if b["status"] != "CONFIRMED":
            raise HotelError(f"Booking {b['booking_id']} is {BOOKING_STATUS[b['status']]} and cannot be cancelled.")
        _set_booking(cur, b["booking_id"], "CANCELLED")


def check_in_guest(booking_id):
    with _db(write=True) as cur:
        b = _booking(cur, booking_id)
        if b["status"] != "CONFIRMED":
            raise HotelError("Only Confirmed bookings can check in.")
        room = _room(cur, b["room_number"])
        if room["status"] != "AVAILABLE":
            raise HotelError(f"Room {room['room_number']} is not ready (status: {ROOM_STATUS[room['status']]}).")
        _set_booking(cur, b["booking_id"], "CHECKED_IN")
        _set_room(cur, room["room_number"], "OCCUPIED")


def check_out_guest(booking_id):
    """Returns the amount billed."""
    with _db(write=True) as cur:
        b = _booking(cur, booking_id)
        if b["status"] != "CHECKED_IN":
            raise HotelError("Only checked-in guests can check out.")
        _set_booking(cur, b["booking_id"], "COMPLETED")
        _set_room(cur, b["room_number"], "UNDER_CLEANING")
    return (b["check_out"] - b["check_in"]).days * b["price_per_night"]


# ---------- housekeeping ----------

def finish_cleaning(number):
    _move(number, "UNDER_CLEANING", "AVAILABLE")


def finish_maintenance(number):
    _move(number, "UNDER_MAINTENANCE", "AVAILABLE")


def _move(number, expected, new):
    with _db(write=True) as cur:
        if _room(cur, number)["status"] != expected:
            raise HotelError(f"Room {number} is not {ROOM_STATUS[expected]}.")
        _set_room(cur, number, new)


def start_maintenance(number):
    with _db(write=True) as cur:
        status = _room(cur, number)["status"]
        if status == "OCCUPIED":
            raise HotelError(f"Room {number} is occupied. Check the guest out first.")
        if status == "UNDER_MAINTENANCE":
            raise HotelError(f"Room {number} is already Under Maintenance.")
        _set_room(cur, number, "UNDER_MAINTENANCE")


def mark_cleaning(number):
    """For an occupied room that has no checked-in booking."""
    with _db(write=True) as cur:
        if _room(cur, number)["status"] != "OCCUPIED":
            raise HotelError(f"Room {number} is not Occupied.")
        cur.execute("SELECT 1 FROM bookings WHERE room_number = %s AND status = 'CHECKED_IN' LIMIT 1", (number,))
        if cur.fetchone():
            raise HotelError("A guest is still checked in. Use check-out instead.")
        _set_room(cur, number, "UNDER_CLEANING")


# ---------- room management ----------

def add_room(number, category, ac, occupancy, price):
    if number <= 0:
        raise HotelError("Room number must be positive.")
    _validate_spec(category, ac, occupancy, price)
    with _db(write=True) as cur:
        cur.execute("SELECT is_active FROM rooms WHERE room_number = %s", (number,))
        existing = cur.fetchone()
        if existing and existing["is_active"]:
            raise HotelError(f"Room {number} already exists.")
        cur.execute(  # a previously removed room with this number is brought back
            "INSERT INTO rooms (room_number, category, is_ac, max_occupancy, price_per_night, status, is_active) "
            "VALUES (%s, %s, %s, %s, %s, 'AVAILABLE', 1) ON DUPLICATE KEY UPDATE category = VALUES(category), "
            "is_ac = VALUES(is_ac), max_occupancy = VALUES(max_occupancy), "
            "price_per_night = VALUES(price_per_night), status = 'AVAILABLE', is_active = 1",
            (number, category, ac, occupancy, price))


def update_room(number, category, ac, occupancy, price):
    _validate_spec(category, ac, occupancy, price)
    with _db(write=True) as cur:
        _room(cur, number)
        cur.execute("SELECT booking_id, guests FROM bookings WHERE room_number = %s "
                    "AND status IN ('CONFIRMED', 'CHECKED_IN') AND guests > %s LIMIT 1", (number, occupancy))
        clash = cur.fetchone()
        if clash:
            raise HotelError(f"Booking {clash['booking_id']} has {clash['guests']} guests; "
                             "occupancy cannot be set lower than that.")
        cur.execute("UPDATE rooms SET category=%s, is_ac=%s, max_occupancy=%s, price_per_night=%s "
                    "WHERE room_number=%s", (category, ac, occupancy, price, number))


def remove_room(number):
    with _db(write=True) as cur:
        _room(cur, number)
        cur.execute("SELECT 1 FROM bookings WHERE room_number = %s "
                    "AND status IN ('CONFIRMED', 'CHECKED_IN') LIMIT 1", (number,))
        if cur.fetchone():
            raise HotelError(f"Room {number} has active bookings and cannot be removed.")
        cur.execute("UPDATE rooms SET is_active = 0 WHERE room_number = %s", (number,))
