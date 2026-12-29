package com.campus.sample.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.sample.domain.entity.SampleRecord;
import com.campus.sample.mapper.SampleRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 到期留样扫描：把已超过 48 小时保存期限、仍在柜的留样置为 EXPIRED，并生成「到期未销毁」告警。
 * <p>定时任务 {@code ExpiryScanJob} 每 5 分钟调用一次；应用启动完成时也会立即执行一次，
 * 避免重启后演示库里的超期留样要等首个调度周期才变为 EXPIRED。</p>
 */
@Service
@RequiredArgsConstructor
public class ExpiryScanService {
    private final SampleRecordMapper sampleMapper;
    private final AlertService alertService;

    /** @return 本次从 IN_CABINET 置为 EXPIRED 的留样数量 */
    public int scan() {
        LocalDateTime now = LocalDateTime.now();
        List<SampleRecord> expired = sampleMapper.selectList(Wrappers.<SampleRecord>lambdaQuery()
                .eq(SampleRecord::getStatus, "IN_CABINET")
                .lt(SampleRecord::getExpireAt, now));
        for (SampleRecord r : expired) {
            r.setStatus("EXPIRED");
            r.setUpdatedAt(now);
            sampleMapper.updateById(r);
            alertService.createIfAbsent("EXPIRED_UNDESTROYED", "WARN", r.getCanteenId(),
                    r.getCabinetId(), r.getSampleCode(), "到期留样未销毁：" + r.getDishName(),
                    "留样码 " + r.getSampleCode() + "（" + r.getDishName() + "）于 "
                            + r.getExpireAt() + " 达到 48 小时保存期限，请及时双人复核销毁");
        }
        return expired.size();
    }
}
