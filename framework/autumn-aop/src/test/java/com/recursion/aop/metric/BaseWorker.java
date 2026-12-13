package com.recursion.aop.metric;

import com.recursion.annotation.Component;

@Component
@Metric("metricInvocationHandler")
public class BaseWorker {

    public String compute(int n) {
        return "result:" + (n * 2);
    }
}
