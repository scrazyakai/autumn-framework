package com.recursion.aop.after;

import com.recursion.annotation.Bean;
import com.recursion.annotation.ComponentScan;
import com.recursion.annotation.Configuration;
import com.recursion.aop.AroundProxyBeanPostProcessor;

@Configuration
@ComponentScan
public class AfterApplication {

    @Bean
    AroundProxyBeanPostProcessor createAroundProxyBeanPostProcessor() {
        return new AroundProxyBeanPostProcessor();
    }
}
