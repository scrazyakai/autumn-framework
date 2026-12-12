package com.recursion.scan.proxy;

public class SecondProxyBean extends OriginBean {

    final OriginBean target;

    public SecondProxyBean(OriginBean target) {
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
