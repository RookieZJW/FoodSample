package com.campus.sample.service;

import com.alibaba.excel.EasyExcel;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.domain.entity.SampleRecord;
import com.campus.sample.domain.enums.SampleStatus;
import com.campus.sample.domain.vo.SampleExportRow;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportService {
    private final SampleService sampleService;

    public void exportSamples(HttpServletResponse response, LocalDate date, String mealType) throws Exception {
        SecurityUtils.requireAnyRole("ADMIN", "INSPECTOR");
        List<SampleRecord> records = sampleService.list(date, mealType, null, null);
        List<SampleExportRow> rows = records.stream().map(r -> {
            SampleExportRow row = new SampleExportRow();
            row.setSampleCode(r.getSampleCode());
            row.setMealDate(r.getMealDate().toString());
            row.setMealType(r.getMealType());
            row.setDishName(r.getDishName());
            row.setWeightG(r.getWeightG().toPlainString());
            row.setSampleByName(r.getSampleByName());
            row.setSampleAt(r.getSampleAt());
            row.setExpireAt(r.getExpireAt());
            try {
                row.setStatus(SampleStatus.valueOf(r.getStatus()).getLabel());
            } catch (Exception e) {
                row.setStatus(r.getStatus());
            }
            row.setSupplement(Integer.valueOf(1).equals(r.getIsSupplement()) ? "是" : "否");
            row.setDestroyByName(r.getDestroyByName());
            row.setDestroyAt(r.getDestroyAt());
            return row;
        }).toList();

        String filename = "食品留样台账_" + LocalDateTime.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment;filename*=UTF-8''"
                + URLEncoder.encode(filename, StandardCharsets.UTF_8));
        EasyExcel.write(response.getOutputStream(), SampleExportRow.class).sheet("留样台账").doWrite(rows);
    }
}
