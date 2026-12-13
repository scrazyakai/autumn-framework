package com.recursion.aop.after;

import com.recursion.annotation.Around;
import com.recursion.annotation.Component;

@Component
@Around("politeAfterInvocationHandler")
public class GreetingBean {

    public String hello(String name) {
        return "Hello, " + name + ".";
    }

    public int count() {
        return 42;
    }
}
