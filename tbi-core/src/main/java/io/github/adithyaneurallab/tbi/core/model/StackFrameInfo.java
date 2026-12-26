package io.github.adithyaneurallab.tbi.core.model;

/**
 * Bounded application-only stack frame identifying the offending call site.
 */
public record StackFrameInfo(
        String className,
        String methodName,
        String fileName,
        int lineNumber
) {
    @Override
    public String toString() {
        String file = fileName != null ? fileName : "Unknown";
        String line = lineNumber >= 0 ? ":" + lineNumber : "";
        return className + "." + methodName + "(" + file + line + ")";
    }
}
