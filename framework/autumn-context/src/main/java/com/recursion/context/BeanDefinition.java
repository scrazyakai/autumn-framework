package com.recursion.context;

import com.recursion.exception.BeanCreationException;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;

public class BeanDefinition implements Comparable<BeanDefinition> {
    // 全局唯一的Bean Name:
    private final String name;
    // Bean的声明类型:
    private final Class<?> beanClass;
    // Bean的实例:
    private Object instance = null;
    // 构造方法/null:
    private final Constructor<?> constructor;
    // 工厂方法名称/null:
    private final String factoryName;
    // 工厂方法/null:
    private final Method factoryMethod;
    // Bean的顺序:
    private final int order;
    // 是否标识@Primary:
    private final boolean primary;

    private String initMethodName;
    private String destroyMethodName;

    private Method initMethod;
    private Method destroyMethod;

    public BeanDefinition(String name, Class<?> beanClass, Constructor<?> constructor, int order, boolean primary, String initMethodName,
                          String destroyMethodName, Method initMethod, Method destroyMethod) {
        this.name = name;
        this.beanClass = beanClass;
        this.constructor = constructor;
        this.factoryName = null;
        this.factoryMethod = null;
        this.order = order;
        this.primary = primary;
        constructor.setAccessible(true);
        setInitAndDestroyMethod(initMethodName, destroyMethodName, initMethod, destroyMethod);
    }



    public BeanDefinition(String name, Class<?> beanClass, String factoryName, Method factoryMethod, int order, boolean primary, String initMethodName,
                          String destroyMethodName, Method initMethod, Method destroyMethod) {
        this.name = name;
        this.beanClass = beanClass;
        this.constructor = null;
        this.factoryName = factoryName;
        this.factoryMethod = factoryMethod;
        this.order = order;
        this.primary = primary;
        factoryMethod.setAccessible(true);
        setInitAndDestroyMethod(initMethodName, destroyMethodName, initMethod, destroyMethod);
    }
    private void setInitAndDestroyMethod(String initMethodName, String destroyMethodName, Method initMethod, Method destroyMethod) {
        this.initMethodName = initMethodName;
        this.destroyMethodName = destroyMethodName;
        if(initMethod != null){
            initMethod.setAccessible(true);
        }
        if(destroyMethod != null){
            destroyMethod.setAccessible(true);
        }
        this.initMethod = initMethod;
        this.destroyMethod = destroyMethod;

    }

    @Override
    public int compareTo(@Nonnull BeanDefinition beanDefinition) {
        int cmp = Integer.compare(this.order,beanDefinition.order);
        if(cmp != 0){
            return cmp;
        }
        return this.name.compareTo(beanDefinition.name);
    }
    public Object getRequiredInstance(){
        if (this.instance == null) {
            throw new BeanCreationException(String.format("Instance of bean with name '%s' and type '%s' is not instantiated during current stage.",
                    this.getName(), this.getBeanClass().getName()));
        }
        return this.instance;
    }
    public void setInstance(Object instance){
        if (!this.beanClass.isAssignableFrom(instance.getClass())) {
            throw new BeanCreationException(String.format("Instance '%s' of Bean '%s' is not the expected type: %s", instance, instance.getClass().getName(),
                    this.beanClass.getName()));
        }
        this.instance = instance;
    }
    @Override
    public String toString() {
        return "BeanDefinition [name=" + name + ", beanClass=" + beanClass.getName() + ", factory=" + getCreateDetail() + ", init-method="
                + (initMethod == null ? "null" : initMethod.getName()) + ", destroy-method=" + (destroyMethod == null ? "null" : destroyMethod.getName())
                + ", primary=" + primary + ", instance=" + instance + "]";
    }

    private String getCreateDetail() {
        if (this.factoryMethod != null) {
            String params = String.join(", ", Arrays.stream(this.factoryMethod.getParameterTypes()).map(t -> t.getSimpleName()).toArray(String[]::new));
            return this.factoryMethod.getDeclaringClass().getSimpleName() + "." + this.factoryMethod.getName() + "(" + params + ")";
        }
        return null;
    }

    public String getName() {
        return name;
    }

    public Class<?> getBeanClass() {
        return beanClass;
    }
    @Nullable
    public Object getInstance() {
        return instance;
    }
    @Nullable
    public Constructor<?> getConstructor() {
        return constructor;
    }
    @Nullable
    public String getFactoryName() {
        return factoryName;
    }
    @Nullable
    public Method getFactoryMethod() {
        return factoryMethod;
    }

    public int getOrder() {
        return order;
    }

    public boolean isPrimary() {
        return primary;
    }
    @Nullable
    public String getInitMethodName() {
        return initMethodName;
    }
    @Nullable
    public String getDestroyMethodName() {
        return destroyMethodName;
    }
    @Nullable
    public Method getInitMethod() {
        return initMethod;
    }
    @Nullable
    public Method getDestroyMethod() {
        return destroyMethod;
    }
}
