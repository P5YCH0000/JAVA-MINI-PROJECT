import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

/** All console input goes through here so validation lives in one place. */
public final class InputHelper {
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