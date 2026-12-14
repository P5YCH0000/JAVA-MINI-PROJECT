import java.util.NoSuchElementException;

public class HotelManagementSystem {
    public static void main(String[] args) {
        Hotel hotel;
        try {
            hotel = new Hotel("Grand Palace Hotel");
        } catch (HotelException e) {
            System.out.println("Could not start the system: " + e.getMessage());
            System.out.println("Check that MySQL is running, the hotel_db schema exists, the login in HotelDAO.java");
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
