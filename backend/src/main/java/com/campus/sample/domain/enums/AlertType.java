package com.campus.sample.domain.enums;

public enum AlertType {
    MISSING_SAMPLE("缺留"),
    OVER_TEMP("超温"),
    EXPIRED_UNDESTROYED("超期未销毁"),
    LOW_WEIGHT("留样量不足");

    private final String label;

    AlertType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
