/** Checked exception used for every business-rule violation in the hotel. */
public class HotelException extends Exception {
    private static final long serialVersionUID = 1L;

    public HotelException(String message) {
        super(message);
    }
}