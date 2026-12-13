package com.recursion.aop;

import com.recursion.annotation.Around;
import com.recursion.aop.after.AfterApplication;
import com.recursion.aop.after.GreetingBean;
import com.recursion.aop.around.AroundApplication;
import com.recursion.aop.around.OriginBean;
import com.recursion.aop.around.OtherBean;
import com.recursion.aop.before.BeforeApplication;
import com.recursion.aop.before.BusinessBean;
import com.recursion.aop.before.LogInvocationHandler;
import com.recursion.aop.metric.BaseWorker;
import com.recursion.aop.metric.MetricApplication;
import com.recursion.aop.metric.MetricInvocationHandler;
import com.recursion.context.AnnotationConfigApplicationContext;
import com.recursion.exception.AopConfigException;
import com.recursion.io.PropertyResolver;
import org.junit.jupiter.api.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration and unit tests for {@link AroundProxyBeanPostProcessor},
 * {@link AnnotationProxyBeanPostProcessor}, {@link BeforeInvocationHandlerAdapter},
 * and {@link AfterInvocationHandlerAdapter}.
 */
public class AopProxyTest {

    @Test
    public void testAroundProxy() {
        var props = new Properties();
        props.setProperty("customer.name", "Autumn");
        var propertyResolver = new PropertyResolver(props);

        try (var ctx = new AnnotationConfigApplicationContext(propertyResolver, AroundApplication.class)) {
            OriginBean proxy = ctx.getBean(OriginBean.class);
            assertNotNull(proxy);
            // 代理对象不是 OriginBean 本身，而是其 ByteBuddy 子类:
            assertNotSame(OriginBean.class, proxy.getClass());
            assertTrue(OriginBean.class.isAssignableFrom(proxy.getClass()));

            // 属性注入发生在原始 Bean 上，代理对象自身字段为 null:
            assertNull(proxy.name);

            // 带 @Polite 的方法被增强，不带 @Polite 的方法保持原样:
            assertEquals("Hello, Autumn!", proxy.hello());
            assertEquals("Morning, Autumn.", proxy.morning());

            // 其他 Bean 注入的也是同一个代理实例:
            OtherBean other = ctx.getBean(OtherBean.class);
            assertNotNull(other);
            assertSame(proxy, other.origin);
        }
    }

    @Test
    public void testBeforeInvocationHandlerAdapter() {
        var propertyResolver = new PropertyResolver(new Properties());

        try (var ctx = new AnnotationConfigApplicationContext(propertyResolver, BeforeApplication.class)) {
            BusinessBean proxy = ctx.getBean(BusinessBean.class);
            LogInvocationHandler logHandler = ctx.getBean(LogInvocationHandler.class);

            assertNotSame(BusinessBean.class, proxy.getClass());
            assertEquals("done:build", proxy.doWork("build"));
            // before() 应先于目标方法执行:
            assertEquals(List.of("before:doWork", "exec:build"), logHandler.logs);
        }
    }

    @Test
    public void testAfterInvocationHandlerAdapter() {
        var propertyResolver = new PropertyResolver(new Properties());

        try (var ctx = new AnnotationConfigApplicationContext(propertyResolver, AfterApplication.class)) {
            GreetingBean proxy = ctx.getBean(GreetingBean.class);

            assertNotSame(GreetingBean.class, proxy.getClass());
            // after() 修改了以 '.' 结尾的 String 返回值:
            assertEquals("Hello, World!", proxy.hello("World"));
            // 非 String 返回值保持不变:
            assertEquals(42, proxy.count());
        }
    }

    @Test
    public void testCustomAnnotationProxyBeanPostProcessor() {
        var propertyResolver = new PropertyResolver(new Properties());

        try (var ctx = new AnnotationConfigApplicationContext(propertyResolver, MetricApplication.class)) {
            BaseWorker worker = ctx.getBean(BaseWorker.class);
            MetricInvocationHandler handler = ctx.getBean(MetricInvocationHandler.class);

            assertNotSame(BaseWorker.class, worker.getClass());
            assertEquals("result:10", worker.compute(5));
            assertEquals(List.of("compute"), handler.invokedMethods);
        }
    }

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface NoValueAnnotation {
    }

    @NoValueAnnotation
    static class BeanWithNoValueAnnotation {
    }

    static class NoValueProxyBeanPostProcessor extends AnnotationProxyBeanPostProcessor<NoValueAnnotation> {
    }

    @SuppressWarnings("rawtypes")
    static class RawProxyBeanPostProcessor extends AnnotationProxyBeanPostProcessor {
    }

    @Around("missingHandler")
    static class MissingHandlerBean {
    }

    @Around("otherBean")
    static class NotAHandlerBean {
    }

    @Test
    public void testAopConfigExceptionsAndGenericValidation() {
        // 1. 继承 AnnotationProxyBeanPostProcessor 但未指定泛型参数时抛出 IllegalArgumentException:
        assertThrows(IllegalArgumentException.class, RawProxyBeanPostProcessor::new);

        // 2. 自定义注解缺少 value() 方法时抛出 AopConfigException:
        var noValueProcessor = new NoValueProxyBeanPostProcessor();
        assertThrows(AopConfigException.class, () ->
                noValueProcessor.postProcessBeforeInitialization(new BeanWithNoValueAnnotation(), "noValueBean"));

        // 3 & 4. 在有效容器上下文中测试 handler 不存在或不是 InvocationHandler 的情况:
        var props = new Properties();
        props.setProperty("customer.name", "Autumn");
        try (var ctx = new AnnotationConfigApplicationContext(new PropertyResolver(props), AroundApplication.class)) {
            var aroundProcessor = new AroundProxyBeanPostProcessor();

            // handler Bean 不存在:
            assertThrows(AopConfigException.class, () ->
                    aroundProcessor.postProcessBeforeInitialization(new MissingHandlerBean(), "missingHandlerBean"));

            // handler Bean 存在但未实现 InvocationHandler（otherBean 是 OtherBean 类型）:
            assertThrows(AopConfigException.class, () ->
                    aroundProcessor.postProcessBeforeInitialization(new NotAHandlerBean(), "notAHandlerBean"));
        }
    }
}
