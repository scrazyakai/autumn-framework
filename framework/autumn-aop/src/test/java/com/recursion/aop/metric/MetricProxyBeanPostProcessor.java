package com.recursion.aop.metric;

import com.recursion.annotation.Component;
import com.recursion.aop.AnnotationProxyBeanPostProcessor;

@Component
public class MetricProxyBeanPostProcessor extends AnnotationProxyBeanPostProcessor<Metric> {
}
