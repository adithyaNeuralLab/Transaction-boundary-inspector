package io.github.adithyaneurallab.tbi.core.sanitize;

import io.github.adithyaneurallab.tbi.core.model.StackFrameInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures a bounded, application-only stack trace identifying the offending call site.
 */
public final class StackTraceCapture {

    private static final List<String> DEFAULT_INTERNAL_PREFIXES = List.of(
            "io.github.adithyaneurallab.tbi.",
            "java.",
            "javax.",
            "jdk.",
            "sun.",
            "com.sun.",
            "org.springframework.",
            "reactor.",
            "io.netty.",
            "org.apache.hc.",
            "okhttp3.",
            "org.junit."
    );

    private StackTraceCapture() {
    }

    /**
     * Captures up to {@code maxDepth} stack frames belonging to {@code applicationPackages}.
     * When {@code applicationPackages} is empty, falls back to filtering out known JDK/framework
     * prefixes so call sites are still surfaced in demos and unconfigured setups.
     */
    public static List<StackFrameInfo> capture(List<String> applicationPackages, int maxDepth) {
        if (maxDepth <= 0) {
            return List.of();
        }
        boolean hasAppFilter = applicationPackages != null && !applicationPackages.isEmpty();
        return StackWalker.getInstance().walk(stream -> {
            List<StackFrameInfo> frames = new ArrayList<>(Math.min(maxDepth, 16));
            var it = stream.iterator();
            while (it.hasNext() && frames.size() < maxDepth) {
                StackWalker.StackFrame frame = it.next();
                String className = frame.getClassName();
                if (className.startsWith("io.github.adithyaneurallab.tbi.core.")
                        || className.startsWith("io.github.adithyaneurallab.tbi.http.")
                        || className.startsWith("io.github.adithyaneurallab.tbi.webclient.")
                        || className.startsWith("io.github.adithyaneurallab.tbi.jdbc.")
                        || className.startsWith("io.github.adithyaneurallab.tbi.starter.")) {
                    continue;
                }
                if (hasAppFilter) {
                    if (matchesAnyPrefix(className, applicationPackages)) {
                        frames.add(toInfo(frame));
                    }
                } else {
                    if (!matchesAnyPrefix(className, DEFAULT_INTERNAL_PREFIXES)) {
                        frames.add(toInfo(frame));
                    }
                }
            }
            return List.copyOf(frames);
        });
    }

    private static StackFrameInfo toInfo(StackWalker.StackFrame frame) {
        return new StackFrameInfo(
                frame.getClassName(),
                frame.getMethodName(),
                frame.getFileName(),
                frame.getLineNumber()
        );
    }

    private static boolean matchesAnyPrefix(String className, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (prefix != null && !prefix.isBlank() && className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
