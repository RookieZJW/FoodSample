package com.campus.sample.domain.vo;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ExpectationVO {
    private Long recipeId;
    private Long canteenId;
    private Long windowId;
    private String windowName;
    private Long dishId;
    private String dishName;
    private String category;
    private Integer highRisk;
    private String mealType;
    private LocalDate mealDate;
    private boolean sampled;
    private String sampleCode;
    private LocalDateTime sampleAt;
    private BigDecimal weightG;
    private String status;
    private String photoUrl;
}
