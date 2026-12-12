package com.recursion.scan.proxy;

import com.recursion.annotation.Autowired;
import com.recursion.annotation.Component;

@Component
public class InjectProxyOnConstructorBean {

    public final OriginBean injected;

    public InjectProxyOnConstructorBean(@Autowired OriginBean injected) {
        this.injected = injected;
    }
}
