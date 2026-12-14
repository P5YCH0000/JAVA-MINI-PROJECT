"""Streamlit frontend for the Grand Palace Hotel. Run: streamlit run app.py"""
from datetime import date, timedelta

import pandas as pd
import streamlit as st

import hotel
from hotel import BOOKING_STATUS, CATEGORIES, ROOM_STATUS, HotelError

HOTEL_NAME = "Grand Palace Hotel"
# Same accounts as Admin.java
ADMINS = {"admin": "admin123", "pranav": "pranav123", "jasheel": "jasheel123"}
MAX_LOGIN_ATTEMPTS = 3
STATUS_COLOURS = {  # background, text
    "AVAILABLE": ("#D7EFE0", "#14532D"),
    "OCCUPIED": ("#14405C", "#FFFFFF"),
    "UNDER_CLEANING": ("#FCEBB6", "#6B4A00"),
    "UNDER_MAINTENANCE": ("#F6D5D5", "#8A1C1C"),
}

st.set_page_config(page_title=HOTEL_NAME, page_icon="🔑", layout="wide")


# ---------- shared pieces ----------

def rupees(amount):
    return f"₹{amount:,}"


def category(row):
    return CATEGORIES[row["category"]][0]


def ac_label(row):
    return "AC" if row["is_ac"] else "Non-AC"


def act(action, message):
    """Run a database action, then refresh so every list shows the new state."""
    try:
        result = action()
    except HotelError as e:
        st.error(str(e))
        return
    st.session_state.flash = message(result) if callable(message) else message
    st.rerun()


def booking_table(rows):
    if not rows:
        st.info("No bookings here yet.")
        return
    st.dataframe(pd.DataFrame([{
        "Booking ID": b["booking_id"], "Guest": b["customer_name"], "Phone": b["customer_phone"],
        "Room": b["room_number"], "Guests": b["guests"], "Check-in": b["check_in"],
        "Check-out": b["check_out"], "Nights": b["nights"], "Total (₹)": b["total"],
        "Status": BOOKING_STATUS[b["status"]],
    } for b in rows]), hide_index=True, width="stretch")


def bill(b):
    with st.container(border=True):
        st.subheader(f"Booking {b['booking_id']}")
        left, right = st.columns(2)
        left.write(f"**{b['customer_name']}**, {b['customer_phone']}")
        left.write(f"Room {b['room_number']}: {category(b)}, {ac_label(b)}")
        left.write(f"{b['check_in']:%d %b %Y} to {b['check_out']:%d %b %Y}, {b['guests']} guest(s)")
        right.metric("Total", rupees(b["total"]))
        right.write(f"{rupees(b['price_per_night'])} × {b['nights']} night(s). {BOOKING_STATUS[b['status']]}.")


def room_board(rooms):
    """The front-desk key rack: one row per floor, coloured by room status."""
    floors = {}
    for r in rooms:
        floors.setdefault(r["room_number"] // 100, []).append(r)
    html = ""
    for floor, members in sorted(floors.items(), reverse=True):
        tiles = ""
        for r in members:
            bg, fg = STATUS_COLOURS[r["status"]]
            tiles += (f'<div style="background:{bg};color:{fg};border-radius:4px 4px 18px 18px;'
                      f'padding:10px 8px 14px;width:112px;text-align:center">'
                      f'<div style="font:700 1.5rem Georgia,serif">{r["room_number"]}</div>'
                      f'<div style="font-size:.75rem">{category(r)}</div>'
                      f'<div style="font-size:.75rem;font-weight:600">{ROOM_STATUS[r["status"]]}</div></div>')
        html += (f'<div style="display:flex;gap:8px;flex-wrap:wrap;padding:10px 0;'
                 f'border-bottom:3px solid #B9974F">{tiles}</div>')
    st.html(f'<div style="font-family:sans-serif">{html}</div>')


# ---------- guest pages ----------

def book_page():
    st.title("Book a room")
    a, b, c = st.columns(3)
    check_in = a.date_input("Check-in", date.today(), min_value=date.today(),
                            max_value=date.today() + timedelta(days=hotel.MAX_ADVANCE_DAYS))
    check_out = b.date_input("Check-out", check_in + timedelta(days=1),
                             min_value=check_in + timedelta(days=1),
                             max_value=check_in + timedelta(days=hotel.MAX_STAY_NIGHTS))
    guests = c.number_input("Guests", 1, hotel.MAX_OCCUPANCY_LIMIT, 1)

    d, e, f = st.columns(3)
    wanted = d.multiselect("Category", list(CATEGORIES), format_func=lambda k: CATEGORIES[k][0],
                           placeholder="Any category")
    cooling = e.segmented_control("Cooling", ["Any", "AC", "Non-AC"], default="Any")
    max_price = f.number_input("Maximum price per night (₹)", 1, value=None, placeholder="No limit")

    try:
        found = hotel.bookable_rooms(check_in, check_out, guests)
    except HotelError as err:
        st.error(str(err))
        return
    found = [r for r in found
             if (not wanted or r["category"] in wanted)
             and (cooling in (None, "Any") or ac_label(r) == cooling)
             and (max_price is None or r["price_per_night"] <= max_price)]
    if not found:
        st.info("No rooms match. Try other dates, fewer guests or looser filters.")
        return

    nights = (check_out - check_in).days
    st.dataframe(pd.DataFrame([{
        "Room": r["room_number"], "Category": category(r), "Type": ac_label(r),
        "Sleeps": r["max_occupancy"], "Per night (₹)": r["price_per_night"],
        f"{nights} night total (₹)": r["price_per_night"] * nights,
    } for r in found]), hide_index=True, width="stretch")

    by_number = {r["room_number"]: r for r in found}
    with st.form("book"):
        number = st.selectbox("Room", list(by_number), format_func=lambda n:
                              f"{n}: {category(by_number[n])}, {ac_label(by_number[n])}, "
                              f"{rupees(by_number[n]['price_per_night'] * nights)}")
        x, y = st.columns(2)
        name = x.text_input("Your name", max_chars=50)
        phone = y.text_input("Phone number", max_chars=10, help="10 digits, starting with 6, 7, 8 or 9")
        submitted = st.form_submit_button("Confirm booking", type="primary")
    if submitted:
        try:
            booking_id = hotel.create_booking(name, phone, number, guests, check_in, check_out)
        except HotelError as err:
            st.error(str(err))
            return
        st.session_state.new_booking = booking_id
        st.rerun()


def my_bookings_page():
    st.title("My bookings")
    mode = st.segmented_control("Find by", ["Phone number", "Booking ID"], default="Phone number")
    query = st.text_input(mode or "Phone number")
    if not query.strip():
        return
    rows = hotel.bookings(booking_id=query) if mode == "Booking ID" else hotel.bookings(phone=query)
    if not rows:
        st.info("No booking found. Check what you typed.")
        return
    for b in rows:
        bill(b)

    open_ids = [b["booking_id"] for b in rows if b["status"] == "CONFIRMED"]
    if open_ids:
        st.subheader("Cancel a booking")
        with st.form("cancel", clear_on_submit=True):
            booking_id = st.selectbox("Booking", open_ids)
            phone = st.text_input("Phone number on the booking", max_chars=10)
            if st.form_submit_button("Cancel booking"):
                act(lambda: hotel.cancel_booking(booking_id, phone), f"Booking {booking_id} cancelled.")


# ---------- staff pages ----------

def login_page():
    st.title("Staff sign in")
    failures = st.session_state.get("failures", 0)
    if failures >= MAX_LOGIN_ATTEMPTS:
        st.error("Too many failed attempts.")
        return
    with st.form("login"):
        user = st.text_input("Username")
        password = st.text_input("Password", type="password")
        if st.form_submit_button("Sign in", type="primary"):
            if ADMINS.get(user.strip()) == password:
                st.session_state.admin = user.strip()
                st.session_state.failures = 0
                st.rerun()
            st.session_state.failures = failures + 1
            st.error(f"Wrong username or password. Attempts left: {MAX_LOGIN_ATTEMPTS - failures - 1}")


def front_desk_page():
    st.title("Front desk")
    rooms = hotel.rooms()
    active = hotel.bookings(*hotel.ACTIVE)
    counts = [("Rooms", len(rooms))] + [
        (label, sum(r["status"] == key for r in rooms)) for key, label in ROOM_STATUS.items()
    ] + [("Active bookings", len(active))]
    for col, (label, value) in zip(st.columns(len(counts)), counts):
        col.metric(label, value)
    room_board(rooms)

    arrivals, departures, cleaning = st.tabs(["Check in", "Check out", "Housekeeping"])
    with arrivals:
        confirmed = {b["booking_id"]: b for b in active if b["status"] == "CONFIRMED"}
        booking_table(list(confirmed.values()))
        if confirmed:
            pick = st.selectbox("Booking to check in", list(confirmed),
                                format_func=lambda i: f"{i}: {confirmed[i]['customer_name']}")
            start = confirmed[pick]["check_in"]
            allowed = True
            if start > date.today():
                allowed = st.checkbox(f"This stay starts on {start:%d %b %Y}. Check in early.", key=f"early{pick}")
            if st.button("Check in", type="primary", disabled=not allowed):
                act(lambda: hotel.check_in_guest(pick), f"Checked in {confirmed[pick]['customer_name']}.")
    with departures:
        staying = {b["booking_id"]: b for b in active if b["status"] == "CHECKED_IN"}
        booking_table(list(staying.values()))
        if staying:
            pick = st.selectbox("Booking to check out", list(staying),
                                format_func=lambda i: f"{i}: {staying[i]['customer_name']}")
            if st.button("Check out", type="primary"):
                act(lambda: hotel.check_out_guest(pick),
                    lambda total: f"Checked out {staying[pick]['customer_name']}. Amount billed: {rupees(total)}")
    with cleaning:
        status = {r["room_number"]: r["status"] for r in rooms}
        number = st.selectbox("Room", list(status),
                              format_func=lambda n: f"{n} ({ROOM_STATUS[status[n]]})")
        if number is None:
            return
        options = {
            "AVAILABLE": [("Send to maintenance", hotel.start_maintenance)],
            "OCCUPIED": [("Mark for cleaning", hotel.mark_cleaning)],
            "UNDER_CLEANING": [("Cleaning done", hotel.finish_cleaning),
                               ("Send to maintenance", hotel.start_maintenance)],
            "UNDER_MAINTENANCE": [("Maintenance done", hotel.finish_maintenance)],
        }[status[number]]
        for col, (label, fn) in zip(st.columns(4), options):
            if col.button(label):
                act(lambda: fn(number), f"Room {number} updated.")


def room_fields(key, room=None):
    """Inputs shared by the add and edit tabs."""
    keys = list(CATEGORIES)
    cat = st.selectbox("Category", keys, index=keys.index(room["category"]) if room else 0,
                       format_func=lambda k: CATEGORIES[k][0], key=f"{key}cat")
    offers_non_ac = CATEGORIES[cat][2] is not None
    ac = st.checkbox("Air conditioned", value=bool(room["is_ac"]) if room else True,
                     key=f"{key}ac{cat}", disabled=not offers_non_ac) or not offers_non_ac
    occupancy = st.number_input("Maximum occupancy", 1, hotel.MAX_OCCUPANCY_LIMIT,
                                room["max_occupancy"] if room else 2, key=f"{key}occ")
    suggested = CATEGORIES[cat][1 if ac else 2]
    price = st.number_input("Price per night (₹)", 1, 1_000_000,
                            room["price_per_night"] if room else suggested,
                            key=f"{key}price" if room else f"{key}price{cat}{ac}")
    return cat, ac, occupancy, price


def rooms_page():
    st.title("Rooms")
    rooms = hotel.rooms()
    view, add, edit = st.tabs(["All rooms", "Add room", "Edit or remove"])
    with view:
        a, b, c = st.columns(3)
        cats = a.multiselect("Category", list(CATEGORIES), format_func=lambda k: CATEGORIES[k][0])
        statuses = b.multiselect("Status", list(ROOM_STATUS), format_func=ROOM_STATUS.get)
        cooling = c.segmented_control("Cooling", ["Any", "AC", "Non-AC"], default="Any")
        st.dataframe(pd.DataFrame([{
            "Room": r["room_number"], "Category": category(r), "Type": ac_label(r),
            "Sleeps": r["max_occupancy"], "Per night (₹)": r["price_per_night"],
            "Status": ROOM_STATUS[r["status"]],
        } for r in rooms
            if (not cats or r["category"] in cats) and (not statuses or r["status"] in statuses)
            and (cooling in (None, "Any") or ac_label(r) == cooling)]), hide_index=True, width="stretch")
    with add:
        number = st.number_input("Room number", 1, 99999, value=None)
        spec = room_fields("add")
        if st.button("Add room", type="primary", disabled=number is None):
            act(lambda: hotel.add_room(number, *spec), f"Room {number} added.")
    with edit:
        by_number = {r["room_number"]: r for r in rooms}
        number = st.selectbox("Room to edit", list(by_number))
        if number is None:
            return
        active = [b for b in hotel.bookings(*hotel.ACTIVE) if b["room_number"] == number]
        if active:
            st.write("Active bookings for this room")
            booking_table(active)
        spec = room_fields(f"edit{number}", by_number[number])
        if st.button("Save changes", type="primary"):
            act(lambda: hotel.update_room(number, *spec), f"Room {number} updated.")
        st.divider()
        sure = st.checkbox(f"Yes, remove room {number}", key=f"sure{number}")
        if st.button("Remove room", disabled=not sure):
            act(lambda: hotel.remove_room(number), f"Room {number} removed.")


def bookings_page():
    st.title("Bookings")
    everything = hotel.bookings()
    st.metric("Revenue from completed stays",
              rupees(sum(b["total"] for b in everything if b["status"] == "COMPLETED")))
    search = st.text_input("Search by booking ID")
    if search.strip():
        match = [b for b in everything if b["booking_id"].upper() == search.strip().upper()]
        if match:
            bill(match[0])
        else:
            st.info("No booking with that ID.")
    groups = [("Current", hotel.ACTIVE), ("Completed", ("COMPLETED",)), ("Cancelled", ("CANCELLED",))]
    for tab, (_, statuses) in zip(st.tabs([g[0] for g in groups]), groups):
        with tab:
            booking_table([b for b in everything if b["status"] in statuses])
    confirmed = [b["booking_id"] for b in everything if b["status"] == "CONFIRMED"]
    if confirmed:
        st.subheader("Cancel a booking")
        pick = st.selectbox("Confirmed booking", confirmed)
        sure = st.checkbox(f"Yes, cancel {pick}", key=f"cancel{pick}")
        if st.button("Cancel booking", disabled=not sure):
            act(lambda: hotel.cancel_booking(pick), f"Booking {pick} cancelled.")


# ---------- navigation ----------

def main():
    try:
        hotel.init_db()
    except HotelError as e:
        st.error(str(e))
        st.write("Check that MySQL is running, the `hotel_db` database exists, and "
                 "`DB_USER` / `DB_PASSWORD` match your MySQL login.")
        st.stop()

    pages = {"Guests": [st.Page(book_page, title="Book a room", default=True),
                        st.Page(my_bookings_page, title="My bookings")]}
    if "admin" in st.session_state:
        pages["Staff"] = [st.Page(front_desk_page, title="Front desk"),
                          st.Page(rooms_page, title="Rooms"),
                          st.Page(bookings_page, title="Bookings")]
    else:
        pages["Staff"] = [st.Page(login_page, title="Staff sign in")]
    current = st.navigation(pages)

    st.sidebar.markdown(f"## {HOTEL_NAME}")
    if "admin" in st.session_state:
        st.sidebar.caption(f"Signed in as {st.session_state.admin}")
        if st.sidebar.button("Sign out"):
            del st.session_state.admin
            st.rerun()

    if "flash" in st.session_state:
        st.success(st.session_state.pop("flash"))
    if "new_booking" in st.session_state:
        booking_id = st.session_state.pop("new_booking")
        st.success(f"Booking confirmed. Your booking ID is {booking_id}.")
        bill(hotel.bookings(booking_id=booking_id)[0])

    try:
        current.run()
    except HotelError as e:
        st.error(str(e))


main()
