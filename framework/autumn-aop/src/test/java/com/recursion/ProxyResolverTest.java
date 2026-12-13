package com.recursion;

import com.recursion.aop.ProxyResolver;
import org.junit.jupiter.api.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link ProxyResolver}.
 */
public class ProxyResolverTest {

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Polite {
    }

    public static class OriginBean {
        public String name;

        @Polite
        public String hello() {
            return "Hello, " + name + ".";
        }

        public String morning() {
            return "Morning, " + name + ".";
        }

        @Polite
        public String greet(String greeting, int times) {
            return greeting + ", " + name + " x" + times + ".";
        }

        protected String protectedHello() {
            return "Protected, " + name + ".";
        }

        String packagePrivateHello() {
            return "Package, " + name + ".";
        }

        public final String finalHello() {
            return "Final, " + name + ".";
        }

        public void fail() {
            throw new IllegalStateException("boom");
        }
    }

    public static class NoDefaultConstructorBean {
        private final String value;

        public NoDefaultConstructorBean(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }

    public static class PoliteInvocationHandler implements InvocationHandler {
        @Override
        public Object invoke(Object bean, Method method, Object[] args) throws Throwable {
            // 修改标记了 @Polite 的方法返回值:
            if (method.getAnnotation(Polite.class) != null) {
                String ret = (String) method.invoke(bean, args);
                if (ret.endsWith(".")) {
                    ret = ret.substring(0, ret.length() - 1) + "!";
                }
                return ret;
            }
            return method.invoke(bean, args);
        }
    }

    @Test
    public void testCreateProxyAndInterceptPublicMethods() {
        OriginBean origin = new OriginBean();
        origin.name = "Autumn";

        assertEquals("Hello, Autumn.", origin.hello());
        assertEquals("Morning, Autumn.", origin.morning());

        // 创建代理对象:
        OriginBean proxy = new ProxyResolver().createProxy(origin, new PoliteInvocationHandler());

        // 1. 代理对象是原始类的子类，但不是同一个类，也不是同一个实例:
        assertNotNull(proxy);
        assertNotSame(origin, proxy);
        assertNotSame(OriginBean.class, proxy.getClass());
        assertTrue(OriginBean.class.isAssignableFrom(proxy.getClass()));

        // 2. 代理实例自身字段未赋值（为 null），因为状态保存在原始 bean 中:
        assertNull(proxy.name);

        // 3. 带 @Polite 的 public 方法被增强，返回值末尾 '.' 被替换为 '!':
        assertEquals("Hello, Autumn!", proxy.hello());

        // 4. 不带 @Polite 的 public 方法仍被委托到原始 bean 执行，返回值不变:
        assertEquals("Morning, Autumn.", proxy.morning());

        // 5. 带参数的 public 方法参数传递正常且被增强:
        assertEquals("Hi, Autumn x3!", proxy.greet("Hi", 3));
    }

    @Test
    public void testNonPublicAndFinalMethodsNotIntercepted() {
        OriginBean origin = new OriginBean();
        origin.name = "Autumn";

        AtomicInteger invokeCount = new AtomicInteger(0);
        InvocationHandler countingHandler = (bean, method, args) -> {
            invokeCount.incrementAndGet();
            return method.invoke(bean, args);
        };

        OriginBean proxy = new ProxyResolver().createProxy(origin, countingHandler);

        // protected / package-private / final 方法不会被 ElementMatchers.isPublic() 拦截，
        // 直接在 proxy 实例上执行（此时 proxy.name 为 null），且 handler 调用次数保持为 0:
        assertEquals("Protected, null.", proxy.protectedHello());
        assertEquals("Package, null.", proxy.packagePrivateHello());
        assertEquals("Final, null.", proxy.finalHello());
        assertEquals(0, invokeCount.get());

        // 调用 public 方法时 handler 会被触发:
        assertEquals("Hello, Autumn.", proxy.hello());
        assertEquals(1, invokeCount.get());
    }

    @Test
    public void testExceptionPropagation() {
        OriginBean origin = new OriginBean();
        InvocationHandler handler = (bean, method, args) -> {
            try {
                return method.invoke(bean, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        };

        OriginBean proxy = new ProxyResolver().createProxy(origin, handler);

        IllegalStateException ex = assertThrows(IllegalStateException.class, proxy::fail);
        assertEquals("boom", ex.getMessage());
    }

    @Test
    public void testCreateProxyFailsWithoutDefaultConstructor() {
        NoDefaultConstructorBean origin = new NoDefaultConstructorBean("test");
        ProxyResolver resolver = new ProxyResolver();

        assertThrows(RuntimeException.class, () ->
                resolver.createProxy(origin, (bean, method, args) -> method.invoke(bean, args)));
    }
}
