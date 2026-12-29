package com.campus.sample.domain.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.time.LocalDate;
import java.util.List;

@Data
public class RecipeSaveRequest {
    @NotNull(message = "餐厅不能为空")
    private Long canteenId;
    @NotNull(message = "窗口不能为空")
    private Long windowId;
    @NotNull(message = "日期不能为空")
    private LocalDate recipeDate;
    @NotBlank(message = "餐次不能为空")
    private String mealType;
    @NotNull(message = "菜品清单不能为空")
    private List<Long> dishIds;
}
