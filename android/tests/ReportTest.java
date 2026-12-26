package local.nfsshift.recomp;

import java.nio.charset.StandardCharsets;

/**
 * Checks on a PC how reports shorten long logs, in the folder of the app:
 * <pre>
 * javac -d out/tests -cp $ANDROID/platforms/android-34/android.jar -sourcepath app/src/main/java -implicit:none \
 *     app/src/main/java/local/nfsshift/recomp/Report.java tests/ReportTest.java
 * java -cp "out/tests;$ANDROID/platforms/android-34/android.jar" local.nfsshift.recomp.ReportTest
 * </pre>
 */
final class ReportTest {
    public static void main(String[] args) {
        byte[] text = new byte[Report.HEAD + Report.TAIL + 7];
        for (int i = 0; i < text.length; ++i) {
            text[i] = (byte) ('a' + i % 23);
        }
        byte[] fits = java.util.Arrays.copyOf(text, Report.HEAD + Report.TAIL);
        check(Report.shorten(fits) == fits, "a log that fits stays");
        String all = new String(text, StandardCharsets.US_ASCII);
        check(new String(Report.shorten(text), StandardCharsets.US_ASCII).equals(all.substring(0, Report.HEAD)
                + "\n[7 bytes left out]\n" + all.substring(all.length() - Report.TAIL)), "a long log keeps both ends");
        System.out.println("PASS");
    }

    private static void check(boolean isRight, String what) {
        if (!isRight) {
            throw new AssertionError(what);
        }
    }
}
