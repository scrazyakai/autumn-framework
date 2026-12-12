package com.recursion.context;

import com.recursion.io.PropertyResolver;
import com.recursion.scan.proxy.InjectProxyOnConstructorBean;
import com.recursion.scan.proxy.InjectProxyOnPropertyBean;
import com.recursion.scan.proxy.OriginBean;
import com.recursion.scan.proxy.ScanProxyApplication;
import com.recursion.scan.proxy.SecondProxyBean;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class BeanPostProcessorProxyTest {

    @Test
    public void testDoubleProxy() {
        var props = new Properties();
        props.setProperty("app.name", "Autumn");
        props.setProperty("app.version", "1.0.0");
        var propertyResolver = new PropertyResolver(props);

        var ctx = new AnnotationConfigApplicationContext(propertyResolver, ScanProxyApplication.class);

        // 1. 容器中对外暴露的 OriginBean 应为最外层的 SecondProxyBean:
        OriginBean proxy = ctx.findBean(OriginBean.class);
        assertNotNull(proxy);
        assertSame(SecondProxyBean.class, proxy.getClass());

        // 2. 属性和 @PostConstruct 注入/执行在原始 OriginBean 上，代理对象自身字段为 null / false:
        assertNull(proxy.name);
        assertNull(proxy.version);
        assertFalse(proxy.initialized);

        // 3. 通过代理方法委托，可以读到原始 OriginBean 注入后的值和初始化状态:
        assertEquals("Autumn", proxy.getName());
        assertEquals("1.0.0", proxy.getVersion());
        assertTrue(proxy.isInitialized());

        // 4. 强依赖（构造器注入）与弱依赖（字段注入）拿到的都应是同一个 SecondProxyBean 实例:
        InjectProxyOnConstructorBean injectOnConstructor = ctx.findBean(InjectProxyOnConstructorBean.class);
        InjectProxyOnPropertyBean injectOnProperty = ctx.findBean(InjectProxyOnPropertyBean.class);
        assertNotNull(injectOnConstructor);
        assertNotNull(injectOnProperty);
        assertSame(proxy, injectOnConstructor.injected);
        assertSame(proxy, injectOnProperty.injected);
    }
}
