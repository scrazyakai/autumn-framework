package com.recursion.context;

/**
 * @author AKai
 */
public interface BeanPostProcessor {
    // Bean 实例化后、初始化前调用（本章用它生成代理并替换 Bean）
    default Object postProcessBeforeInitialization(Object bean, String beanName) {
        return bean;
    }

    // Bean 初始化后调用（留给后续扩展或自定义后处理）
    default Object postProcessAfterInitialization(Object bean, String beanName) {
        return bean;
    }

    // 注入依赖前调用：如果之前替换了 Bean，这里负责把藏起来的原始 Bean 交出来
    default Object postProcessOnSetProperty(Object bean, String beanName) {
        return bean;
    }
}
