package com.kovan.shop.catalog;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Counts the SQL statements the application sends through JDBC, whether from JPA or from JdbcClient: the application
 * DataSource is wrapped in a proxy whose connections hand out counting statements. Only statements run by the thread
 * that called {@link #count} are counted (MockMvc runs the request on the test thread). No dependency needed: plain
 * {@link Proxy}. Import {@link Config} only in the test that measures, since it changes the application context.
 */
public final class StatementCounter {

    private static final AtomicInteger COUNT = new AtomicInteger();
    private static volatile Thread counted;

    private StatementCounter() {}

    /** Runs {@code action} and returns how many statements it executed. */
    public static int count(Runnable action) {
        COUNT.set(0);
        counted = Thread.currentThread();
        try {
            action.run();
        } finally {
            counted = null;
        }
        return COUNT.get();
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        static BeanPostProcessor statementCountingDataSource() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    return bean instanceof DataSource dataSource && !Proxy.isProxyClass(bean.getClass())
                            ? proxy(DataSource.class, dataSource)
                            : bean;
                }
            };
        }
    }

    private static <T> T proxy(Class<T> type, T target) {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "equals" -> {
                    return proxy == args[0];
                }
                case "hashCode" -> {
                    return System.identityHashCode(proxy);
                }
                default -> {}
            }
            Object result = invoke(target, method, args);
            if (result instanceof Connection connection && method.getReturnType() == Connection.class) {
                return proxy(Connection.class, connection);
            }
            if (result instanceof Statement statement && Statement.class.isAssignableFrom(method.getReturnType())) {
                return statementProxy(method.getReturnType(), statement);
            }
            return result;
        };
        return type.cast(
                Proxy.newProxyInstance(StatementCounter.class.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private static Object statementProxy(Class<?> type, Statement target) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getName().startsWith("execute") && Thread.currentThread() == counted) {
                COUNT.incrementAndGet();
            }
            return invoke(target, method, args);
        };
        return Proxy.newProxyInstance(StatementCounter.class.getClassLoader(), new Class<?>[] {type}, handler);
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException ex) {
            throw ex.getCause();
        }
    }
}
