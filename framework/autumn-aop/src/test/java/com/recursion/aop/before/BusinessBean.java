package com.recursion.aop.before;

import com.recursion.annotation.Around;
import com.recursion.annotation.Autowired;
import com.recursion.annotation.Component;

@Component
@Around("logInvocationHandler")
public class BusinessBean {

    @Autowired
    public LogInvocationHandler logHandler;

    public String doWork(String task) {
        logHandler.logs.add("exec:" + task);
        return "done:" + task;
    }
}
