import java.util.List;
import java.util.stream.Stream;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 *  给定一个字符串的数组/List, 过滤掉其中不能转换为整数的字符串
 **/
public class FilterOutNonInt {
    public static void main(String... args) {
        List<String> strings = List.of("1", " ", "2", "3 ", "", "3", "asdf");
        List<Integer> ints = null;

        /*ints = strings.stream()
            .mapToInt(ele -> {
                try {
                    return Integer.parseInt(ele);
                } catch (NumberFormatException ignored) {}
                return 1; //ToIntFunction.applyAsInt必须返回int, 那我返回几都不合适
            })
            .boxed()
            .collect(Collectors.toList());*/

        ints = strings.stream()
            .map(ele -> {
                try {
                    return Integer.parseInt(ele);
                } catch (NumberFormatException ignored) {}
                return null;
            })
            .filter(ele -> ele != null)
            .collect(Collectors.toList());

        ints = strings.stream()
            .flatMap(ele -> { //flatMap的参数是一个Function函数式接口
            //注意, 这里不像mapMulti方法, 不用给flatMap注明泛型
                try {
                    return Stream.of(Integer.parseInt(ele));
                }  catch (NumberFormatException ignored) {}
                return Stream.empty(); //或者return null;都可以
            })
            .collect(Collectors.toList());

        ints = strings.stream()
            .mapMulti((String ele, Consumer<Integer> nextStepConsumer) -> { //mapMulti的参数是一个BiConsumer函数式接口
            // .<Integer>mapMulti((ele, nextStepConsumer) -> { //也可以
                try {
                    nextStepConsumer.accept(Integer.parseInt(ele));
                } catch (NumberFormatException ignored) {}
            })
            .collect(Collectors.toList());
        System.out.println(ints);
    }

}
