package local.cmi.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/** Small per-thread LIFO scope stack. A top-level sentinel can deliberately mask an outer scope. */
final class ScopedContextStack<T> {
    private final ThreadLocal<Deque<T>> contexts = ThreadLocal.withInitial(ArrayDeque::new);

    void push(T context) {
        contexts.get().push(Objects.requireNonNull(context));
    }

    T peek() {
        Deque<T> stack = contexts.get();
        T value = stack.peek();
        if (value == null) contexts.remove();
        return value;
    }

    void pop(T context) {
        Deque<T> stack = contexts.get();
        if (stack.peek() == context) stack.pop();
        else stack.removeFirstOccurrence(context);
        if (stack.isEmpty()) contexts.remove();
    }
}
