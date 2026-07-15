package com.study.futureschole.common.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean("enrollmentEventExecutor")
    public Executor enrollmentEventExecutor() {
        int cpuCount = Runtime.getRuntime().availableProcessors();

        // I/O 바운드(DB 조회/커밋 대기) 기준 계산
        int corePoolSize = cpuCount * 2;
        int maxPoolSize = cpuCount * 4;

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("enrollment-event-");
        executor.initialize();
        return executor;
    }
}
