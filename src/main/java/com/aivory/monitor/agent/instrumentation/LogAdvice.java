package com.aivory.monitor.agent.instrumentation;

import com.aivory.monitor.agent.ErrorReporter;
import net.bytebuddy.asm.Advice;

/**
 * Byte Buddy copies this code to the start of callAppenders() in Log4j 2 and Logback.
 */
public class LogAdvice {

    @Advice.OnMethodEnter(suppress = Throwable.class)
    public static void onEnter(@Advice.Argument(value = 0, typing = net.bytebuddy.implementation.bytecode.assign.Assigner.Typing.DYNAMIC) Object event) {
        ErrorReporter.onLogEvent(event);
    }
}
