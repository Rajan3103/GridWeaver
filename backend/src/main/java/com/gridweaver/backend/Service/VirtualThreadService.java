package com.gridweaver.backend.Service;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VirtualThreadService {
@Bean(destroyMethod="close")
public ExecutorService executor(){
    return Executors.newVirtualThreadPerTaskExecutor();
}
}
