package com.recursion.scan.proxy;

import com.recursion.annotation.Autowired;
import com.recursion.annotation.Component;

@Component
public class InjectProxyOnPropertyBean {

    @Autowired
    public OriginBean injected;
}
