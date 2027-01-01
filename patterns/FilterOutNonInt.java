import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Compare three ways of discarding invalid integers without a sentinel value. */
public final class FilterOutNonInt {
    // Strict decimal parsing: null, whitespace, malformed and overflowing values are skipped.
    private static Integer parse(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static List<Integer> mapAndFilter(List<String> input) {
        return input.stream().map(FilterOutNonInt::parse).filter(Objects::nonNull).toList();
    }

    public static List<Integer> flatMap(List<String> input) {
        return input.stream().flatMap(s -> Stream.ofNullable(parse(s))).toList();
    }

    public static List<Integer> mapMulti(List<String> input) {
        return input.stream().<Integer>mapMulti((s, emit) -> {
            Integer number = parse(s);
            if (number != null) {
                emit.accept(number);
            }
        }).toList();
    }

    public static void main(String[] args) {
        var input = List.of("1", " ", "2", "3 ", "", "3", "asdf");
        System.out.println(mapMulti(input));
    }
}
