package com.campus.sample.domain.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class SampleExportRow {
    @ExcelProperty("留样码")
    private String sampleCode;
    @ExcelProperty("餐次日期")
    private String mealDate;
    @ExcelProperty("餐次")
    private String mealType;
    @ExcelProperty("菜品名称")
    private String dishName;
    @ExcelProperty("留样量(g)")
    private String weightG;
    @ExcelProperty("留样人")
    private String sampleByName;
    @ExcelProperty("留样时间")
    private LocalDateTime sampleAt;
    @ExcelProperty("应销毁时间")
    private LocalDateTime expireAt;
    @ExcelProperty("状态")
    private String status;
    @ExcelProperty("是否补录")
    private String supplement;
    @ExcelProperty("销毁确认人")
    private String destroyByName;
    @ExcelProperty("销毁时间")
    private LocalDateTime destroyAt;
}
