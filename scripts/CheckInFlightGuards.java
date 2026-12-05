import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/// Every downcall that passes a database pointer (`dbPtr()`) or a column family handle (`cf.ptr()`) must run
/// between `enter()` and `exit()` on the owning database, so a concurrent close() or dropColumnFamily() waits for it
/// instead of freeing the pointer under it. Exits 1 and lists each unguarded call site.
///
/// Run from the repository root: `java scripts/CheckInFlightGuards.java`.

static final Path SRC = Path.of("core/src/main/java/io/github/dfa1/rocksdbffm");
static final Pattern NATIVE_ARG = Pattern.compile("\\bdbPtr\\(\\)|\\b\\w*[cC]f\\w*\\.ptr\\(\\)");
static final Pattern MEMBER_START = Pattern.compile("^    [^ }/@*].*");
/// Destructors run after the guard has already drained: they are the other side of it.
static final Pattern EXEMPT = Pattern.compile("\\btryClose\\(");

void main() throws Exception {
    int failures = 0;
    try (var files = Files.list(SRC)) {
        for (Path file : files.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).contains("invokeExact(")) {
                    continue;
                }
                String call = callText(lines, i);
                if (!NATIVE_ARG.matcher(call).find()) {
                    continue;
                }
                int start = i;
                while (start > 0 && !MEMBER_START.matcher(lines.get(start)).matches()) {
                    start--;
                }
                int end = i;
                while (end < lines.size() - 1 && !lines.get(end).equals("    }")) {
                    end++;
                }
                String body = String.join("\n", lines.subList(start, end + 1));
                if (EXEMPT.matcher(lines.get(start)).find()) {
                    continue;
                }
                if (!body.contains("enter(") || !body.contains("exit();")) {
                    System.out.printf("%s:%d: unguarded %s%n", file, i + 1, call.strip());
                    failures++;
                }
            }
        }
    }
    if (failures > 0) {
        System.out.println(failures + " downcall(s) use a database or column family pointer outside enter()/exit()");
        System.exit(1);
    }
}

/// The `invokeExact(...)` call starting on line `i`, which may wrap onto the following lines.
static String callText(List<String> lines, int i) {
    var sb = new StringBuilder();
    int depth = 0;
    boolean opened = false;
    for (int j = i; j < lines.size(); j++) {
        String line = j == i ? lines.get(j).substring(lines.get(j).indexOf("invokeExact(")) : lines.get(j);
        for (char c : line.toCharArray()) {
            sb.append(c);
            if (c == '(') { depth++; opened = true; }
            if (c == ')' && --depth == 0 && opened) { return sb.toString(); }
        }
        sb.append(' ');
    }
    return sb.toString();
}
