package com.recursion.aop.metric;

import com.recursion.annotation.Component;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

@Component
public class MetricInvocationHandler implements InvocationHandler {

    public final List<String> invokedMethods = new ArrayList<>();

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        invokedMethods.add(method.getName());
        return method.invoke(proxy, args);
    }
}
