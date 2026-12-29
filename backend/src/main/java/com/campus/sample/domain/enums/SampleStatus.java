package com.campus.sample.domain.enums;

public enum SampleStatus {
    IN_CABINET("在柜保存"),
    PENDING_SUPPLEMENT("补录待审批"),
    DESTROYED("已销毁"),
    EXPIRED("超期未销毁"),
    REJECTED("补录驳回");

    private final String label;

    SampleStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
