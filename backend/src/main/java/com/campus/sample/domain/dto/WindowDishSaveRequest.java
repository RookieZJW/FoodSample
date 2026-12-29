package com.campus.sample.domain.dto;

import lombok.Data;
import java.util.List;

@Data
public class WindowDishSaveRequest {
    private Long windowId;
    private String mealType;
    private List<Long> dishIds;
}
