package com.kovan.shop.common.infrastructure.async;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * Work handed to another thread logs with the context of the thread that handed it over: the mails of a request carry
 * its request id (spec F6 §7). The worker gets its own context back afterwards.
 */
class LogContextTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable task) {
        Map<String, String> submitted = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> own = MDC.getCopyOfContextMap();
            use(submitted);
            try {
                task.run();
            } finally {
                use(own);
            }
        };
    }

    private static void use(Map<String, String> context) {
        if (context == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(context);
        }
    }
}
