package com.campus.sample.job;

import com.campus.sample.service.ExpiryScanService;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 到期留样扫描定时任务（每 5 分钟）。逻辑见 {@link ExpiryScanService}。
 */
public class ExpiryScanJob implements Job {
    @Autowired private ExpiryScanService expiryScanService;

    @Override
    public void execute(JobExecutionContext context) {
        expiryScanService.scan();
    }
}
