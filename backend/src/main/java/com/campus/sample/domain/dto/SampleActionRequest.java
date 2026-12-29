package com.campus.sample.domain.dto;
import lombok.Data;
@Data
public class SampleActionRequest {
    private String reason;
    private String note;
    private Boolean approved;
    private String photoBase64;
}
