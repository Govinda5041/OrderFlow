package dev.orderflow.domain;

public enum Stage {
    SUBMITTED, RESERVED, SOLD_OUT, PAID, DECLINED, CANCELLED;

    public boolean allows(Stage next) {
        return switch (this) {
            case SUBMITTED -> next == RESERVED || next == SOLD_OUT;
            case RESERVED -> next == PAID || next == DECLINED;
            case DECLINED -> next == CANCELLED;
            case PAID, SOLD_OUT, CANCELLED -> false;
        };
    }

    public boolean terminal() {
        return this == PAID || this == SOLD_OUT || this == CANCELLED;
    }
}
