package com.campus.sample.config;

import com.campus.sample.job.ExpiryScanJob;
import com.campus.sample.job.MissingSampleJob;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QuartzConfig {
    @Bean
    public JobDetail missingSampleJobDetail() {
        return JobBuilder.newJob(MissingSampleJob.class)
                .withIdentity("missingSampleJob", "compliance").storeDurably().build();
    }

    @Bean
    public Trigger missingSampleTrigger(JobDetail missingSampleJobDetail) {
        return TriggerBuilder.newTrigger().forJob(missingSampleJobDetail)
                .withIdentity("missingSampleTrigger", "compliance")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule().withIntervalInMinutes(10).repeatForever())
                .startNow().build();
    }

    @Bean
    public JobDetail expiryScanJobDetail() {
        return JobBuilder.newJob(ExpiryScanJob.class)
                .withIdentity("expiryScanJob", "compliance").storeDurably().build();
    }

    @Bean
    public Trigger expiryScanTrigger(JobDetail expiryScanJobDetail) {
        return TriggerBuilder.newTrigger().forJob(expiryScanJobDetail)
                .withIdentity("expiryScanTrigger", "compliance")
                .withSchedule(SimpleScheduleBuilder.simpleSchedule().withIntervalInMinutes(5).repeatForever())
                .startNow().build();
    }
}
