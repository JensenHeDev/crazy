package foo.bar;

import java.util.Objects;

/** A record with a compact canonical constructor and a delegating no-arg constructor. */
public record Record(String one, String other) {
    // Validate parameters here. The compiler assigns both final fields after this body.
    public Record {
        Objects.requireNonNull(one, "one");
        Objects.requireNonNull(other, "other");
    }

    // On JDK 21 a non-canonical constructor starts by delegating to another constructor.
    public Record() {
        this("A", "B");
    }

    public static void main(String[] args) {
        System.out.println(new Record());
    }
}
