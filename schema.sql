CREATE DATABASE IF NOT EXISTS hotel_db;
USE hotel_db;

CREATE TABLE IF NOT EXISTS rooms (
    room_number      INT PRIMARY KEY,
    category         VARCHAR(20) NOT NULL,
    is_ac            BOOLEAN     NOT NULL,
    max_occupancy    INT         NOT NULL,
    price_per_night  INT         NOT NULL,
    status           VARCHAR(20) NOT NULL,
    is_active        BOOLEAN     NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS bookings (
    booking_id       VARCHAR(10) PRIMARY KEY,
    customer_name    VARCHAR(50) NOT NULL,
    customer_phone   VARCHAR(10) NOT NULL,
    room_number      INT         NOT NULL,
    guests           INT         NOT NULL,
    check_in         DATE        NOT NULL,
    check_out        DATE        NOT NULL,
    price_per_night  INT         NOT NULL,
    status           VARCHAR(20) NOT NULL,
    FOREIGN KEY (room_number) REFERENCES rooms(room_number)
);
