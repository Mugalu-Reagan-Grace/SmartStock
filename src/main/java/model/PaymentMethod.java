package model;

/** Payment methods available at the cashier checkout screen. */
public enum PaymentMethod {
    CASH("Cash"),
    MOBILE_MONEY("Mobile money"),
    CARD("Card"),
    BANK_TRANSFER("Bank transfer");

    private final String displayName;

    PaymentMethod(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
