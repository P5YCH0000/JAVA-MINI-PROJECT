public class Customer {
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