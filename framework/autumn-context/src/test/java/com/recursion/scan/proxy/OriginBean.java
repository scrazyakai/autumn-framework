package com.recursion.scan.proxy;

import com.recursion.annotation.Component;
import com.recursion.annotation.Value;
import jakarta.annotation.PostConstruct;

@Component
public class OriginBean {

    @Value("${app.version}")
    public String version;

    public String name;

    public boolean initialized;

    @Value("${app.name}")
    public void setName(String name) {
        this.name = name;
    }

    @PostConstruct
    public void init() {
        this.initialized = true;
    }

    public String getVersion() {
        return this.version;
    }

    public String getName() {
        return this.name;
    }

    public boolean isInitialized() {
        return this.initialized;
    }
}
