package com.recursion.scan.proxy;

public class FirstProxyBean extends OriginBean {

    final OriginBean target;

    public FirstProxyBean(OriginBean target) {
        this.target = target;
    }

    @Override
    public void setName(String name) {
        target.setName(name);
    }

    @Override
    public String getName() {
        return target.getName();
    }

    @Override
    public String getVersion() {
        return target.getVersion();
    }

    @Override
    public boolean isInitialized() {
        return target.isInitialized();
    }
}
