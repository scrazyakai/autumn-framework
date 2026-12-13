package com.recursion.aop.around;

import com.recursion.annotation.Autowired;
import com.recursion.annotation.Component;

@Component
public class OtherBean {

    public OriginBean origin;

    public OtherBean(@Autowired OriginBean origin) {
        this.origin = origin;
    }
}
