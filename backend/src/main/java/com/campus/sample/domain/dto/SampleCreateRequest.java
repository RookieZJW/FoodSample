package com.campus.sample.domain.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class SampleCreateRequest {
    @NotNull(message = "菜品不能为空")
    private Long dishId;
    @NotBlank(message = "餐次不能为空")
    private String mealType;
    private LocalDate mealDate;
    @NotNull(message = "留样重量不能为空")
    @Positive(message = "留样重量须大于0")
    private BigDecimal weightG;
    @NotNull(message = "留样柜不能为空")
    private Long cabinetId;
    @NotNull(message = "格位不能为空")
    private Long slotId;
    private String photoBase64;
    private Integer isSupplement = 0;
    private String supplementReason;
    private String remark;
}
