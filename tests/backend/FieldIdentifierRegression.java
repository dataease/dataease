import io.dataease.engine.utils.FieldIdentifier;
public class FieldIdentifierRegression {
    public static void main(String[] args) {
        for (String s : new String[]{"f_123abc", "x", "f_ax_0"}) FieldIdentifier.alias(s);
        for (String s : new String[]{"中文 列", "order", "a.b"}) FieldIdentifier.physical(s);
        for (String s : new String[]{"x` UNION SELECT 1 --", "x\"", "a;b", "a\\b", "a\nb", "a[b]"}) {
            reject(() -> FieldIdentifier.alias(s));
            reject(() -> FieldIdentifier.physical(s));
        }
        reject(() -> FieldIdentifier.alias("a b"));
        System.out.println("Field identifier regression passed");
    }
    private static void reject(Runnable action) {
        try { action.run(); } catch (RuntimeException expected) { return; }
        throw new AssertionError("Unsafe identifier accepted");
    }
}
