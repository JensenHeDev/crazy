void main() {
    try (var stream = Files.lines(Path.of("file"))) {
        Files.write(Path.of("to"), (Iterable<String>)stream::iterator);
    } catch (IOException e) {
        IO.println("IO exception");
        System.exit(1);
    }
}
