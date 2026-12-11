package com.github.ketanbage282.idempotency_spring_boot_starter;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /** How long the completed response is kept, in seconds. 0 means use idempotency.ttl. */
    long ttlSeconds() default 0;
}