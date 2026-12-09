package com.recursion.annotation;

import java.lang.annotation.*;

/**
 * @author AKai
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Component {
    String value() default "";
}
