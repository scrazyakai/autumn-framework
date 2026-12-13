package com.recursion.aop.before;

import com.recursion.annotation.Bean;
import com.recursion.annotation.ComponentScan;
import com.recursion.annotation.Configuration;
import com.recursion.aop.AroundProxyBeanPostProcessor;

@Configuration
@ComponentScan
public class BeforeApplication {

    @Bean
    AroundProxyBeanPostProcessor createAroundProxyBeanPostProcessor() {
        return new AroundProxyBeanPostProcessor();
    }
}
