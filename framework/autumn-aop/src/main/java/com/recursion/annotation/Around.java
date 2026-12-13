package com.recursion.annotation;

import java.lang.annotation.*;

/**
 * @author AKai
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited()
public @interface Around {
    String value();
}
