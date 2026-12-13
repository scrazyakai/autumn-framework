package com.recursion.aop.before;

import com.recursion.annotation.Component;
import com.recursion.aop.BeforeInvocationHandlerAdapter;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

@Component
public class LogInvocationHandler extends BeforeInvocationHandlerAdapter {

    public final List<String> logs = new ArrayList<>();

    @Override
    public void before(Object proxy, Method method, Object[] args) {
        logs.add("before:" + method.getName());
    }
}
