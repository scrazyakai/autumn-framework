package com.recursion.aop.after;

import com.recursion.annotation.Component;
import com.recursion.aop.AfterInvocationHandlerAdapter;

import java.lang.reflect.Method;

@Component
public class PoliteAfterInvocationHandler extends AfterInvocationHandlerAdapter {

    @Override
    public Object after(Object proxy, Object returnValue, Method method, Object[] args) {
        if (returnValue instanceof String s && s.endsWith(".")) {
            return s.substring(0, s.length() - 1) + "!";
        }
        return returnValue;
    }
}
